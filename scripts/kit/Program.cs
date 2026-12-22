// Entry point of the Pyundle kit (pyundle-kit-<version>.exe).
//
// Arguments:
//   --auto            started by the client mod after the server asked for an update: no start screen,
//                     waits for the game to close, installs, opens the launcher and closes by itself.
//   --updated         started by an older kit (or the bridge .bat) that downloaded this one; skips the
//                     update check.
//   --origin <path>   the installer file the player started (an old pyundle-setup-*.bat or
//                     pyundle-kit-*.exe); it is replaced with this kit when the install is done.
using System;
using System.Threading;
using System.Windows;

namespace PyundleKit
{
    public sealed class Options
    {
        public bool Auto, Updated;
        public string Origin;
        public string Self;

        public static Options Parse(string[] args)
        {
            var o = new Options { Self = System.Reflection.Assembly.GetExecutingAssembly().Location };
            for (int i = 0; i < args.Length; i++)
            {
                switch (args[i])
                {
                    case "--auto": o.Auto = true; break;
                    case "--updated": o.Updated = true; break;
                    case "--origin": if (i + 1 < args.Length) o.Origin = args[++i]; break;
                }
            }
            if (string.IsNullOrEmpty(o.Origin)) o.Origin = o.Self;
            return o;
        }
    }

    public static class Program
    {
        [STAThread]
        public static int Main(string[] args)
        {
            System.Net.ServicePointManager.SecurityProtocol = System.Net.SecurityProtocolType.Tls12;
            var options = Options.Parse(args);
            bool first;
            using (var single = new Mutex(true, "Local\\PyundleKit", out first))
            {
                if (!first && !options.Updated)
                {
                    // Another kit window is already open (e.g. the mod started one while the player opened another).
                    return 2;
                }
                if (!first)
                {
                    // The old kit ends without giving the lock back; when that happens while this one waits, the wait
                    // throws, but the lock is ours.
                    try { single.WaitOne(TimeSpan.FromSeconds(15)); }
                    catch (AbandonedMutexException) { }
                }
                var app = new Application { ShutdownMode = ShutdownMode.OnMainWindowClose };
                Installer installer;
                try { installer = new Installer { Auto = options.Auto }; }
                catch (Exception e)
                {
                    MessageBox.Show(e.Message, "편들 마크 서버 키트", MessageBoxButton.OK, MessageBoxImage.Error);
                    return 1;
                }
                var window = new MainWindow(installer, options);
                return app.Run(window);
            }
        }
    }
}
