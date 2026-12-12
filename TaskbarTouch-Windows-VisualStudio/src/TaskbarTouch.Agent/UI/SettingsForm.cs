using System.Diagnostics;
using System.Drawing;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Windows.Forms;
using TaskbarTouch.Agent.Browser;
using TaskbarTouch.Agent.Core;
using TaskbarTouch.Agent.Windows;
using static TaskbarTouch.Agent.Localization.UiText;

namespace TaskbarTouch.Agent;

/// <summary>Agent dashboard. Appearance only: original pairing, native messaging and PWA services remain authoritative.</summary>
internal sealed class SettingsForm : Form
{
    private readonly TrayAgentContext _context;
    private AgentAppearance _appearance=AgentAppearance.Load();
    private AgentPalette _theme;
    private readonly Panel _pageHost=new() {Dock=DockStyle.Fill};
    private readonly List<Control> _pages=[];
    private readonly List<AgentButton> _nav=[];
    private readonly Label _status=new(), _bridge=new(), _pin=new(), _expires=new(), _finger=new(), _network=new();
    private readonly Label _identityDetails=new(), _summary=new();
    private readonly AgentListView _monitors, _windows, _trusted;
    private readonly AgentMonitorMap _monitorMap;
    private readonly TextBox _chromeExtensionId=new(), _edgeExtensionId=new();
    private readonly CheckBox _startup=new() {AutoSize=true};
    private readonly System.Windows.Forms.Timer _timer=new() {Interval=2800};
    private readonly Image _brandImage;
    private string _lastLanguage="";
    private bool _repairBusy, _syncing;
    private bool _constructing=true;
    private int _currentPage;
    private DateTime _lastNetworkRead;
    private string _networkText="";

    public SettingsForm(TrayAgentContext context)
    {
        _context=context;_theme=new AgentPalette(_appearance);
        AutoScaleMode=AutoScaleMode.Dpi;AutoScaleDimensions=new SizeF(96,96);
        Font=new Font("Segoe UI",10f);Text="Taskbar Touch — Agent Windows R10.2-HF1";
        ClientSize=new Size(1000,780);MinimumSize=new Size(640,500);StartPosition=FormStartPosition.CenterScreen;
        DoubleBuffered=true;ShowInTaskbar=true;ShowIcon=true;TopMost=false;
        try { Icon=Icon.ExtractAssociatedIcon(Environment.ProcessPath ?? "") ?? (Icon)SystemIcons.Application.Clone(); }
        catch { Icon=(Icon)SystemIcons.Application.Clone(); }
        _brandImage=Icon.ToBitmap();
        _monitorMap=new AgentMonitorMap(_theme){Height=D(160),Font=new Font("Segoe UI",12f,FontStyle.Bold)};
        _monitors=new AgentListView(_theme);_windows=new AgentListView(_theme);_trusted=new AgentListView(_theme);
        _chromeExtensionId.Text=BrowserHostRegistration.ManualChromeId;
        _edgeExtensionId.Text=BrowserHostRegistration.ManualEdgeId;
        _startup.Text="Lancer l'agent à l'ouverture de ma session Windows";
        _startup.Checked=StartupManager.Enabled;
        _startup.CheckedChanged+=(_,_)=>TryUi(()=>StartupManager.Enabled=_startup.Checked);
        _windows.SelectedIndexChanged+=(_,_)=> { if(!_syncing)UpdateIdentity(); };
        _timer.Tick+=(_,_)=>RefreshInfo();
        BuildShell();_timer.Start();RefreshInfo();
    }
    private int D(float logical)=>(int)Math.Round(logical*(_constructing?1f:DeviceDpi/96f));
    protected override void OnShown(EventArgs e)
    {
        base.OnShown(e);_constructing=false;
        var area=Screen.FromControl(this).WorkingArea;
        MinimumSize=new Size(Math.Min(MinimumSize.Width,area.Width),Math.Min(MinimumSize.Height,area.Height));
        if(Width>area.Width || Height>area.Height)Size=new Size(Math.Min(Width,area.Width),Math.Min(Height,area.Height));
        foreach(var page in _pages)page.PerformLayout();
        Location=new Point(Math.Clamp(Left,area.Left,Math.Max(area.Left,area.Right-Width)),
            Math.Clamp(Top,area.Top,Math.Max(area.Top,area.Bottom-Height)));
        FitColumns();_theme.ApplyFrame(this);
    }
    protected override void OnHandleCreated(EventArgs e){base.OnHandleCreated(e);_theme.ApplyFrame(this);}
    protected override void OnDpiChanged(DpiChangedEventArgs e)
    {
        base.OnDpiChanged(e);
        foreach(var page in _pages)page.PerformLayout();
        FitColumns();
    }
    protected override void OnFormClosed(FormClosedEventArgs e){_timer.Stop();base.OnFormClosed(e);}
    protected override void Dispose(bool disposing)
    {
        if(disposing){_timer.Dispose();_brandImage.Dispose();Icon?.Dispose();}
        base.Dispose(disposing);
    }
    private void TryUi(Action action)
    {
        try{action();}
        catch(Exception ex){MessageBox.Show(this,ex.Message,"Taskbar Touch",MessageBoxButtons.OK,MessageBoxIcon.Warning);}
    }
    private Label Label(string text,float size=10,bool bold=false,bool muted=false)
    {
        return new Label {Text=text,AutoSize=true,BackColor=Color.Transparent,ForeColor=muted?_theme.Muted:_theme.Text,
            Tag=muted?"design-muted":null,Font=new Font("Segoe UI",size,bold?FontStyle.Bold:FontStyle.Regular),Margin=new Padding(0,D(3),0,D(6))};
    }
    private void SetupLabel(Label label,float size,bool bold=false,bool muted=false)
    {
        label.AutoSize=true;label.BackColor=Color.Transparent;label.ForeColor=muted?_theme.Muted:_theme.Text;label.Tag=muted?"design-muted":null;
        label.Font=new Font("Segoe UI",size,bold?FontStyle.Bold:FontStyle.Regular);label.Margin=new Padding(0,D(3),0,D(7));
    }
    private AgentButton ActionButton(string text,Action action,bool primary=false)
    {
        var b=new AgentButton(_theme) {Text=text,Primary=primary,Height=D(46),Margin=new Padding(0,D(5),D(6),D(6)),
            Font=new Font("Segoe UI",10f,FontStyle.Bold),MinimumSize=new Size(D(120),D(44))};
        b.Click+=(_,_)=>action();return b;
    }
    private AdaptiveStackPanel Page()
    {
        return new AdaptiveStackPanel { Dock=DockStyle.Fill, AutoScroll=true,
            Padding=new Padding(0,0,0,D(4)), BackColor=_theme.Background };
    }
    private StackCard Card(AdaptiveStackPanel page,string heading,params Control[] contents)
    {
        var card=new StackCard(_theme) { Padding=new Padding(D(20),D(16),D(20),D(18)),
            Margin=new Padding(0,0,0,D(14)), MinimumSize=new Size(0,D(60)) };
        if(!string.IsNullOrEmpty(heading))card.Content.Controls.Add(Label(heading,13,true));
        foreach(var control in contents)card.Content.Controls.Add(control);
        page.Controls.Add(card);
        return card;
    }
    private void BuildShell()
    {
        SuspendLayout();BackColor=_theme.Background;ForeColor=_theme.Text;
        var layout=new TableLayoutPanel { Dock=DockStyle.Fill,ColumnCount=1,RowCount=4,
            Padding=new Padding(D(16)),BackColor=_theme.Background,Margin=Padding.Empty };
        layout.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,100));
        layout.RowStyles.Add(new RowStyle(SizeType.Absolute,D(88)));
        layout.RowStyles.Add(new RowStyle(SizeType.Absolute,D(68)));
        layout.RowStyles.Add(new RowStyle(SizeType.Percent,100));
        layout.RowStyles.Add(new RowStyle(SizeType.Absolute,D(62)));

        var brand=new GlassCard(_theme) { Dock=DockStyle.Fill, Margin=new Padding(0,0,0,D(12)), Padding=new Padding(D(16),D(10),D(16),D(10)) };
        var header=new TableLayoutPanel {Dock=DockStyle.Fill,ColumnCount=3,RowCount=1,BackColor=Color.Transparent,Margin=Padding.Empty};
        header.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute,D(58)));
        header.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,62));
        header.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,38));
        header.RowStyles.Add(new RowStyle(SizeType.Percent,100));
        header.Controls.Add(new PictureBox {Image=_brandImage,SizeMode=PictureBoxSizeMode.Zoom,Dock=DockStyle.Fill,
            Margin=new Padding(0,0,D(10),0),BackColor=Color.Transparent},0,0);
        var titles=new AdaptiveStackPanel {Dock=DockStyle.Fill,BackColor=Color.Transparent,Tag="design-card-content"};
        var title=Label("Taskbar Touch",20,true);title.Margin=Padding.Empty;
        titles.Controls.Add(title);
        var edition=Label("AGENT WINDOWS · R10.2-HF1",9,false,true);edition.Margin=Padding.Empty;titles.Controls.Add(edition);
        header.Controls.Add(titles,1,0);
        _summary.AutoSize=false;_summary.AutoEllipsis=true;_summary.TextAlign=ContentAlignment.MiddleRight;_summary.Dock=DockStyle.Fill;
        _summary.Padding=new Padding(D(8),0,0,0);_summary.BackColor=Color.Transparent;_summary.ForeColor=_theme.Muted;
        header.Controls.Add(_summary,2,0);brand.Controls.Add(header);layout.Controls.Add(brand,0,0);

        // No fixed sidebar stealing width from the data. Four equal, keyboard-accessible tabs.
        var navigation=new TableLayoutPanel {Dock=DockStyle.Fill,ColumnCount=4,RowCount=1,BackColor=_theme.Background,Margin=Padding.Empty};
        var labels=new[]{"Connexion & appareils","Écrans et fenêtres","Chrome / Edge","Aide & diagnostic"};
        for(int i=0;i<4;i++) {
            navigation.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,25));
            int index=i;var b=ActionButton(labels[i],()=>ShowPage(index));b.Dock=DockStyle.Fill;
            b.MinimumSize=Size.Empty;b.Margin=new Padding(i==0?0:D(4),0,i==3?0:D(4),D(12));
            navigation.Controls.Add(b,i,0);_nav.Add(b);
        }
        navigation.RowStyles.Add(new RowStyle(SizeType.Percent,100));layout.Controls.Add(navigation,0,1);
        _pageHost.BackColor=_theme.Background;_pageHost.Margin=Padding.Empty;layout.Controls.Add(_pageHost,0,2);
        _pages.Add(ConnectionPage());_pages.Add(WindowsPage());_pages.Add(BrowserPage());_pages.Add(HelpPage());
        foreach(var page in _pages){page.Visible=false;_pageHost.Controls.Add(page);}

        var footer=new TableLayoutPanel {Dock=DockStyle.Fill,ColumnCount=3,RowCount=1,Margin=new Padding(0,D(8),0,0),BackColor=_theme.Background};
        footer.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,40));footer.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,30));footer.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,30));
        footer.RowStyles.Add(new RowStyle(SizeType.Percent,100));
        var note=Label("Le PC reste sous votre contrôle.",9,false,true);note.AutoSize=false;note.Dock=DockStyle.Fill;note.TextAlign=ContentAlignment.MiddleLeft;
        footer.Controls.Add(note,0,0);
        var hide=ActionButton("Revenir au tray",()=>Close());hide.Dock=DockStyle.Fill;hide.MinimumSize=Size.Empty;footer.Controls.Add(hide,1,0);
        var quit=ActionButton("Quitter complètement",()=>_context.RequestQuit());quit.Dock=DockStyle.Fill;quit.MinimumSize=Size.Empty;footer.Controls.Add(quit,2,0);
        layout.Controls.Add(footer,0,3);
        Controls.Add(layout);ShowPage(0);Localization.UiText.Apply(this);ResumeLayout(true);
    }
    private void ShowPage(int index)
    {
        _currentPage=index;_pageHost.SuspendLayout();
        for(int i=0;i<_pages.Count;i++){_pages[i].Visible=i==index;_nav[i].Selected=i==index;_nav[i].Invalidate();}
        _pages[index].BringToFront();_pageHost.ResumeLayout(true);
        _pages[index].PerformLayout();
        FitColumns();
    }
    private Control ConnectionPage()
    {
        var page=Page();
        SetupLabel(_status,12,true);SetupLabel(_network,10,false,true);
        Card(page,"Connexion locale",_status,_network,Label("Votre téléphone pilote les fenêtres de ce PC, sur votre réseau local.",10,false,true));
        SetupLabel(_pin,36,true);_pin.Font=new Font("Consolas",36f,FontStyle.Bold);_pin.ForeColor=_theme.AccentText;
        SetupLabel(_expires,9,false,true);SetupLabel(_finger,9,false,true);
        Card(page,"Associer un smartphone",Label("Code d'association temporaire",10,false,true),_pin,_expires,
            ActionButton("Générer un nouveau code",()=>{_context.Pairing.RenewPin();RefreshInfo();},true),
            Label("Empreinte HTTPS : comparez avec le téléphone au premier appairage",9,false,true),_finger);
        _trusted.Columns.Add("Nom",300);_trusted.Columns.Add("Date d'association",230);_trusted.Height=D(128);
        _trusted.SizeChanged+=(_,_)=>FitColumns();
        Card(page,"Appareils de confiance",_trusted,ActionButton("Supprimer l'appareil sélectionné",()=>{
            if(_trusted.SelectedItems.Count==0)return;
            if(MessageBox.Show(this,T("Révoquer cet appareil ? Il devra être réassocié."),T("Confirmation"),MessageBoxButtons.YesNo,MessageBoxIcon.Question)!=DialogResult.Yes)return;
            _context.Settings.RemoveDevice(_trusted.SelectedItems[0].Tag!.ToString()!);RefreshInfo();
        }),_startup);
        _startup.ForeColor=_theme.Text;_startup.BackColor=Color.Transparent;
        return page;
    }
    private Control WindowsPage()
    {
        var page=Page();
        _monitors.Columns.Add("Écran",120);_monitors.Columns.Add("Résolution",120);_monitors.Columns.Add("Position X / Y",120);_monitors.Columns.Add("Orientation",100);
        _monitors.Height=D(160);_monitors.SizeChanged+=(_,_)=>FitColumns();
        Card(page,"Écrans et fenêtres",Label("Écrans Windows détectés automatiquement (aucun réglage modifié)",10,false,true),_monitorMap,_monitors);
        _windows.Columns.Add("Application",150);_windows.Columns.Add("Titre",250);_windows.Columns.Add("Écran",85);_windows.Columns.Add("Détection",145);
        _windows.ShowItemToolTips=true;_windows.Height=D(280);_windows.SizeChanged+=(_,_)=>FitColumns();
        SetupLabel(_identityDetails,9,false,true);
        Card(page,"Fenêtres ouvertes",Label("Sélectionne une fenêtre Chrome ou une PWA pour voir son identité Windows.",10,false,true),_windows,_identityDetails);
        return page;
    }
    private Control BrowserPage()
    {
        var page=Page();SetupLabel(_bridge,10,true);
        var repair=ActionButton("Détecter / réparer automatiquement",()=>{},true);
        repair.Click+=async(_,_)=>{
            if(_repairBusy)return;_repairBusy=true;repair.Enabled=false;
            try {
                string result=await Task.Run(BrowserHostRegistration.RepairAutomatic);
                if(IsDisposed || Disposing)return;_bridge.Text=result;RefreshInfo();
                MessageBox.Show(this,result,T("Connexion Chromium"),MessageBoxButtons.OK,MessageBoxIcon.Information);
            } catch(Exception ex){if(!IsDisposed)MessageBox.Show(this,ex.Message,T("Connexion Chromium"));}
            finally{_repairBusy=false;if(!repair.IsDisposed)repair.Enabled=true;}
        };
        Card(page,"Chrome / Edge",_bridge,Label("L'extension communique uniquement avec l'agent Windows de votre session. Un seul TaskbarTouch.Agent.exe assure le tray et le pont local.",10,false,true),repair);
        SetupTextBox(_chromeExtensionId,"ID Chrome · 32 lettres a-p");SetupTextBox(_edgeExtensionId,"ID Edge · 32 lettres a-p");
        Card(page,"Association manuelle de secours",Label("Utiliser uniquement si la liaison automatique échoue.",10,false,true),
            Label("Chrome : chrome://extensions → Mode développeur → copier l'ID de Taskbar Touch",9,false,true),_chromeExtensionId,
            Label("Edge : edge://extensions → Mode développeur → copier l'ID de Taskbar Touch",9,false,true),_edgeExtensionId,
            ActionButton("Associer les ID et réparer la connexion",()=>TryUi(()=>{
                string result=BrowserHostRegistration.RegisterManual(_chromeExtensionId.Text,_edgeExtensionId.Text);
                _bridge.Text=result;MessageBox.Show(this,result,T("Association enregistrée"),MessageBoxButtons.OK,MessageBoxIcon.Information);
            })),Label("Les ID autorisés restent enregistrés au redémarrage. Le pont se répare aussi après déplacement de l'EXE. Quitter l'agent ne supprime pas l'association. Les extensions non autorisées n'ont aucun accès.",9,false,true));
        return page;
    }
    private void SetupTextBox(TextBox box,string hint)
    {
        box.PlaceholderText=hint;box.BorderStyle=BorderStyle.FixedSingle;box.BackColor=_theme.Background;box.ForeColor=_theme.Text;
        box.Font=new Font("Consolas",11f);box.Margin=new Padding(0,D(6),0,D(12));
    }
    private Control HelpPage()
    {
        var page=Page();
        var themeRow=new FlowLayoutPanel{AutoSize=false,WrapContents=true,BackColor=Color.Transparent,Margin=Padding.Empty,Padding=Padding.Empty,Tag="design-card-content"};
        foreach(bool light in new[]{false,true}) {
            bool selected=light;
            var b=ActionButton(light?"Clair":"Sombre",()=>SetAppearance(_appearance with{Light=selected}));
            b.Width=D(140);b.Tag=light?"theme-light":"theme-dark";b.Selected=_appearance.Light==light;themeRow.Controls.Add(b);
        }
        var accents=new FlowLayoutPanel{AutoSize=false,WrapContents=true,BackColor=Color.Transparent,Margin=Padding.Empty,Padding=Padding.Empty,Tag="design-card-content"};
        foreach(string choice in new[]{"Bleu","Vert","Orange","Violet","Rose"}) {
            string selected=choice;
            var b=ActionButton(choice,()=>SetAppearance(_appearance with{Accent=selected}));
            b.Width=D(100);b.Tag="accent:"+choice;b.Selected=_appearance.Accent==choice;accents.Controls.Add(b);
        }
        Card(page,"Apparence de l'agent",Label("Même identité visuelle que le téléphone. Réglage local à cet agent.",10,false,true),themeRow,accents);
        var languageRow=new FlowLayoutPanel{AutoSize=false,WrapContents=true,BackColor=Color.Transparent,Margin=Padding.Empty,Padding=Padding.Empty,Tag="design-card-content"};
        foreach(string language in new[]{"fr","en"}) {
            string selected=language;var b=ActionButton(language=="fr"?"Français":"English",()=>{Remote.LocalPreferences.Update(selected,null,false);RefreshInfo();});
            b.Width=D(140);languageRow.Controls.Add(b);
        }
        Card(page,"Langue locale (le smartphone reste prioritaire)",languageRow);
        Card(page,"Barre des tâches Windows",ActionButton("Barre des tâches : masquage automatique",()=>SetTaskbar(true)),
            ActionButton("Barre des tâches : affichage normal",()=>SetTaskbar(false)));
        Card(page,"Aide & diagnostic",Label("Démarrage rapide",11,true),Label("1. Ouvrez Taskbar Touch sur Android et acceptez le Wi-Fi.\n2. L'application trouve normalement ce PC automatiquement.\n3. Au premier appairage, entrez sur le téléphone le code affiché ici.\n4. Le certificat HTTPS reste mémorisé : reconnexion sans PIN.\n5. Les boutons numérotés envoient la fenêtre sur l'écran Windows correspondant.\n\nSi la découverte échoue : saisissez l'adresse IP de ce PC (port 18766) dans Android.\nSi le réseau bloque les échanges Wi-Fi entre clients, contactez l'administrateur du réseau.",10,false,true),
            Label("Pare-feu",11,true),Label("Autoriser sur le réseau privé : TCP 18766, UDP 18767, et mDNS UDP 5353. Ne pas ouvrir les ports à Internet. Des commandes de pare-feu facultatives sont dans scripts/.\nSur un PC professionnel, demandez l'accord du service informatique.",9,false,true),
            ActionButton("Ouvrir les journaux",()=>TryUi(()=>Process.Start(new ProcessStartInfo("explorer.exe",$"\"{AgentPaths.Root}\""){UseShellExecute=true}))));
        return page;
    }
    private void SetTaskbar(bool hide)
    {
        if(Remote.LocalPreferences.PhonePriority){MessageBox.Show(this,T("Préférence pilotée par le smartphone connecté"));return;}
        TryUi(()=>Remote.TaskbarState.Set(hide));
    }
    private void SetAppearance(AgentAppearance appearance)
    {
        TryUi(()=>{
            appearance.Save();_appearance=appearance;_theme=new AgentPalette(appearance);
            ApplyPalette(this);_theme.ApplyFrame(this);RefreshInfo();Invalidate(true);
        });
    }
    private void ApplyPalette(Control root)
    {
        root.ForeColor=root.Tag as string=="design-muted"?_theme.Muted:_theme.Text;
        if(root is GlassCard card){card.Theme=_theme;card.BackColor=_theme.Surface;}
        else if(root is AgentButton button){button.Theme=_theme;button.BackColor=_theme.Surface;
            if(button.Tag is string setting)button.Selected=setting=="theme-light"?_appearance.Light:setting=="theme-dark"?!_appearance.Light:setting=="accent:"+_appearance.Accent;}
        else if(root is AgentMonitorMap map){map.Theme=_theme;map.BackColor=_theme.Surface;}
        else if(root is AgentListView list){list.Theme=_theme;list.BackColor=_theme.Surface;}
        else if(root is TextBox){root.BackColor=_theme.Background;}
        else if(root is Label || root is CheckBox || root is PictureBox){root.BackColor=Color.Transparent;}
        else if(root.Tag as string=="design-card-content")root.BackColor=Color.Transparent;
        else root.BackColor=root.Parent is GlassCard?_theme.Surface:_theme.Background;
        foreach(Control child in root.Controls)ApplyPalette(child);
        root.Invalidate();
    }
    private void FitColumns()
    {
        static void Fit(ListView list,params float[] shares){
            if(list.Columns.Count!=shares.Length || list.ClientSize.Width<=40)return;
            int width=list.ClientSize.Width-SystemInformation.VerticalScrollBarWidth-4;
            for(int i=0;i<shares.Length;i++)list.Columns[i].Width=Math.Max(24,(int)(width*shares[i]));
        }
        Fit(_monitors,.23f,.24f,.28f,.25f);Fit(_windows,.21f,.35f,.15f,.29f);Fit(_trusted,.57f,.43f);
    }
    private sealed record ListRow(string Key,string[] Cells,object? Data,string Hint="");
    private static void SyncList(ListView list,IEnumerable<ListRow> source)
    {
        var rows=source.ToList();var found=rows.Select(x=>x.Key).ToHashSet(StringComparer.Ordinal);
        var selected=list.SelectedItems.Cast<ListViewItem>().Select(x=>x.Name).ToHashSet();
        string? top=null;try{top=list.TopItem?.Name;}catch{}
        list.BeginUpdate();
        try {
            foreach(var stale in list.Items.Cast<ListViewItem>().Where(x=>!found.Contains(x.Name)).ToArray())list.Items.Remove(stale);
            foreach(var row in rows) {
                var item=list.Items[row.Key];
                if(item==null){item=new ListViewItem(row.Cells){Name=row.Key};list.Items.Add(item);}
                else for(int i=0;i<row.Cells.Length;i++)if(item.SubItems[i].Text!=row.Cells[i])item.SubItems[i].Text=row.Cells[i];
                item.Tag=row.Data;item.ToolTipText=row.Hint;item.Selected=selected.Contains(row.Key);
            }
            if(top!=null && list.Items.ContainsKey(top))try{list.TopItem=list.Items[top];}catch{}
        } finally {list.EndUpdate();}
    }
    private void UpdateIdentity()
    {
        if(_windows.SelectedItems.Count>0 && _windows.SelectedItems[0].Tag is WindowDto w)
            _identityDetails.Text=$"AppUserModelID : {w.observedAppId ?? "—"}\n{w.identityDiagnosis ?? "—"}";
        else _identityDetails.Text=T("Sélectionne une fenêtre Chrome ou une PWA pour voir son identité Windows.");
    }
    private static string[] LocalIps()=>NetworkInterface.GetAllNetworkInterfaces()
        .Where(x=>x.OperationalStatus==OperationalStatus.Up && x.NetworkInterfaceType is NetworkInterfaceType.Ethernet or NetworkInterfaceType.Wireless80211)
        .SelectMany(x=>x.GetIPProperties().UnicastAddresses).Select(x=>x.Address)
        .Where(x=>x.AddressFamily==AddressFamily.InterNetwork && !IPAddress.IsLoopback(x)).Select(x=>x.ToString()).Distinct().Take(8).ToArray();
    private void RefreshInfo()
    {
        if(IsDisposed || Disposing)return;
        _context.Windows.RefreshInBackground();
        var displays=DisplayManager.GetDisplays();
        _monitorMap.UpdateScreens(displays);
        _status.Text=_context.Running?T("● Service actif — HTTPS port 18766"):T("● Service arrêté")+" "+_context.LastError;
        _status.ForeColor=_context.Running?(_theme.Light?Color.FromArgb(24,118,79):Color.FromArgb(100,226,175)):(_theme.Light?Color.FromArgb(170,50,65):Color.FromArgb(255,161,173));
        if(DateTime.UtcNow-_lastNetworkRead>TimeSpan.FromSeconds(30)) {
            try{_networkText=Environment.MachineName+" · "+string.Join(" · ",LocalIps());}
            catch{_networkText=Environment.MachineName;}_lastNetworkRead=DateTime.UtcNow;
        }
        _network.Text=_networkText;_network.ForeColor=_theme.Muted;
        _summary.Text=$"{Environment.MachineName}\n{displays.Count} {T("Écrans")} · {_context.Settings.Devices.Count} {T("Appareils")}";
        _summary.ForeColor=_theme.Muted;
        _pin.Text=_context.Pairing.CurrentPin;_pin.ForeColor=_theme.AccentText;
        _expires.Text=T("Valide jusqu'à ")+_context.Pairing.PinExpiresUtc.ToLocalTime().ToString("HH:mm:ss");_expires.ForeColor=_theme.Muted;
        _finger.Text=_context.Identity.Fingerprint;_finger.ForeColor=_theme.Muted;
        _bridge.Text=_context.Browser.HasConnectedExtensions?T("● Extension connectée · ")+_context.Browser.TabCount+" "+T("onglets")+"\n"+BrowserHostRegistration.Status:BrowserHostRegistration.Status;
        var connectionDetails=_context.Browser.ConnectionSummary();
        if(connectionDetails.Length>0)_bridge.Text+="\n"+connectionDetails;
        _bridge.ForeColor=_theme.Text;
        _syncing=true;
        try {
            SyncList(_monitors,displays.Select(s=>new ListRow(s.id,[s.label,$"{s.width} × {s.height}",$"{s.x} / {s.y}",T(s.height>s.width?"Portrait":"Paysage")],s)));
            SyncList(_windows,_context.Windows.CachedWindows.Take(300).Select(w=>{
                bool pwa=!string.IsNullOrWhiteSpace(w.pwaId) && !string.IsNullOrWhiteSpace(w.pwaBrowser);
                string name=pwa?(!string.IsNullOrWhiteSpace(w.pwaName)?w.pwaName!:w.title):w.application;
                string detection=pwa?$"PWA · {w.pwaBrowser}":w.application.Equals("chrome",StringComparison.OrdinalIgnoreCase)||w.application.Equals("msedge",StringComparison.OrdinalIgnoreCase)?T("Navigateur / à vérifier"):T("Application Windows");
                var screen=displays.FirstOrDefault(x=>string.Equals(x.id,w.monitorId,StringComparison.OrdinalIgnoreCase));
                return new ListRow(w.id,[name,w.title,screen?.label ?? w.monitorId,detection],w,$"{w.identityDiagnosis}\nAppUserModelID: {w.observedAppId ?? "—"}");
            }));
            SyncList(_trusted,_context.Settings.Devices.Select(t=>new ListRow(t.DeviceId,[t.Name,t.PairedUtc.ToLocalTime().ToString("g")],t.DeviceId)));
        } finally{_syncing=false;}
        UpdateIdentity();_identityDetails.ForeColor=_theme.Muted;
        if(_currentPage>=0 && _currentPage<_pages.Count)_pages[_currentPage].PerformLayout();
        if(_lastLanguage!=Remote.LocalPreferences.Language) {
            _lastLanguage=Remote.LocalPreferences.Language;Localization.UiText.Apply(this);
            foreach(var page in _pages)page.PerformLayout();
            FitColumns();
        }
    }
}
