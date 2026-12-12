using System.Drawing;
using System.Windows.Forms;
using TaskbarTouch.Agent.Browser;
using TaskbarTouch.Agent.Core;
using TaskbarTouch.Agent.Network;
using TaskbarTouch.Agent.Windows;

namespace TaskbarTouch.Agent;

internal sealed class TrayAgentContext : ApplicationContext
{
    private readonly AgentSettingsStore _settings = new();
    private readonly CertificateIdentity _identity;
    private readonly PairingAuthority _pair;
    private readonly WindowManager _windows = new();
    private readonly BrowserBridgeHub _browser = new();
    private readonly UiDispatcher _ui = new();
    private readonly UdpDiscoveryServer _udp = new();
    private readonly MdnsResponder _mdns = new();
    private readonly ApiServer _api;
    private readonly NotifyIcon _tray;
    private readonly System.Windows.Forms.Timer _browserSync = new() { Interval = 90000 };
    private readonly CancellationTokenSource _lifetime = new();
    private bool _exiting;
    private readonly EventWaitHandle _quitRequest = new(false, EventResetMode.AutoReset, AgentProcessArguments.QuitEventName);
    private RegisteredWaitHandle? _quitWatcher;
    private SettingsForm? _form;
    private bool _running;
    private bool _closed;
    public string LastError { get; private set; } = "";
    public bool Running => _running;
    public AgentSettingsStore Settings => _settings;
    public CertificateIdentity Identity => _identity;
    public PairingAuthority Pairing => _pair;
    public BrowserBridgeHub Browser => _browser;
    public WindowManager Windows => _windows;

    public TrayAgentContext()
    {
        _identity = new CertificateIdentity(_settings);
        _pair = new PairingAuthority(_settings);
        _api = new ApiServer(_settings, _identity, _pair, _windows, _browser, _ui);
        var menu = new ContextMenuStrip();
        menu.Items.Add("Ouvrir Taskbar Touch", null, (_, _) => OpenSettings());
        menu.Items.Add("Afficher le code d'association", null, (_, _) => OpenSettings());
        menu.Items.Add("Ouvrir le dossier de diagnostics", null, (_, _) =>
            System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo("explorer.exe", $"\"{AgentPaths.Root}\"") { UseShellExecute = true }));
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add("Quitter complètement", null, (_, _) => QuitCompletely());
        _tray = new NotifyIcon
        {
            Icon = CreateTrayIcon(),
            Text = "Taskbar Touch — démarrage...",
            ContextMenuStrip = menu,
            Visible = true
        };
        menu.Opening += (_, _) => Localization.UiText.Apply(menu);
        _tray.DoubleClick += (_, _) => OpenSettings();
        _browserSync.Tick += (_, _) => _ = Task.Run(BrowserHostRegistration.RefreshAutomatic);
        _browserSync.Start();
        _quitWatcher = ThreadPool.RegisterWaitForSingleObject(_quitRequest, (_, _) =>
        {
            _ = _ui.RunAsync(() => { RequestQuit(); return true; });
        }, null, Timeout.Infinite, false);
        // Toujours démarrer UNIQUEMENT en tray, sans aucune fenêtre qui vole le focus.
        // Le premier appairage est accessible via clic sur la roue près de l'horloge.
        // Ne jamais forcer l'affichage de la barre des tâches Windows.
        _ = StartServicesAsync();
    }

    private async Task StartServicesAsync()
    {
        try
        {
            await _api.StartAsync(_lifetime.Token);
            if (_exiting || _lifetime.IsCancellationRequested) return;
            _browser.Start();
            _udp.Start();
            _mdns.Start();
            _ = Task.Run(BrowserHostRegistration.RefreshAutomatic);
            _running = true;
            UpdateTrayTooltip();
            AgentLog.Write("Taskbar Touch est prêt");
        }
        catch (Exception ex)
        {
            LastError = ex.Message;
            AgentLog.Write("Démarrage réseau impossible", ex);
            UpdateTrayTooltip();
            // Pas de ballon répété : les notifications de tray peuvent faire ressortir
            // la barre des tâches Windows quand le masquage automatique est activé.
            AgentLog.Write("Ouvrez les paramètres tray pour le diagnostic réseau.");
        }
    }

    private void UpdateTrayTooltip()
    {
        if (_closed) return;
        _ = _ui.RunAsync(() =>
        {
            _tray.Text = _running ? "Taskbar Touch — actif (HTTPS 18766)" : "Taskbar Touch — réseau indisponible";
            return true;
        });
    }

    public void OpenSettings()
    {
        if (_exiting || _closed) return;
        if (_form is null || _form.IsDisposed)
        {
            _form = new SettingsForm(this);
            _form.FormClosed += (_, _) => _form = null;
            _form.Show();
        }
        else
        {
            if (_form.WindowState == FormWindowState.Minimized) _form.WindowState = FormWindowState.Normal;
            _form.Show();
            _form.Activate();
        }
    }

    private static Icon CreateTrayIcon()
    {
        // EXACTEMENT la même identité TT que la fenêtre Windows, Android et l'extension.
        try
        {
            var exe = Environment.ProcessPath;
            if (exe != null) return Icon.ExtractAssociatedIcon(exe) ?? (Icon)SystemIcons.Application.Clone();
        }
        catch (Exception ex) { AgentLog.Write("Icône agent non disponible", ex); }
        return (Icon)SystemIcons.Application.Clone();
    }

    public void RequestQuit() => QuitCompletely();

    private async void QuitCompletely()
    {
        if (_exiting) return;
        _exiting = true;
        _browserSync.Stop();
        _tray.Visible = false;
        _form?.Hide();
        // Notify before closing pipes; cancellation alone cannot tell the browser why we left.
        await _browser.NotifyAgentStoppedAsync();
        _lifetime.Cancel();
        // Conserver l'autorisation Native Messaging : au redémarrage de l'agent,
        // Chrome peut relancer son hôte et le manifeste pointe encore vers le même EXE.
        // L'hôte technique lancé hors agent quitte dès qu'aucun pipe n'est disponible.
        _ui.Stop(); // Complete waiting requests before the UI message loop exits.
        _form?.Close();
        ExitThread();
    }

    protected override void ExitThreadCore()
    {
        if (_closed) return;
        _closed = true;
        _quitWatcher?.Unregister(null);
        _quitWatcher = null;
        _quitRequest.Dispose();
        _ui.Stop();
        _lifetime.Cancel();
        _browserSync.Stop();
        _browserSync.Dispose();
        _tray.Visible = false;
        // Ne pas révoquer les associations au simple arrêt. Elles sont locales et persistantes.
        _udp.Dispose(); _mdns.Dispose(); _browser.Dispose();
        try { _api.DisposeAsync().AsTask().GetAwaiter().GetResult(); } catch { }
        _identity.Dispose(); _tray.Icon?.Dispose(); _tray.Dispose(); _ui.Dispose();
        _lifetime.Dispose();
        base.ExitThreadCore();
    }
}
