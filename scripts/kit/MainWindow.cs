// The kit window: update check → start → install (with waiting and error screens) → done.
// Layout follows docs/designs/pc-0.6-installer-exe-mock.html (640×440, one column, log always shown).
using System;
using System.Diagnostics;
using System.IO;
using System.Threading;
using System.Threading.Tasks;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Windows.Shapes;

namespace PyundleKit
{
    public sealed class MainWindow : Window
    {
        static readonly Brush Bg = Hex("#F0121419"), TitleBg = Hex("#0F1115"), Line = Hex("#2C313A"), Ink = Hex("#E8EBEF"),
            Muted = Hex("#9AA3B0"), Dim = Hex("#7D8594"), Accent = Hex("#2F7FD8"), Ok = Hex("#3FBF6A"), Warn = Hex("#F0B232"),
            Err = Hex("#E5534B"), Panel = Hex("#0AFFFFFF"), LogBg = Hex("#0C0E12"), TipBg = Hex("#146CC4FF"), TipLine = Hex("#2B4A63");

        readonly Installer installer;
        readonly Options options;
        readonly FontFamily font, mono;
        readonly ContentControl body = new ContentControl();
        readonly TextBox logBox = new TextBox();
        int step, percent;
        string waitingFor;
        bool importSettings, autoConnect;
        string savedNote;

        public MainWindow(Installer installer, Options options)
        {
            this.installer = installer;
            this.options = options;
            font = new FontFamily("Segoe UI, Malgun Gothic");
            mono = new FontFamily("Consolas, Malgun Gothic");
            Title = "편들 마크 서버 키트";
            Width = 640; Height = 440;
            ResizeMode = ResizeMode.CanMinimize;
            WindowStyle = WindowStyle.None;
            WindowStartupLocation = WindowStartupLocation.CenterScreen;
            Background = Bg;
            BorderBrush = Hex("#3A3F4A"); BorderThickness = new Thickness(1);
            FontFamily = font; FontSize = 13; Foreground = Ink;
            TextOptions.SetTextFormattingMode(this, TextFormattingMode.Display);
            Icon = StarImage();

            logBox.IsReadOnly = true; logBox.FontFamily = mono; logBox.FontSize = 11.5; logBox.Background = LogBg;
            logBox.Foreground = Hex("#A9B3C0"); logBox.BorderBrush = Hex("#23272F"); logBox.Padding = new Thickness(6, 4, 6, 4);
            logBox.VerticalScrollBarVisibility = ScrollBarVisibility.Auto; logBox.HorizontalScrollBarVisibility = ScrollBarVisibility.Auto;
            logBox.TextWrapping = TextWrapping.NoWrap;

            var root = new DockPanel();
            var title = TitleBar();
            DockPanel.SetDock(title, Dock.Top);
            root.Children.Add(title);
            body.Margin = new Thickness(26, 20, 26, 16);
            root.Children.Add(body);
            Content = root;

            installer.Log = line => Ui(() => { logBox.AppendText((logBox.Text.Length > 0 ? "\r\n" : "") + line); logBox.ScrollToEnd(); });
            installer.Progress = (s, p) => Ui(() => { step = s; percent = p; if (waitingFor == null) ShowProgress(); });
            installer.Waiting = what => Ui(() => { waitingFor = what; ShowWait(); });
            installer.Resumed = () => Ui(() => { waitingFor = null; progressStep = -1; ShowProgress(); });
            Closing += (s, e) => installer.Cancelled = true;
            Loaded += (s, e) => CheckUpdate();
        }

        // ------------------------------------------------------------ screens
        void CheckUpdate()
        {
            installer.Log("편들 마크 서버 키트 " + Installer.Short(installer.PackVersion));
            if (options.Updated || Environment.GetEnvironmentVariable("PYUNDLE_NO_UPDATE") == "1") { ShowStart(); return; }
            var bar = Bar(0);
            var label = Label("새 키트가 있는지 보고 있어요...");
            Show("업데이트 확인", "새 키트가 있는지 보고 있어요.", Stack(label, bar.Item1, Small("새 버전이 있으면 받아서 이어서 설치해요. 받아 둔 키트 파일도 새 걸로 바꿔 둬요.")), null, null);
            Task.Run(() =>
            {
                NewerKit newer;
                try { newer = installer.FindNewer(); }
                catch (Exception) { installer.Log("업데이트 확인 못 함. 지금 버전으로 설치해요."); Ui(ShowStart); return; }
                if (newer == null) { installer.Log("업데이트 확인: 최신 버전임"); Ui(ShowStart); return; }
                installer.Log("새 키트 " + Installer.Short(newer.Version.ToString()) + " 받는 중...");
                Ui(() => label.Text = "새 버전 " + Installer.Short(newer.Version.ToString()) + " 받는 중...");
                try
                {
                    string file = installer.DownloadNewer(newer, p => Ui(() => bar.Item2.Width = 548 * p / 100.0));
                    string args = "--updated --origin \"" + (options.Origin ?? options.Self) + "\"" + (options.Auto ? " --auto" : "");
                    Process.Start(new ProcessStartInfo(file, args) { UseShellExecute = false });
                    Ui(() => { installer.Cancelled = true; Application.Current.Shutdown(); });
                }
                catch (Exception) { installer.Log("새 키트를 못 받았어요. 지금 버전으로 설치해요."); Ui(ShowStart); }
            });
        }

        void ShowStart()
        {
            bool reinstall = installer.AlreadyInstalled;
            importSettings = !reinstall && installer.HasOldSettings;
            if (options.Auto) { StartInstall(); return; }
            var kv = new Grid { Margin = new Thickness(0, 0, 0, 14) };
            kv.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(96) });
            kv.ColumnDefinitions.Add(new ColumnDefinition());
            AddRow(kv, 0, "서버 주소", installer.ServerAddress);
            AddRow(kv, 1, "게임 버전", "Java " + installer.Lock["minecraft"] + " + Fabric");
            AddRow(kv, 2, "설치할 곳", "%APPDATA%\\" + installer.Lock["gameDirName"], Muted);
            UIElement import;
            if (installer.HasOldSettings)
            {
                import = Check("기존 마크 설정 가져오기",
                    "소리, 그래픽, 키 설정을 원래 마인크래프트에서 가져와요. " + (reinstall ? "지금 쓰는 편들 설정은 백업해 둬요." : "언어는 한국어로 맞춰요."),
                    importSettings, v => importSettings = v);
            }
            else
            {
                import = Small(reinstall ? "편들 설정은 그대로 둬요." : "원래 마인크래프트 설정이 없어서 새로 만들어요(한국어).");
            }
            Show("편들 마크 서버 키트",
                reinstall ? "이미 설치돼 있어요. 최신 버전으로 업데이트해요." : "편들 서버에 들어가는 데 필요한 걸 한 번에 설치해요.",
                Stack(kv, import), null, Button(reinstall ? "업데이트" : "설치", true, StartInstall));
            Test(StartInstall);
        }

        void StartInstall()
        {
            step = 0; percent = 2; waitingFor = null; progressStep = -1;
            ShowProgress();
            bool import = importSettings;
            Task.Run(() =>
            {
                try
                {
                    installer.Run(import);
                    savedNote = installer.SaveCopies(options.Origin);
                    Ui(ShowDone);
                }
                catch (OperationCanceledException) { }
                catch (InstallFailed e) { installer.Log("설치 실패: " + e.Message); Ui(() => ShowError(e)); }
                catch (Exception e) { installer.Log("설치 실패: " + e); Ui(() => ShowError(new InstallFailed(e.Message))); }
            });
        }

        Border progressFill;
        TextBlock progressPercent;
        int progressStep = -1;

        void ShowProgress()
        {
            // Only the bar moves while the step stays the same; the screen is rebuilt on a new step.
            if (progressStep == step && progressFill != null && body.Content != null && progressFill.IsLoaded)
            {
                progressFill.Width = 548 * percent / 100.0;
                progressPercent.Text = percent + "%";
                return;
            }
            progressStep = step;
            var bar = Bar(percent);
            progressFill = bar.Item2;
            var label = (DockPanel)BarLabel(Installer.Steps[Math.Min(step, 3)] + "...", percent + "%");
            progressPercent = (TextBlock)label.Children[0];
            Show("설치 중", "끄지 말고 잠깐만 기다려 주세요.",
                Stack(Steps(false), label, bar.Item1), LogArea(), null);
        }

        void ShowWait()
        {
            bool game = waitingFor == "game";
            Show(game ? "마인크래프트 게임을 꺼 주세요" : "마인크래프트를 꺼 주세요",
                game ? "게임이 켜져 있으면 설정과 모드 파일을 바꿀 수 없어요." : "런처나 게임이 켜져 있으면 설정을 덮어쓸 수 있어요.",
                Stack(Note(game ? "마인크래프트 게임이 켜져 있어요. 끄면 저절로 이어서 설치해요." : "마인크래프트 런처(게임 포함)가 켜져 있어요. 완전히 끄면 저절로 이어서 설치해요.", Warn), Steps(false)),
                null, Button("다시 확인", true, () => { }), Button("설치 그만두기", false, Close));
        }

        void ShowError(InstallFailed e)
        {
            Show(e.Network ? "인터넷 연결을 확인해 주세요" : "설치하지 못했어요",
                e.Network ? "파일을 받다가 끊겼어요." : "계속 안 되면 이 창을 캡처해서 보내 주세요.",
                Note(e.Message, Err), LogArea(), Button("다시 시도", true, StartInstall), Button("닫기", false, Close));
        }

        void ShowDone()
        {
            autoConnect = installer.ReadAutoConnect();
            if (options.Auto)
            {
                string fail = installer.OpenLauncher();
                Show("업데이트 끝!", fail ?? "런처를 열었어요. 편들 서버 프로필로 플레이를 누르면 서버에 바로 들어가요.",
                    Stack(Steps(true), Tip("플레이를 누르면 게임이 켜지고 편들 서버에 들어가요(Esc로 취소).")), null, Button("닫기", true, Close));
                if (fail == null) DelayClose(8);
                return;
            }
            var tip = Tip("키트는 처음 한 번만 받으면 돼요. 업데이트가 나오면 이 키트를 다시 실행하면 알아서 최신으로 받아요. 새 PC에서도 다시 실행하세요.   Tab 편들 메뉴");
            var check = Check("게임 실행 후 바로 서버 접속",
                "게임을 켜면 3초 뒤 편들 서버에 들어가요(Esc로 취소). 게임 안 설정 > 일반에서도 바꿀 수 있어요.",
                autoConnect, v => { autoConnect = v; try { installer.WriteAutoConnect(v); } catch (Exception) { } });
            ((FrameworkElement)check).Margin = new Thickness(0, 10, 0, 0);
            var parts = Stack(Steps(true), tip, check);
            if (savedNote != null) parts.Children.Add(Small(savedNote));
            Show("✓ 설치 끝!", "런처에서 편들 서버 프로필을 골라 플레이를 누르세요.", parts, null,
                Button("런처 열기", true, () =>
                {
                    string fail = installer.OpenLauncher();
                    if (fail != null) MessageBox.Show(this, fail, Title); else Close();
                }),
                Button("닫기", false, Close));
            Test(Close);
        }

        void DelayClose(int seconds)
        {
            var timer = new System.Windows.Threading.DispatcherTimer { Interval = TimeSpan.FromSeconds(seconds) };
            timer.Tick += (s, e) => { timer.Stop(); Close(); };
            timer.Start();
        }

        // ------------------------------------------------------------ layout pieces
        void Show(string heading, string sub, UIElement content, UIElement fill, Button primary, Button secondary = null)
        {
            var root = new DockPanel { LastChildFill = true };
            var head = new StackPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 0, 0, 4) };
            if (heading == "편들 마크 서버 키트" || heading == "업데이트 확인")
            {
                head.Children.Add(new Image { Source = StarImage(), Width = 28, Height = 28, Margin = new Thickness(0, 0, 10, 0), VerticalAlignment = VerticalAlignment.Center });
                RenderOptions.SetBitmapScalingMode(head.Children[0], BitmapScalingMode.NearestNeighbor);
            }
            var h = new TextBlock { Text = heading.StartsWith("✓") ? heading.Substring(2) : heading, FontSize = 20, FontWeight = FontWeights.Bold, VerticalAlignment = VerticalAlignment.Center };
            if (heading.StartsWith("✓")) head.Children.Add(new TextBlock { Text = "✓ ", Foreground = Ok, FontSize = 20, FontWeight = FontWeights.Bold, VerticalAlignment = VerticalAlignment.Center });
            head.Children.Add(h);
            DockPanel.SetDock(head, Dock.Top); root.Children.Add(head);
            var s = new TextBlock { Text = sub, Foreground = Muted, TextWrapping = TextWrapping.Wrap, Margin = new Thickness(0, 0, 0, 14) };
            DockPanel.SetDock(s, Dock.Top); root.Children.Add(s);
            var foot = new DockPanel { Margin = new Thickness(0, 12, 0, 0), LastChildFill = false, MinHeight = 34 };
            if (secondary != null) { DockPanel.SetDock(secondary, Dock.Left); foot.Children.Add(secondary); }
            if (primary != null) { DockPanel.SetDock(primary, Dock.Right); foot.Children.Add(primary); }
            DockPanel.SetDock(foot, Dock.Bottom); root.Children.Add(foot);
            DockPanel.SetDock(content, Dock.Top); root.Children.Add(content);
            root.Children.Add(fill ?? new Border());
            body.Content = root;
            Shot();
        }

        UIElement TitleBar()
        {
            var bar = new DockPanel { Background = TitleBg, Height = 32 };
            bar.MouseLeftButtonDown += (s, e) => { if (e.ButtonState == MouseButtonState.Pressed) DragMove(); };
            var close = CaptionButton("✕", Hex("#C42B1C"), Close);
            var min = CaptionButton("—", Hex("#2A2E36"), () => WindowState = WindowState.Minimized);
            DockPanel.SetDock(close, Dock.Right); DockPanel.SetDock(min, Dock.Right);
            bar.Children.Add(close); bar.Children.Add(min);
            var icon = new Image { Source = StarImage(), Width = 16, Height = 16, Margin = new Thickness(10, 0, 8, 0), VerticalAlignment = VerticalAlignment.Center };
            RenderOptions.SetBitmapScalingMode(icon, BitmapScalingMode.NearestNeighbor);
            DockPanel.SetDock(icon, Dock.Left); bar.Children.Add(icon);
            bar.Children.Add(new TextBlock { Text = Title, FontSize = 12, Foreground = Hex("#C4C9D1"), VerticalAlignment = VerticalAlignment.Center });
            return bar;
        }

        Button CaptionButton(string text, Brush hover, Action click)
        {
            var b = new Button { Content = text, Width = 46, Height = 32, Foreground = Hex("#AAAABB"), FontSize = 12, Cursor = Cursors.Hand };
            b.Template = FlatTemplate(Brushes.Transparent, hover, Brushes.Transparent, new CornerRadius(0));
            b.Click += (s, e) => click();
            return b;
        }

        Button Button(string text, bool primary, Action click)
        {
            var b = new Button { Content = text, Height = 34, Padding = new Thickness(16, 0, 16, 0), FontSize = 13, Cursor = Cursors.Hand,
                Foreground = primary ? Brushes.White : (Brush)Muted, FontWeight = primary ? FontWeights.Bold : FontWeights.Normal, MinWidth = primary ? 96 : 0 };
            b.Template = primary ? FlatTemplate(Accent, Hex("#3B8EE6"), Accent, new CornerRadius(6)) : FlatTemplate(Brushes.Transparent, Hex("#1AFFFFFF"), Brushes.Transparent, new CornerRadius(6));
            b.Click += (s, e) => click();
            return b;
        }

        static ControlTemplate FlatTemplate(Brush normal, Brush hover, Brush border, CornerRadius radius)
        {
            var t = new ControlTemplate(typeof(Button));
            var bd = new FrameworkElementFactory(typeof(Border), "bd");
            bd.SetValue(Border.BackgroundProperty, normal);
            bd.SetValue(Border.BorderBrushProperty, border);
            bd.SetValue(Border.BorderThicknessProperty, new Thickness(1));
            bd.SetValue(Border.CornerRadiusProperty, radius);
            bd.SetValue(Border.PaddingProperty, new TemplateBindingExtension(Control.PaddingProperty));
            var cp = new FrameworkElementFactory(typeof(ContentPresenter));
            cp.SetValue(ContentPresenter.HorizontalAlignmentProperty, HorizontalAlignment.Center);
            cp.SetValue(ContentPresenter.VerticalAlignmentProperty, VerticalAlignment.Center);
            bd.AppendChild(cp);
            t.VisualTree = bd;
            var trig = new Trigger { Property = UIElement.IsMouseOverProperty, Value = true };
            trig.Setters.Add(new Setter(Border.BackgroundProperty, hover, "bd"));
            t.Triggers.Add(trig);
            return t;
        }

        UIElement Check(string title, string detail, bool value, Action<bool> changed)
        {
            var box = new CheckBox { IsChecked = value, VerticalAlignment = VerticalAlignment.Top, Margin = new Thickness(0, 2, 8, 0) };
            box.Checked += (s, e) => changed(true);
            box.Unchecked += (s, e) => changed(false);
            var text = new StackPanel();
            text.Children.Add(new TextBlock { Text = title });
            text.Children.Add(new TextBlock { Text = detail, Foreground = Hex("#8D95A2"), FontSize = 12, TextWrapping = TextWrapping.Wrap });
            var row = new DockPanel();
            DockPanel.SetDock(box, Dock.Left);
            row.Children.Add(box); row.Children.Add(text);
            row.MouseLeftButtonUp += (s, e) => { if (!box.IsMouseOver) box.IsChecked = !(box.IsChecked == true); };
            row.Cursor = Cursors.Hand;
            return new Border { Background = Panel, BorderBrush = Line, BorderThickness = new Thickness(1), CornerRadius = new CornerRadius(6), Padding = new Thickness(12, 10, 12, 10), Child = row };
        }

        UIElement Steps(bool allDone)
        {
            var panel = new StackPanel { Margin = new Thickness(0, 0, 0, 12) };
            for (int i = 0; i < Installer.Steps.Length; i++)
            {
                bool done = allDone || i < step, now = !allDone && i == step;
                var row = new StackPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 2, 0, 2) };
                row.Children.Add(new TextBlock { Text = done ? "✓" : now ? "›" : "·", Width = 18, Foreground = done ? Ok : now ? Ink : Dim, FontWeight = FontWeights.Bold });
                row.Children.Add(new TextBlock { Text = Installer.Steps[i], Foreground = done ? Hex("#B9C2CF") : now ? Ink : Dim, FontWeight = now ? FontWeights.Bold : FontWeights.Normal });
                panel.Children.Add(row);
            }
            return panel;
        }

        UIElement BarLabel(string left, string right)
        {
            var d = new DockPanel { Margin = new Thickness(0, 0, 0, 4) };
            var r = new TextBlock { Text = right, Foreground = Muted, FontSize = 12 };
            DockPanel.SetDock(r, Dock.Right);
            d.Children.Add(r);
            d.Children.Add(new TextBlock { Text = left, Foreground = Muted, FontSize = 12 });
            return d;
        }

        Tuple<UIElement, Border> Bar(int p)
        {
            var fill = new Border { CornerRadius = new CornerRadius(4), HorizontalAlignment = HorizontalAlignment.Left, Width = 548 * p / 100.0,
                Background = new LinearGradientBrush(((SolidColorBrush)Accent).Color, ((SolidColorBrush)Hex("#6CC4FF")).Color, 0) };
            var track = new Border { Height = 8, CornerRadius = new CornerRadius(4), Background = Hex("#262A32"), Child = fill, Margin = new Thickness(0, 0, 0, 6) };
            return Tuple.Create((UIElement)track, fill);
        }

        UIElement LogArea()
        {
            var parent = logBox.Parent as Panel;
            if (parent != null) parent.Children.Remove(logBox);
            var holder = new DockPanel { Margin = new Thickness(0, 8, 0, 0) };
            var head = new TextBlock { Text = "자세히", Foreground = Muted, FontSize = 12, Margin = new Thickness(0, 0, 0, 4) };
            DockPanel.SetDock(head, Dock.Top);
            holder.Children.Add(head);
            holder.Children.Add(logBox);
            return holder;
        }

        TextBlock Label(string text) { return new TextBlock { Text = text, Foreground = Muted, FontSize = 12, Margin = new Thickness(0, 0, 0, 4) }; }
        TextBlock Small(string text) { return new TextBlock { Text = text, Foreground = Hex("#8D95A2"), FontSize = 12, TextWrapping = TextWrapping.Wrap, Margin = new Thickness(0, 6, 0, 0) }; }

        UIElement Note(string text, Brush color)
        {
            var c = ((SolidColorBrush)color).Color;
            return new Border { BorderBrush = color, BorderThickness = new Thickness(3, 0, 0, 0), Background = new SolidColorBrush(Color.FromArgb(20, c.R, c.G, c.B)),
                Padding = new Thickness(12, 10, 12, 10), Margin = new Thickness(0, 0, 0, 12), Child = new TextBlock { Text = text, TextWrapping = TextWrapping.Wrap } };
        }

        UIElement Tip(string text)
        {
            return new Border { Background = TipBg, BorderBrush = TipLine, BorderThickness = new Thickness(1), CornerRadius = new CornerRadius(6), Padding = new Thickness(12, 10, 12, 10),
                Child = new TextBlock { Text = text, TextWrapping = TextWrapping.Wrap } };
        }

        static StackPanel Stack(params UIElement[] items)
        {
            var s = new StackPanel();
            foreach (var i in items) s.Children.Add(i);
            return s;
        }

        void AddRow(Grid g, int row, string key, string value, Brush valueColor = null)
        {
            g.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
            var k = new TextBlock { Text = key, Foreground = Muted, Margin = new Thickness(0, 3, 0, 3) };
            var v = new TextBlock { Text = value, Foreground = valueColor ?? Ink, Margin = new Thickness(0, 3, 0, 3) };
            Grid.SetRow(k, row); Grid.SetRow(v, row); Grid.SetColumn(v, 1);
            g.Children.Add(k); g.Children.Add(v);
        }

        static BitmapImage star;
        static ImageSource StarImage()
        {
            if (star == null)
            {
                star = new BitmapImage();
                star.BeginInit();
                star.UriSource = new Uri("pack://application:,,,/star.png");
                star.EndInit();
            }
            return star;
        }

        static SolidColorBrush Hex(string hex) { var b = (SolidColorBrush)new BrushConverter().ConvertFromString(hex); b.Freeze(); return b; }

        void Ui(Action a)
        {
            if (Dispatcher.CheckAccess()) a(); else Dispatcher.BeginInvoke(a);
        }

        // ------------------------------------------------------------ test hooks
        /// <summary>PYUNDLE_TEST_FLOW=1 presses the main button of the start and done screens by itself.</summary>
        void Test(Action next)
        {
            if (Environment.GetEnvironmentVariable("PYUNDLE_TEST_FLOW") != "1") return;
            var timer = new System.Windows.Threading.DispatcherTimer { Interval = TimeSpan.FromMilliseconds(600) };
            timer.Tick += (s, e) => { timer.Stop(); next(); };
            timer.Start();
        }

        int shotIndex;
        /// <summary>PYUNDLE_SHOT=folder saves each screen as a PNG there.</summary>
        void Shot()
        {
            string dir = Environment.GetEnvironmentVariable("PYUNDLE_SHOT");
            if (string.IsNullOrEmpty(dir)) return;
            int index = ++shotIndex;
            Dispatcher.BeginInvoke(new Action(() =>
            {
                try
                {
                    var visual = (FrameworkElement)Content;
                    var bmp = new RenderTargetBitmap((int)ActualWidth * 2, (int)ActualHeight * 2, 192, 192, PixelFormats.Pbgra32);
                    var dv = new DrawingVisual();
                    using (var dc = dv.RenderOpen()) { dc.DrawRectangle(Background, null, new Rect(0, 0, ActualWidth, ActualHeight)); dc.DrawRectangle(new VisualBrush(visual), null, new Rect(0, 0, ActualWidth, ActualHeight)); }
                    bmp.Render(dv);
                    var enc = new PngBitmapEncoder();
                    enc.Frames.Add(BitmapFrame.Create(bmp));
                    Directory.CreateDirectory(dir);
                    using (var f = File.Create(System.IO.Path.Combine(dir, index.ToString("00") + ".png"))) enc.Save(f);
                }
                catch (Exception) { }
            }), System.Windows.Threading.DispatcherPriority.ApplicationIdle);
        }
    }
}
