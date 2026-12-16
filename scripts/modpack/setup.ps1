# Pyundle server one-click installer (Windows, official Minecraft Launcher).
# scripts/modpack/build.py embeds this script, the mod lock and the client mod jar
# into one setup .bat file. Running the .bat again updates the mods and keeps user settings.
#
# Self-update: on start it asks the GitHub releases API for this repository's newest
# pyundle-setup-<version>.bat. If that is newer, it downloads it to %TEMP%, runs it in a new
# window and exits (exit code 10, the .bat header then closes without a pause). The new
# installer replaces the copy the player had downloaded. Any failure there (offline, API limit)
# just continues with this version.
#
# Test overrides: PYUNDLE_MC_DIR (launcher folder, also skips the running launcher and game checks),
# PYUNDLE_GAME_DIR (game folder), PYUNDLE_RELEASES_API + PYUNDLE_RELEASES_PREFIX (mock release
# list and the download URL prefix it may use), PYUNDLE_NO_UPDATE=1 (skip the check) and
# PYUNDLE_NO_PAUSE=1 (no pause at the end, update runs in this window) and PYUNDLE_LAUNCH_DRYRUN=1
# (find the launcher but do not open it).

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$Lock = '__LOCK_JSON__' | ConvertFrom-Json
$Self = [IO.File]::ReadAllText($env:PYUNDLE_SELF, [Text.Encoding]::UTF8)

function Say($text) { Write-Host $text }
function Fail($text) { throw [Exception]::new($text) }

function Get-Sha512([byte[]]$bytes) {
    $sha = [Security.Cryptography.SHA512]::Create()
    try { return (($sha.ComputeHash($bytes) | ForEach-Object { $_.ToString('x2') }) -join '') } finally { $sha.Dispose() }
}

function Write-Utf8NoBom($path, $text) {
    [IO.File]::WriteAllText($path, $text, (New-Object Text.UTF8Encoding $false))
}

# ---- self-update ----
$ReleasesApi = 'https://api.github.com/repos/shyunku/minecraft-pyundlekit/releases?per_page=30'
$ReleasesPrefix = 'https://github.com/shyunku/minecraft-pyundlekit/releases/download/'
if ($env:PYUNDLE_RELEASES_API) { $ReleasesApi = $env:PYUNDLE_RELEASES_API; $ReleasesPrefix = $env:PYUNDLE_RELEASES_PREFIX }

function Get-Text($url, [int]$timeoutMs) {
    $request = [Net.HttpWebRequest]::Create($url)
    $request.UserAgent = 'pyundle-setup'
    $request.Accept = 'application/vnd.github+json'
    $request.Timeout = $timeoutMs
    $request.ReadWriteTimeout = $timeoutMs
    $response = $request.GetResponse()
    try {
        $reader = New-Object IO.StreamReader($response.GetResponseStream(), [Text.Encoding]::UTF8)
        try { return $reader.ReadToEnd() } finally { $reader.Dispose() }
    } finally { $response.Dispose() }
}

# Returns @{ Version; Url; Size; Sha256 } of the newest installer when it is newer than this one.
function Find-NewerInstaller {
    $current = [version]$Lock.packVersion
    $best = $null
    $releases = (Get-Text $ReleasesApi 8000) | ConvertFrom-Json
    foreach ($release in @($releases)) {
        if ($release.draft) { continue }
        foreach ($asset in @($release.assets)) {
            if ($asset.name -notmatch '^pyundle-setup-(\d+\.\d+\.\d+)\.bat$') { continue }
            $version = [version]$Matches[1]
            $url = [string]$asset.browser_download_url
            # Only this repository's release files.
            if (-not $ReleasesPrefix -or -not $url.StartsWith($ReleasesPrefix) -or $url.Contains('..')) { continue }
            if ($version -le $current -or ($best -and $version -le $best.Version)) { continue }
            $sha = $null
            if ($asset.digest -and ([string]$asset.digest).StartsWith('sha256:')) { $sha = ([string]$asset.digest).Substring(7).ToLower() }
            $best = @{ Version = $version; Url = $url; Size = [long]$asset.size; Sha256 = $sha; Name = [string]$asset.name }
        }
    }
    return $best
}

function Start-SelfUpdate {
    if ($env:PYUNDLE_UPDATED -eq '1' -or $env:PYUNDLE_NO_UPDATE -eq '1') { return }
    try {
        $newer = Find-NewerInstaller
    } catch {
        Say '  (업데이트 확인 못 함. 지금 버전으로 설치할게.)'
        return
    }
    if (-not $newer) { return }
    Say "  새 설치기 $($newer.Version) 있음. 받아서 그걸로 설치할게..."
    try {
        $client = New-Object Net.WebClient
        $client.Headers.Add('User-Agent', 'pyundle-setup')
        try { $bytes = $client.DownloadData($newer.Url) } finally { $client.Dispose() }
        if ($newer.Size -gt 0 -and $bytes.Length -ne $newer.Size) { Fail 'size' }
        if ($newer.Sha256) {
            $sha = [Security.Cryptography.SHA256]::Create()
            try { $hash = (($sha.ComputeHash($bytes) | ForEach-Object { $_.ToString('x2') }) -join '') } finally { $sha.Dispose() }
            if ($hash -ne $newer.Sha256) { Fail 'hash' }
        }
        $folder = Join-Path $env:TEMP ('pyundle-setup-' + [Guid]::NewGuid().ToString('N').Substring(0, 8))
        New-Item -ItemType Directory -Force $folder | Out-Null
        $file = Join-Path $folder $newer.Name
        [IO.File]::WriteAllBytes($file, $bytes)
    } catch {
        Say '  (새 설치기를 못 받았어. 지금 버전으로 설치할게.)'
        return
    }
    $env:PYUNDLE_UPDATED = '1'
    $env:PYUNDLE_UPDATE_ORIGIN = $env:PYUNDLE_SELF
    if ($env:PYUNDLE_NO_PAUSE -eq '1') {
        Start-Process -FilePath $env:ComSpec -ArgumentList '/c', "`"$file`"" -NoNewWindow -Wait
    } else {
        Start-Process -FilePath $env:ComSpec -ArgumentList '/c', "`"$file`""
    }
    exit 10
}

# After an update, put the new installer where the player keeps the old one.
function Update-SavedInstaller {
    $origin = $env:PYUNDLE_UPDATE_ORIGIN
    if (-not $origin -or $env:PYUNDLE_UPDATED -ne '1') { return }
    try {
        if (-not (Test-Path $origin) -or (Split-Path $origin -Leaf) -notmatch '^pyundle-setup-[\d.]+\.bat$') { return }
        $target = Join-Path (Split-Path $origin) (Split-Path $env:PYUNDLE_SELF -Leaf)
        Copy-Item $env:PYUNDLE_SELF $target -Force
        if ($target -ne $origin) { Remove-Item $origin -Force }
        Say "  받아둔 설치기도 $(Split-Path $target -Leaf)(으)로 바꿔 둠. 다음엔 그거 실행하면 됨."
    } catch {
        Say '  (받아둔 설치기 파일은 못 바꿨어. 다음에 실행하면 다시 최신으로 받아 줌.)'
    }
}

function Get-Download($url, $what) {
    $client = New-Object Net.WebClient
    $client.Headers.Add('User-Agent', 'pyundle-setup')
    try { return $client.DownloadData($url) }
    catch { Fail "$what 다운로드 실패. 인터넷 연결을 확인하고 다시 실행해 줘. ($($_.Exception.InnerException.Message))" }
    finally { $client.Dispose() }
}

# ---- NBT helpers for servers.dat (uncompressed NBT) ----
function New-NbtString([string]$value) {
    $b = [Text.Encoding]::UTF8.GetBytes($value)
    return , [byte[]](@([byte](($b.Length -shr 8) -band 0xFF), [byte]($b.Length -band 0xFF)) + $b)
}
function New-ServerEntry {
    $entry = New-Object Collections.Generic.List[byte]
    $entry.Add(8); $entry.AddRange([byte[]](New-NbtString 'ip')); $entry.AddRange([byte[]](New-NbtString $Lock.server.address))
    $entry.Add(8); $entry.AddRange([byte[]](New-NbtString 'name')); $entry.AddRange([byte[]](New-NbtString $Lock.server.name))
    $entry.Add(0)
    return , $entry.ToArray()
}
function Set-ServerList($path) {
    $entry = [byte[]](New-ServerEntry)
    # root compound "" -> list "servers" of compounds
    $prefix = [byte[]](@(10, 0, 0, 9) + (New-NbtString 'servers') + @(10))
    if (-not (Test-Path $path)) {
        $bytes = New-Object Collections.Generic.List[byte]
        $bytes.AddRange($prefix); $bytes.AddRange([byte[]](0, 0, 0, 1)); $bytes.AddRange($entry); $bytes.Add(0)
        [IO.File]::WriteAllBytes($path, $bytes.ToArray())
        return '추가함'
    }
    $old = [IO.File]::ReadAllBytes($path)
    if ([Text.Encoding]::UTF8.GetString($old).Contains($Lock.server.address)) { return '이미 있음' }
    $empty = [byte[]](@(10, 0, 0, 9) + (New-NbtString 'servers') + @(0, 0, 0, 0, 0))
    $isList = $old.Length -gt $prefix.Length + 4
    for ($i = 0; $isList -and $i -lt $prefix.Length; $i++) { if ($old[$i] -ne $prefix[$i]) { $isList = $false } }
    if (-not $isList) {
        $isEmpty = $old.Length -ge $empty.Length
        for ($i = 0; $isEmpty -and $i -lt $empty.Length; $i++) { if ($old[$i] -ne $empty[$i]) { $isEmpty = $false } }
        if (-not $isEmpty) { return '건너뜀 (서버 목록 형식이 달라서 직접 추가해 줘)' }
        $rest = $old[$empty.Length..($old.Length - 1)]
        $bytes = New-Object Collections.Generic.List[byte]
        $bytes.AddRange($prefix); $bytes.AddRange([byte[]](0, 0, 0, 1)); $bytes.AddRange($entry); $bytes.AddRange([byte[]]$rest)
        Copy-Item $path "$path.pyundle-bak" -Force
        [IO.File]::WriteAllBytes($path, $bytes.ToArray())
        return '추가함'
    }
    $at = $prefix.Length
    $count = ([int]$old[$at] -shl 24) -bor ([int]$old[$at + 1] -shl 16) -bor ([int]$old[$at + 2] -shl 8) -bor [int]$old[$at + 3]
    $count++
    $bytes = New-Object Collections.Generic.List[byte]
    $bytes.AddRange([byte[]]$old[0..($at - 1)])
    $bytes.AddRange([byte[]]@((($count -shr 24) -band 0xFF), (($count -shr 16) -band 0xFF), (($count -shr 8) -band 0xFF), ($count -band 0xFF)))
    $bytes.AddRange($entry)
    $bytes.AddRange([byte[]]$old[($at + 4)..($old.Length - 1)])
    Copy-Item $path "$path.pyundle-bak" -Force
    [IO.File]::WriteAllBytes($path, $bytes.ToArray())
    return '추가함'
}

# ---- launcher profile ----
function Set-LauncherProfile($file, $versionId, $gameDir, $profileName) {
    $raw = [IO.File]::ReadAllText($file, [Text.Encoding]::UTF8)
    $json = $raw | ConvertFrom-Json
    if (-not $json.profiles) { Fail "$file 안에 프로필 목록이 없어. 런처를 한 번 켰다 끄고 다시 실행해 줘." }
    $now = (Get-Date).ToUniversalTime().ToString('yyyy-MM-ddTHH:mm:ss.fffZ')
    $existing = $json.profiles.PSObject.Properties[$Lock.profile.id]
    $profile = [ordered]@{
        created       = if ($existing -and $existing.Value.created) { $existing.Value.created } else { $now }
        gameDir       = $gameDir
        icon          = $Lock.profile.icon
        lastUsed      = $now
        lastVersionId = $versionId
        name          = $profileName
        type          = 'custom'
    }
    if ($existing -and $existing.Value.javaArgs) { $profile.javaArgs = $existing.Value.javaArgs }
    if ($existing -and $existing.Value.javaDir) { $profile.javaDir = $existing.Value.javaDir }
    if ($existing) { $json.profiles.PSObject.Properties.Remove($Lock.profile.id) }
    $json.profiles | Add-Member -NotePropertyName $Lock.profile.id -NotePropertyValue ([pscustomobject]$profile)
    Copy-Item $file "$file.pyundle-bak" -Force
    Write-Utf8NoBom $file ($json | ConvertTo-Json -Depth 32)
}

# ---- open the official launcher ----
# The new 편들 profile has the latest lastUsed, so the launcher opens with it selected. The game itself is
# not started here (that needs the player's Microsoft sign-in); the client mod joins the server on start.
function Find-Launcher {
    $store = Get-AppxPackage -Name 'Microsoft.4297127D64EC6' -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($store) { return @{ kind = 'store'; target = "shell:AppsFolder\$($store.PackageFamilyName)!Minecraft" } }
    $paths = @(
        (Join-Path ${env:ProgramFiles(x86)} 'Minecraft Launcher\MinecraftLauncher.exe'),
        (Join-Path $env:ProgramFiles 'Minecraft Launcher\MinecraftLauncher.exe'),
        (Join-Path $env:LOCALAPPDATA 'Programs\Minecraft Launcher\MinecraftLauncher.exe')
    )
    foreach ($path in $paths) {
        if ($path -and (Test-Path $path)) { return @{ kind = 'classic'; target = $path } }
    }
    return $null
}
function Open-Launcher {
    $launcher = Find-Launcher
    if (-not $launcher) {
        Say '  런처를 못 찾아서 직접 켜야 함. 마인크래프트 런처 켜고 플레이 누르면 됨.'
        return
    }
    if ($env:PYUNDLE_LAUNCH_DRYRUN) {
        Say "  (테스트) 런처 열기 건너뜀: $($launcher.kind) $($launcher.target)"
        return
    }
    try {
        if ($launcher.kind -eq 'store') { Start-Process 'explorer.exe' $launcher.target }
        else { Start-Process $launcher.target }
        Say '  런처 여는 중... 편들 프로필이 골라져 있으니 플레이만 누르면 됨.'
    } catch {
        Say '  런처를 못 열어서 직접 켜야 함. 마인크래프트 런처 켜고 플레이 누르면 됨.'
    }
}

# ---- settings import from the normal .minecraft folder ----
function Wait-GameClosed {
    # The game writes options.txt when it quits, so it has to be closed before we copy.
    if ($env:PYUNDLE_MC_DIR) { return }
    while ($true) {
        $game = Get-CimInstance Win32_Process -Filter "Name='javaw.exe' OR Name='java.exe'" -ErrorAction SilentlyContinue |
            Where-Object { $_.CommandLine -match 'minecraft' }
        if (-not $game) { return }
        Say ''
        Say '  마인크래프트 게임이 켜져 있어. 게임을 끄고 엔터 눌러 줘.'
        [void](Read-Host '  ')
    }
}
# The game writes a lang line on every save, so en_us usually only means nobody picked a language.
# Copied settings get Korean in that case; any other language someone chose stays.
# Without a lang line the game starts in English, so one is added.
# Folders set up before 0.6 may hold an imported en_us: that is switched once, marked by .pyundle-lang.
function Test-LanguageMarked($target) { Test-Path (Join-Path (Split-Path $target) '.pyundle-lang') }
function Set-LanguageMark($target) { Write-Utf8NoBom (Join-Path (Split-Path $target) '.pyundle-lang') "ko_kr`r`n" }
function Set-KoreanLanguage($target, [switch]$ReplaceEnglish) {
    if (-not (Test-Path $target)) { return $false }
    $lines = @([IO.File]::ReadAllLines($target))
    $index = -1
    for ($i = 0; $i -lt $lines.Count; $i++) { if ($lines[$i] -match '^lang:') { $index = $i; break } }
    if ($index -lt 0) {
        $lines += 'lang:ko_kr'
    } elseif ($ReplaceEnglish -and $lines[$index] -match '^lang:\s*en_us\s*$') {
        $lines[$index] = 'lang:ko_kr'
    } else {
        return $false
    }
    Write-Utf8NoBom $target (($lines -join "`r`n") + "`r`n")
    return $true
}
function Import-GameOptions($source, $target) {
    if (-not (Test-Path $target)) {
        if (-not (Test-Path $source)) {
            Write-Utf8NoBom $target "lang:ko_kr`r`n"
            Set-LanguageMark $target
            return '새로 만듦 (한국어)'
        }
        Wait-GameClosed
        Copy-Item $source $target
        Set-LanguageMark $target
        $korean = Set-KoreanLanguage $target -ReplaceEnglish
        return '기존 마크 설정 가져옴' + $(if ($korean) { ' (언어는 한국어로)' } else { '' })
    }
    $once = -not (Test-LanguageMarked $target)
    Set-LanguageMark $target
    if (-not (Test-Path $source)) {
        if (Set-KoreanLanguage $target -ReplaceEnglish:$once) { return '그대로 둠 (언어는 한국어로)' }
        return '그대로 둠'
    }
    Say ''
    $answer = Read-Host '  기존 마크 설정(소리/그래픽/키) 가져올까요? [y/N]'
    if ($answer -notmatch '^\s*[yY]') {
        if (Set-KoreanLanguage $target -ReplaceEnglish:$once) { return '그대로 둠 (언어는 한국어로)' }
        return '그대로 둠'
    }
    Wait-GameClosed
    $backup = "$target.pyundle-bak-$((Get-Date).ToString('yyyyMMdd-HHmmss'))"
    Copy-Item $target $backup
    Copy-Item $source $target -Force
    $korean = Set-KoreanLanguage $target -ReplaceEnglish
    return "기존 마크 설정 가져옴 (전에 쓰던 건 $(Split-Path $backup -Leaf)에 백업)" + $(if ($korean) { ', 언어는 한국어로' } else { '' })
}

try {
    Say ''
    Say "  $($Lock.profile.name) 설치기 (모드팩 $($Lock.packVersion))"
    Say '  ----------------------------------------'
    Start-SelfUpdate

    $mc = if ($env:PYUNDLE_MC_DIR) { $env:PYUNDLE_MC_DIR } else { Join-Path $env:APPDATA '.minecraft' }
    $game = if ($env:PYUNDLE_GAME_DIR) { $env:PYUNDLE_GAME_DIR } else { Join-Path $env:APPDATA $Lock.gameDirName }
    $profileFiles = @('launcher_profiles.json', 'launcher_profiles_microsoft_store.json') |
        ForEach-Object { Join-Path $mc $_ } | Where-Object { Test-Path $_ }
    if (-not $profileFiles) {
        Fail '마인크래프트 공식 런처 설정을 못 찾았어. 공식 런처를 깔고 한 번 실행해서 로그인한 다음 다시 실행해 줘.'
    }

    # The launcher rewrites its profile file when it closes, so it must be closed first.
    while (-not $env:PYUNDLE_MC_DIR) {
        $running = Get-Process -Name 'MinecraftLauncher', 'Minecraft' -ErrorAction SilentlyContinue
        if (-not $running) { break }
        Say ''
        Say '  마인크래프트 런처가 켜져 있어. 런처(게임 포함)를 완전히 끄고 엔터 눌러 줘.'
        [void](Read-Host '  ')
    }

    Say '  [1/4] Fabric 설치 중...'
    $versionId = "fabric-loader-$($Lock.fabricLoader)-$($Lock.minecraft)"
    $profileName = "$($Lock.profile.name) (fabric-$($Lock.fabricLoader)-$($Lock.minecraft))"
    $versionDir = Join-Path $mc "versions\$versionId"
    New-Item -ItemType Directory -Force $versionDir | Out-Null
    $profileJson = Get-Download "https://meta.fabricmc.net/v2/versions/loader/$($Lock.minecraft)/$($Lock.fabricLoader)/profile/json" 'Fabric'
    [IO.File]::WriteAllBytes((Join-Path $versionDir "$versionId.json"), $profileJson)
    $dummyJar = Join-Path $versionDir "$versionId.jar"
    if (-not (Test-Path $dummyJar)) {
        # An empty zip, as the Fabric installer writes it.
        [IO.File]::WriteAllBytes($dummyJar, [byte[]](0x50, 0x4B, 0x05, 0x06, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
    }

    Say '  [2/4] 모드 받는 중...'
    $mods = Join-Path $game 'mods'
    New-Item -ItemType Directory -Force $mods | Out-Null
    $managed = Join-Path $mods '.pyundle-managed.txt'
    $old = @()
    if (Test-Path $managed) { $old = Get-Content $managed -Encoding UTF8 }
    $staged = @{}
    foreach ($mod in $Lock.mods) {
        Say "        $($mod.name) $($mod.version)"
        $bytes = Get-Download $mod.url $mod.name
        if ((Get-Sha512 $bytes) -ne $mod.sha512) { Fail "$($mod.name) 파일이 깨져서 받아졌어. 다시 실행해 줘." }
        $staged[$mod.filename] = $bytes
    }
    $begin = $Self.IndexOf('#JAR' + '-BEGIN')
    $end = $Self.IndexOf('#JAR' + '-END')
    $b64 = ($Self.Substring($begin + 10, $end - $begin - 10) -replace '[^A-Za-z0-9+/=]', '')
    $clientJar = [Convert]::FromBase64String($b64)
    if ((Get-Sha512 $clientJar) -ne $Lock.client.sha512) { Fail '설치기 파일이 깨졌어. 설치기를 다시 받아 줘.' }
    $staged[$Lock.client.filename] = $clientJar

    # Remove the files this installer put there before, and older copies of the same mods.
    $patterns = @($Lock.mods | ForEach-Object { $_.pattern }) + @($Lock.client.pattern)
    Get-ChildItem $mods -File -Filter '*.jar' | Where-Object {
        $name = $_.Name
        ($old -contains $name) -or ($patterns | Where-Object { $name -like $_ })
    } | Remove-Item -Force
    foreach ($name in $staged.Keys) { [IO.File]::WriteAllBytes((Join-Path $mods $name), $staged[$name]) }
    Write-Utf8NoBom $managed (($staged.Keys | Sort-Object) -join "`r`n")

    Say '  [3/4] 서버 목록이랑 기본 설정...'
    $serverResult = Set-ServerList (Join-Path $game 'servers.dat')
    Say "        서버 목록: $serverResult"
    $optionsResult = Import-GameOptions (Join-Path $mc 'options.txt') (Join-Path $game 'options.txt')
    Say "        게임 설정: $optionsResult"

    Say '  [4/4] 런처에 프로필 추가...'
    foreach ($file in $profileFiles) { Set-LauncherProfile $file $versionId $game $profileName }

    Say ''
    Say '  설치 끝!'
    Say "  런처에서 '$profileName' 프로필로 플레이 누르면 게임 켜지고 서버에 바로 접속함 (ESC로 취소)."
    Say '  Tab 키 = 편들 메뉴. 업데이트 나오면 이 설치기 다시 실행하면 알아서 최신으로 받아서 설치함.'
    Update-SavedInstaller
    Say ''
    Open-Launcher
    Say ''
    exit 0
}
catch {
    Say ''
    Say '  설치 실패:'
    Say "  $($_.Exception.Message)"
    Say ''
    Say '  계속 안 되면 이 창 캡처해서 보내 줘.'
    exit 1
}
