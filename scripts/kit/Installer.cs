// Install steps of the Pyundle kit (ported from the .bat installer's setup.ps1, removed in 0.6).
// The window (MainWindow.cs) runs Run() on a worker thread and shows what it reports.
//
// Test overrides (same as the .bat installer): PYUNDLE_MC_DIR (launcher folder, also skips the
// running launcher and game checks), PYUNDLE_GAME_DIR (game folder), PYUNDLE_RELEASES_API +
// PYUNDLE_RELEASES_PREFIX (mock release list and the download URL prefix it may use),
// PYUNDLE_NO_UPDATE=1 (skip the update check), PYUNDLE_LAUNCH_DRYRUN=1 (find the launcher but do
// not open it), PYUNDLE_KIT_HOME (where the kit keeps its own copy, default %LOCALAPPDATA%\Pyundle).
using System;
using System.Collections;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Net;
using System.Reflection;
using System.Security.Cryptography;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Web.Script.Serialization;

namespace PyundleKit
{
    public sealed class InstallFailed : Exception
    {
        public readonly bool Network;
        public InstallFailed(string message, bool network = false) : base(message) { Network = network; }
    }

    public sealed class NewerKit
    {
        public Version Version; public string Url; public long Size; public string Sha256; public string Name;
    }

    public sealed class Installer
    {
        public static readonly string[] Steps = { "Fabric 설치", "모드 받기", "서버 목록·게임 설정", "런처 프로필" };
        static readonly Encoding Utf8 = new UTF8Encoding(false);

        public readonly Dictionary<string, object> Lock;
        readonly byte[] clientJar;
        public readonly string McDir, GameDir;
        public readonly bool TestFolders;

        public Action<string> Log = _ => { };
        public Action<int, int> Progress = (step, percent) => { };
        /// <summary>Called while the launcher or game is running; returns when it should look again.</summary>
        public Action<string> Waiting = _ => { };
        public Action Resumed = () => { };
        public volatile bool Cancelled;
        /// <summary>Started by the mod: the launcher may stay open, only the game has to close.</summary>
        public bool Auto;

        public Installer()
        {
            var asm = Assembly.GetExecutingAssembly();
            Lock = (Dictionary<string, object>)Json().DeserializeObject(ReadText(asm, "lock.json"));
            clientJar = ReadBytes(asm, "client.jar");
            TestFolders = !string.IsNullOrEmpty(Env("PYUNDLE_MC_DIR"));
            McDir = TestFolders ? Env("PYUNDLE_MC_DIR") : Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), ".minecraft");
            GameDir = !string.IsNullOrEmpty(Env("PYUNDLE_GAME_DIR")) ? Env("PYUNDLE_GAME_DIR")
                : Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), Str(Lock, "gameDirName"));
        }

        public string PackVersion { get { return Str(Lock, "packVersion"); } }
        /// <summary>0.6.0 shows as 0.6: releases only count up the second number.</summary>
        public static string Short(string version) { return Regex.Replace(version ?? "", @"^(\d+\.\d+)\.0$", "$1"); }
        public string ServerAddress { get { return Str(Obj(Lock, "server"), "address"); } }
        public string ProfileName { get { return Str(Obj(Lock, "profile"), "name"); } }
        public bool AlreadyInstalled { get { return File.Exists(Path.Combine(GameDir, "mods", ".pyundle-managed.txt")); } }
        public bool HasOldSettings { get { return File.Exists(Path.Combine(McDir, "options.txt")); } }

        // ---------------------------------------------------------------- self-update
        const string DefaultApi = "https://api.github.com/repos/shyunku/minecraft-pyundlekit/releases?per_page=30";
        const string DefaultPrefix = "https://github.com/shyunku/minecraft-pyundlekit/releases/download/";

        public NewerKit FindNewer()
        {
            string api = Env("PYUNDLE_RELEASES_API") ?? DefaultApi;
            string prefix = Env("PYUNDLE_RELEASES_API") != null ? Env("PYUNDLE_RELEASES_PREFIX") : DefaultPrefix;
            var current = new Version(PackVersion);
            NewerKit best = null;
            var releases = Json().DeserializeObject(GetText(api, 8000)) as object[];
            if (releases == null) return null;
            foreach (Dictionary<string, object> release in releases)
            {
                if (release.ContainsKey("draft") && true.Equals(release["draft"])) continue;
                var assets = release.ContainsKey("assets") ? release["assets"] as object[] : null;
                if (assets == null) continue;
                foreach (Dictionary<string, object> asset in assets)
                {
                    var m = Regex.Match(Str(asset, "name"), @"^pyundle-kit-(\d+\.\d+\.\d+)\.exe$");
                    if (!m.Success) continue;
                    string url = Str(asset, "browser_download_url");
                    if (string.IsNullOrEmpty(prefix) || !url.StartsWith(prefix, StringComparison.Ordinal) || url.Contains("..")) continue;
                    var version = new Version(m.Groups[1].Value);
                    if (version <= current || (best != null && version <= best.Version)) continue;
                    string digest = Str(asset, "digest");
                    best = new NewerKit
                    {
                        Version = version, Url = url, Name = Str(asset, "name"),
                        Size = asset.ContainsKey("size") ? Convert.ToInt64(asset["size"]) : 0,
                        Sha256 = digest.StartsWith("sha256:") ? digest.Substring(7).ToLowerInvariant() : null
                    };
                }
            }
            return best;
        }

        public string DownloadNewer(NewerKit newer, Action<int> percent)
        {
            byte[] bytes = Download(newer.Url, "새 키트", percent);
            if (newer.Size > 0 && bytes.Length != newer.Size) throw new InstallFailed("새 키트 크기가 달라요.");
            if (newer.Sha256 != null && Hex(SHA256.Create().ComputeHash(bytes)) != newer.Sha256) throw new InstallFailed("새 키트 파일이 깨졌어요.");
            string folder = Path.Combine(Path.GetTempPath(), "pyundle-kit-" + Guid.NewGuid().ToString("N").Substring(0, 8));
            Directory.CreateDirectory(folder);
            string file = Path.Combine(folder, newer.Name);
            File.WriteAllBytes(file, bytes);
            return file;
        }

        // ---------------------------------------------------------------- kit home
        public static string KitHome
        {
            get
            {
                return Env("PYUNDLE_KIT_HOME") ?? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Pyundle");
            }
        }

        /// <summary>
        /// Keeps a copy of this kit at %LOCALAPPDATA%\Pyundle\pyundle-kit.exe, where the client mod looks for it
        /// when the server asks for an update. Also replaces the installer the player started from (an old
        /// pyundle-setup-*.bat or pyundle-kit-*.exe) with this kit after an update.
        /// </summary>
        public string SaveCopies(string origin)
        {
            string self = Assembly.GetExecutingAssembly().Location;
            string note = null;
            try
            {
                Directory.CreateDirectory(KitHome);
                string home = Path.Combine(KitHome, "pyundle-kit.exe");
                if (!string.Equals(Path.GetFullPath(home), Path.GetFullPath(self), StringComparison.OrdinalIgnoreCase))
                {
                    CopyRetry(self, home);
                }
            }
            catch (Exception e) { Log("키트 사본을 못 남김: " + e.Message); }
            if (string.IsNullOrEmpty(origin) || string.Equals(Path.GetFullPath(origin), Path.GetFullPath(self), StringComparison.OrdinalIgnoreCase)) return null;
            try
            {
                string leaf = Path.GetFileName(origin);
                if (!File.Exists(origin) || !Regex.IsMatch(leaf, @"^(pyundle-setup-[\d.]+\.bat|pyundle-kit-[\d.]+\.exe)$")) return null;
                string target = Path.Combine(Path.GetDirectoryName(origin), Path.GetFileName(self));
                if (!string.Equals(Path.GetFullPath(target), Path.GetFullPath(self), StringComparison.OrdinalIgnoreCase)) CopyRetry(self, target);
                if (!string.Equals(target, origin, StringComparison.OrdinalIgnoreCase)) DeleteRetry(origin);
                note = "받아 둔 " + leaf + "을(를) " + Path.GetFileName(target) + "(으)로 바꿨어요. 다음엔 그걸 실행하세요.";
            }
            catch (Exception) { note = "받아 둔 설치기 파일은 못 바꿨어요. 다음에 실행하면 다시 최신으로 받아요."; }
            Log(note);
            return note;
        }

        static void CopyRetry(string from, string to)
        {
            for (int i = 0; ; i++)
            {
                try { File.Copy(from, to, true); return; }
                catch (IOException) { if (i >= 10) throw; Thread.Sleep(500); }
            }
        }

        static void DeleteRetry(string path)
        {
            for (int i = 0; ; i++)
            {
                try { File.Delete(path); return; }
                catch (IOException) { if (i >= 10) throw; Thread.Sleep(500); }
            }
        }

        // ---------------------------------------------------------------- install
        public string OptionsResult, ServerResult;

        public void Run(bool importSettings)
        {
            var profileFiles = new[] { "launcher_profiles.json", "launcher_profiles_microsoft_store.json" }
                .Select(f => Path.Combine(McDir, f)).Where(File.Exists).ToList();
            if (profileFiles.Count == 0)
                throw new InstallFailed("마인크래프트 공식 런처 설정을 못 찾았어요. 공식 런처를 설치하고 한 번 켜서 로그인한 다음 다시 실행해 주세요.");

            // The launcher rewrites its profile file when it closes, so it must be closed first. When the mod
            // started the kit, the launcher is usually still open: then only the game (which holds the mod
            // jars) has to close, and the profile is only rewritten if it points at another version.
            if (Auto) WaitWhile(GameRunning, "game");
            else WaitWhile(LauncherRunning, "launcher");

            Progress(0, 5);
            Log("[1/4] Fabric 설치 중...");
            string mc = Str(Lock, "minecraft"), loader = Str(Lock, "fabricLoader");
            string versionId = "fabric-loader-" + loader + "-" + mc;
            string profileName = ProfileName + " (fabric-" + loader + "-" + mc + ")";
            string versionDir = Path.Combine(McDir, "versions", versionId);
            Directory.CreateDirectory(versionDir);
            Log("      fabric-loader " + loader + " (MC " + mc + ")");
            byte[] profileJson = Download("https://meta.fabricmc.net/v2/versions/loader/" + mc + "/" + loader + "/profile/json", "Fabric", null);
            File.WriteAllBytes(Path.Combine(versionDir, versionId + ".json"), profileJson);
            string dummyJar = Path.Combine(versionDir, versionId + ".jar");
            if (!File.Exists(dummyJar)) File.WriteAllBytes(dummyJar, new byte[] { 0x50, 0x4B, 0x05, 0x06, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 });

            Progress(1, 15);
            Log("[2/4] 모드 받는 중...");
            string mods = Path.Combine(GameDir, "mods");
            Directory.CreateDirectory(mods);
            string managed = Path.Combine(mods, ".pyundle-managed.txt");
            var old = File.Exists(managed) ? File.ReadAllLines(managed, Encoding.UTF8).ToList() : new List<string>();
            var staged = new Dictionary<string, byte[]>();
            var modList = ((object[])Lock["mods"]).Cast<Dictionary<string, object>>().ToList();
            for (int i = 0; i < modList.Count; i++)
            {
                var mod = modList[i];
                Log("      " + Str(mod, "name") + " " + Str(mod, "version"));
                int from = 15 + 60 * i / modList.Count, to = 15 + 60 * (i + 1) / modList.Count;
                byte[] bytes = Download(Str(mod, "url"), Str(mod, "name"), p => Progress(1, from + (to - from) * p / 100));
                if (Hex(SHA512.Create().ComputeHash(bytes)) != Str(mod, "sha512"))
                    throw new InstallFailed(Str(mod, "name") + " 파일이 깨져서 받아졌어요. 다시 시도해 주세요.", true);
                staged[Str(mod, "filename")] = bytes;
            }
            var client = Obj(Lock, "client");
            if (Hex(SHA512.Create().ComputeHash(clientJar)) != Str(client, "sha512")) throw new InstallFailed("키트 파일이 깨졌어요. 키트를 다시 받아 주세요.");
            Log("      편들 클라 모드 " + Short(PackVersion));
            staged[Str(client, "filename")] = clientJar;

            // Remove the files this kit put there before, and older copies of the same mods.
            var patterns = modList.Select(m => Str(m, "pattern")).Concat(new[] { Str(client, "pattern") }).ToList();
            foreach (var jar in Directory.GetFiles(mods, "*.jar"))
            {
                string name = Path.GetFileName(jar);
                if (old.Contains(name) || patterns.Any(p => Like(name, p))) File.Delete(jar);
            }
            foreach (var kv in staged) File.WriteAllBytes(Path.Combine(mods, kv.Key), kv.Value);
            File.WriteAllText(managed, string.Join("\r\n", staged.Keys.OrderBy(k => k, StringComparer.Ordinal)), Utf8);

            Progress(2, 80);
            Log("[3/4] 서버 목록이랑 기본 설정...");
            ServerResult = SetServerList(Path.Combine(GameDir, "servers.dat"));
            Log("      서버 목록: " + ServerResult);
            OptionsResult = ImportGameOptions(Path.Combine(McDir, "options.txt"), Path.Combine(GameDir, "options.txt"), importSettings);
            Log("      게임 설정: " + OptionsResult);

            Progress(3, 92);
            Log("[4/4] 런처에 프로필 추가...");
            if (Auto && !TestFolders && LauncherRunning() && profileFiles.All(f => ProfileVersion(f) == versionId))
            {
                Log("      런처가 켜져 있고 프로필이 이미 맞아서 그대로 둠");
            }
            else
            {
                if (Auto) WaitWhile(LauncherRunning, "launcher");
                foreach (var file in profileFiles) SetLauncherProfile(file, versionId, GameDir, profileName);
            }
            Progress(4, 100);
            Log("설치 끝!");
        }

        void WaitWhile(Func<bool> running, string what)
        {
            if (TestFolders) return;
            bool waited = false;
            while (running())
            {
                if (Cancelled) throw new OperationCanceledException();
                if (!waited) { Waiting(what); waited = true; }
                Thread.Sleep(1500);
            }
            if (waited) Resumed();
        }

        public static bool LauncherRunning()
        {
            return Process.GetProcessesByName("MinecraftLauncher").Length > 0 || Process.GetProcessesByName("Minecraft").Length > 0 || GameRunning();
        }

        /// <summary>The game writes options.txt when it quits, and holds the mod jars while it runs.</summary>
        public static bool GameRunning()
        {
            foreach (var name in new[] { "javaw", "java" })
            {
                foreach (var p in Process.GetProcessesByName(name))
                {
                    try
                    {
                        string title = p.MainWindowTitle ?? "";
                        if (title.IndexOf("Minecraft", StringComparison.OrdinalIgnoreCase) >= 0) return true;
                        string path = p.MainModule != null ? p.MainModule.FileName : "";
                        if (path.IndexOf("minecraft", StringComparison.OrdinalIgnoreCase) >= 0) return true;
                    }
                    catch (Exception) { /* no access to another user's process */ }
                }
            }
            return false;
        }

        // ---------------------------------------------------------------- servers.dat (uncompressed NBT)
        static byte[] NbtString(string value)
        {
            byte[] b = Encoding.UTF8.GetBytes(value);
            return new[] { (byte)((b.Length >> 8) & 0xFF), (byte)(b.Length & 0xFF) }.Concat(b).ToArray();
        }

        byte[] ServerEntry()
        {
            var server = Obj(Lock, "server");
            var e = new List<byte> { 8 };
            e.AddRange(NbtString("ip")); e.AddRange(NbtString(Str(server, "address")));
            e.Add(8); e.AddRange(NbtString("name")); e.AddRange(NbtString(Str(server, "name")));
            e.Add(0);
            return e.ToArray();
        }

        string SetServerList(string path)
        {
            byte[] entry = ServerEntry();
            byte[] prefix = new byte[] { 10, 0, 0, 9 }.Concat(NbtString("servers")).Concat(new byte[] { 10 }).ToArray();
            if (!File.Exists(path))
            {
                File.WriteAllBytes(path, prefix.Concat(new byte[] { 0, 0, 0, 1 }).Concat(entry).Concat(new byte[] { 0 }).ToArray());
                return "추가함";
            }
            byte[] old = File.ReadAllBytes(path);
            if (Encoding.UTF8.GetString(old).Contains(ServerAddress)) return "이미 있음";
            byte[] empty = new byte[] { 10, 0, 0, 9 }.Concat(NbtString("servers")).Concat(new byte[] { 0, 0, 0, 0, 0 }).ToArray();
            bool isList = old.Length > prefix.Length + 4 && old.Take(prefix.Length).SequenceEqual(prefix);
            if (!isList)
            {
                bool isEmpty = old.Length >= empty.Length && old.Take(empty.Length).SequenceEqual(empty);
                if (!isEmpty) return "건너뜀 (서버 목록 형식이 달라서 직접 추가해 주세요)";
                File.Copy(path, path + ".pyundle-bak", true);
                File.WriteAllBytes(path, prefix.Concat(new byte[] { 0, 0, 0, 1 }).Concat(entry).Concat(old.Skip(empty.Length)).ToArray());
                return "추가함";
            }
            int at = prefix.Length;
            int count = (old[at] << 24) | (old[at + 1] << 16) | (old[at + 2] << 8) | old[at + 3];
            count++;
            var bytes = new List<byte>(old.Take(at));
            bytes.AddRange(new[] { (byte)((count >> 24) & 0xFF), (byte)((count >> 16) & 0xFF), (byte)((count >> 8) & 0xFF), (byte)(count & 0xFF) });
            bytes.AddRange(entry);
            bytes.AddRange(old.Skip(at + 4));
            File.Copy(path, path + ".pyundle-bak", true);
            File.WriteAllBytes(path, bytes.ToArray());
            return "추가함";
        }

        // ---------------------------------------------------------------- options.txt
        // The game writes a lang line on every save, so en_us usually only means nobody picked a language.
        // Copied settings get Korean in that case; any other language someone chose stays.
        // Folders set up before 0.6 may hold an imported en_us: that is switched once, marked by .pyundle-lang.
        static string LangMark(string target) { return Path.Combine(Path.GetDirectoryName(target), ".pyundle-lang"); }

        static bool SetKorean(string target, bool replaceEnglish)
        {
            if (!File.Exists(target)) return false;
            var lines = File.ReadAllLines(target).ToList();
            int index = lines.FindIndex(l => l.StartsWith("lang:"));
            if (index < 0) lines.Add("lang:ko_kr");
            else if (replaceEnglish && Regex.IsMatch(lines[index], @"^lang:\s*en_us\s*$")) lines[index] = "lang:ko_kr";
            else return false;
            File.WriteAllText(target, string.Join("\r\n", lines) + "\r\n", Utf8);
            return true;
        }

        string ImportGameOptions(string source, string target, bool import)
        {
            bool fresh = !File.Exists(target);
            bool once = fresh || !File.Exists(LangMark(target));
            File.WriteAllText(LangMark(target), "ko_kr\r\n", Utf8);
            if (import && File.Exists(source))
            {
                WaitWhile(GameRunning, "game");
                string backup = null;
                if (!fresh)
                {
                    backup = target + ".pyundle-bak-" + DateTime.Now.ToString("yyyyMMdd-HHmmss");
                    File.Copy(target, backup);
                }
                File.Copy(source, target, true);
                bool korean = SetKorean(target, true);
                return "기존 마크 설정 가져옴" + (backup != null ? " (전에 쓰던 건 " + Path.GetFileName(backup) + "에 백업)" : "") + (korean ? ", 언어는 한국어로" : "");
            }
            if (fresh)
            {
                File.WriteAllText(target, "lang:ko_kr\r\n", Utf8);
                return "새로 만듦 (한국어)";
            }
            return SetKorean(target, once) ? "그대로 둠 (언어는 한국어로)" : "그대로 둠";
        }

        // ---------------------------------------------------------------- client settings
        string ClientSettingsFile { get { return Path.Combine(GameDir, "config", "pyundlekit-client.json"); } }

        /// <summary>The mod's "join the server when the game starts" setting; on when the mod has not saved one yet.</summary>
        public bool ReadAutoConnect()
        {
            try
            {
                if (!File.Exists(ClientSettingsFile)) return true;
                var json = Json().DeserializeObject(File.ReadAllText(ClientSettingsFile, Encoding.UTF8)) as Dictionary<string, object>;
                return json == null || !json.ContainsKey("autoConnect") || !false.Equals(json["autoConnect"]);
            }
            catch (Exception) { return true; }
        }

        public void WriteAutoConnect(bool value)
        {
            if (value == ReadAutoConnect() && (value || File.Exists(ClientSettingsFile))) return;
            Dictionary<string, object> json = null;
            try
            {
                if (File.Exists(ClientSettingsFile)) json = Json().DeserializeObject(File.ReadAllText(ClientSettingsFile, Encoding.UTF8)) as Dictionary<string, object>;
            }
            catch (Exception) { json = null; }
            if (json == null) json = new Dictionary<string, object>();
            json["autoConnect"] = value;
            Directory.CreateDirectory(Path.GetDirectoryName(ClientSettingsFile));
            File.WriteAllText(ClientSettingsFile, Json().Serialize(json), Utf8);
        }

        // ---------------------------------------------------------------- launcher
        string ProfileVersion(string file)
        {
            try
            {
                var json = Json().DeserializeObject(File.ReadAllText(file, Encoding.UTF8)) as Dictionary<string, object>;
                var profiles = json != null && json.ContainsKey("profiles") ? json["profiles"] as Dictionary<string, object> : null;
                string id = Str(Obj(Lock, "profile"), "id");
                var profile = profiles != null && profiles.ContainsKey(id) ? profiles[id] as Dictionary<string, object> : null;
                return profile == null ? null : Str(profile, "lastVersionId");
            }
            catch (Exception) { return null; }
        }

        void SetLauncherProfile(string file, string versionId, string gameDir, string profileName)
        {
            var json = Json().DeserializeObject(File.ReadAllText(file, Encoding.UTF8)) as Dictionary<string, object>;
            if (json == null || !json.ContainsKey("profiles") || !(json["profiles"] is Dictionary<string, object>))
                throw new InstallFailed(Path.GetFileName(file) + " 안에 프로필 목록이 없어요. 런처를 한 번 켰다 끄고 다시 실행해 주세요.");
            var profiles = (Dictionary<string, object>)json["profiles"];
            var p = Obj(Lock, "profile");
            string id = Str(p, "id");
            string now = DateTime.UtcNow.ToString("yyyy-MM-ddTHH:mm:ss.fffZ");
            var existing = profiles.ContainsKey(id) ? profiles[id] as Dictionary<string, object> : null;
            var profile = new Dictionary<string, object>
            {
                { "created", existing != null && existing.ContainsKey("created") ? existing["created"] : now },
                { "gameDir", gameDir },
                { "icon", Str(p, "icon") },
                { "lastUsed", now },
                { "lastVersionId", versionId },
                { "name", profileName },
                { "type", "custom" }
            };
            if (existing != null && existing.ContainsKey("javaArgs")) profile["javaArgs"] = existing["javaArgs"];
            if (existing != null && existing.ContainsKey("javaDir")) profile["javaDir"] = existing["javaDir"];
            profiles.Remove(id);
            profiles[id] = profile;
            File.Copy(file, file + ".pyundle-bak", true);
            File.WriteAllText(file, Json().Serialize(json), Utf8);
        }

        /// <summary>Opens the official launcher (the 편들 profile has the latest lastUsed, so it is selected).</summary>
        public string OpenLauncher()
        {
            string store = null;
            try
            {
                string packages = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Packages");
                store = Directory.Exists(packages) ? Directory.GetDirectories(packages, "Microsoft.4297127D64EC6_*").Select(Path.GetFileName).FirstOrDefault() : null;
            }
            catch (Exception) { store = null; }
            string target = null;
            if (store != null) target = "shell:AppsFolder\\" + store + "!Minecraft";
            else
            {
                var paths = new[]
                {
                    Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFilesX86), "Minecraft Launcher", "MinecraftLauncher.exe"),
                    Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "Minecraft Launcher", "MinecraftLauncher.exe"),
                    Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Programs", "Minecraft Launcher", "MinecraftLauncher.exe")
                };
                target = paths.FirstOrDefault(File.Exists);
            }
            if (target == null) return "런처를 못 찾았어요. 마인크래프트 런처를 직접 켜고 플레이를 누르세요.";
            if (Env("PYUNDLE_LAUNCH_DRYRUN") != null) { Log("(테스트) 런처 열기 건너뜀: " + target); return null; }
            try
            {
                if (store != null) Process.Start("explorer.exe", target);
                else Process.Start(target);
                return null;
            }
            catch (Exception) { return "런처를 못 열었어요. 마인크래프트 런처를 직접 켜고 플레이를 누르세요."; }
        }

        // ---------------------------------------------------------------- helpers
        static JavaScriptSerializer Json() { return new JavaScriptSerializer { MaxJsonLength = int.MaxValue, RecursionLimit = 256 }; }
        static string Env(string name) { string v = Environment.GetEnvironmentVariable(name); return string.IsNullOrEmpty(v) ? null : v; }
        static Dictionary<string, object> Obj(Dictionary<string, object> d, string key) { return (Dictionary<string, object>)d[key]; }
        static string Str(Dictionary<string, object> d, string key) { return d != null && d.ContainsKey(key) && d[key] != null ? Convert.ToString(d[key]) : ""; }
        static string Hex(byte[] b) { return string.Concat(b.Select(x => x.ToString("x2"))); }
        static bool Like(string name, string pattern) { return Regex.IsMatch(name, "^" + Regex.Escape(pattern).Replace("\\*", ".*") + "$", RegexOptions.IgnoreCase); }

        static string ReadText(Assembly asm, string name) { return Encoding.UTF8.GetString(ReadBytes(asm, name)); }
        static byte[] ReadBytes(Assembly asm, string name)
        {
            using (var s = asm.GetManifestResourceStream(name))
            {
                if (s == null) throw new InstallFailed("키트 파일이 깨졌어요 (" + name + " 없음). 키트를 다시 받아 주세요.");
                var ms = new MemoryStream();
                s.CopyTo(ms);
                return ms.ToArray();
            }
        }

        static string GetText(string url, int timeoutMs)
        {
            var request = (HttpWebRequest)WebRequest.Create(url);
            request.UserAgent = "pyundle-kit";
            request.Accept = "application/vnd.github+json";
            request.Timeout = timeoutMs;
            request.ReadWriteTimeout = timeoutMs;
            using (var response = request.GetResponse())
            using (var reader = new StreamReader(response.GetResponseStream(), Encoding.UTF8))
            {
                return reader.ReadToEnd();
            }
        }

        byte[] Download(string url, string what, Action<int> percent)
        {
            try
            {
                var request = (HttpWebRequest)WebRequest.Create(url);
                request.UserAgent = "pyundle-kit";
                request.Timeout = 30000;
                request.ReadWriteTimeout = 30000;
                using (var response = request.GetResponse())
                using (var stream = response.GetResponseStream())
                {
                    long total = response.ContentLength;
                    var ms = new MemoryStream();
                    var buffer = new byte[65536];
                    int read, last = -1;
                    while ((read = stream.Read(buffer, 0, buffer.Length)) > 0)
                    {
                        if (Cancelled) throw new OperationCanceledException();
                        ms.Write(buffer, 0, read);
                        if (percent != null && total > 0)
                        {
                            int p = (int)(ms.Length * 100 / total);
                            if (p != last) { percent(p); last = p; }
                        }
                    }
                    return ms.ToArray();
                }
            }
            catch (WebException e)
            {
                string host = "";
                try { host = new Uri(url).Host; } catch (UriFormatException) { }
                throw new InstallFailed(what + "을(를) 받지 못했어요 (" + host + " 연결 안 됨: " + e.Status + ").", true);
            }
        }
    }
}
