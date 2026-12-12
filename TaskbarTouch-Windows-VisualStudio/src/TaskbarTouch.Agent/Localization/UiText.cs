using System.Globalization;
using System.Resources;
using System.Runtime.CompilerServices;
using System.Windows.Forms;
using TaskbarTouch.Agent.Remote;
namespace TaskbarTouch.Agent.Localization;

internal static class UiText
{
    private static readonly ResourceManager Resources = new("TaskbarTouch.Agent.Localization.Strings", typeof(UiText).Assembly);
    private static readonly Dictionary<string,string> Keys = new(StringComparer.Ordinal) {
        ["Démarrage..."] = "Text_59278a84142e",
        ["Taskbar Touch — Agent Windows R10"] = "Text_8fc23ac3fa5a",
        ["Connexion & appareils"] = "Text_e671008bee04",
        ["Écrans et fenêtres"] = "Text_f28f1ec7fbd8",
        ["Aide & diagnostic"] = "Text_08c60ac679a5",
        ["Lancer l'agent à l'ouverture de ma session Windows"] = "Text_a39f3f131ac5",
        ["Sélectionne une fenêtre Chrome ou une PWA pour voir son identité Windows."] = "Text_04254de7f3f9",
        ["Taskbar Touch · Agent Windows"] = "Text_88b76b4f5bc6",
        ["Application en zone de notification ; association une seule fois."] = "Text_8a214f642822",
        ["Adresse réseau locale"] = "Text_ee120b36e720",
        ["Code d'association temporaire"] = "Text_aaf5ea95c361",
        ["Générer un nouveau code"] = "Text_8bc58e80d1b6",
        ["Empreinte HTTPS : comparez avec le téléphone au premier appairage"] = "Text_76c51a178bda",
        ["Appareils de confiance"] = "Text_0c15f5ef67d9",
        ["Nom"] = "Text_b2c124536d21",
        ["Date d'association"] = "Text_aede0991eb99",
        ["Supprimer l'appareil sélectionné"] = "Text_959e80693a5b",
        ["Révoquer cet appareil ? Il devra être réassocié."] = "Text_3c23d136237b",
        ["Confirmation"] = "Text_d743070540a1",
        ["Écrans Windows détectés automatiquement (aucun réglage modifié)"] = "Text_483f8fa64198",
        ["Écran"] = "Text_c61a9f55d325",
        ["Résolution"] = "Text_28b1f7cb2f0c",
        ["Position X / Y"] = "Text_e03d35a14998",
        ["Orientation"] = "Text_e3d11242200f",
        ["Titre"] = "Text_78e7920010aa",
        ["Détection"] = "Text_95b9fb951345",
        ["Fenêtres ouvertes · Agent R10 (v0.4.0) · sélectionnez une ligne pour le diagnostic PWA"] = "Text_5689522ee473",
        ["Navigateur / à vérifier"] = "Text_1886a9699c4b",
        ["Application Windows"] = "Text_094440ac28f9",
        ["Diagnostic indisponible"] = "Text_433188d9d1a0",
        ["Connexion Chrome / Edge · Native Messaging"] = "Text_cef3b039c3b9",
        ["L'extension communique uniquement avec l'agent Windows de votre session. Un seul TaskbarTouch.Agent.exe assure le tray et le pont local."] = "Text_fe51d1687229",
        ["1. Liaison automatique"] = "Text_2f17b7704ae8",
        ["L'extension R10 possède un ID stable : l'agent la reconnaît sans lire vos profils Chrome/Edge. Si une extension n'est pas trouvée, l'association manuelle ci-dessous reste disponible."] = "Text_a63180af220e",
        ["Détecter / réparer automatiquement"] = "Text_053c9c5b5bfe",
        ["Connexion Chromium"] = "Text_cca1350effea",
        ["2. Association par ID — secours fiable"] = "Text_2acfc6e21f9a",
        ["Chrome : chrome://extensions → Mode développeur → copier l'ID de Taskbar Touch"] = "Text_314f8e9c0d8e",
        ["Edge : edge://extensions → Mode développeur → copier l'ID de Taskbar Touch"] = "Text_aa1efd5238b6",
        ["Associer les ID et réparer la connexion"] = "Text_c1b938787a66",
        ["Association enregistrée"] = "Text_0534b16ffa8b",
        ["ID d'extension incorrect"] = "Text_4f47d85b0a2d",
        ["Les ID autorisés restent enregistrés au redémarrage. Le pont se répare aussi après déplacement de l'EXE. Quitter l'agent ne supprime pas l'association. Les extensions non autorisées n'ont aucun accès."] = "Text_ac1764ef32de",
        ["Le pont utilise Native Messaging et des pipes locaux Windows, sans port Internet."] = "Text_e9cbf1109b2f",
        ["Démarrage rapide"] = "Text_5aed35af5147",
        ["Pare-feu"] = "Text_3bc8408be5e7",
        ["Ouvrir les journaux"] = "Text_3ef6cc6e2877",
        ["1. Ouvrez Taskbar Touch sur Android et acceptez le Wi-Fi.\n2. L'application trouve normalement ce PC automatiquement.\n3. Au premier appairage, entrez sur le téléphone le code affiché ici.\n4. Le certificat HTTPS reste mémorisé : reconnexion sans PIN.\n5. Les boutons numérotés envoient la fenêtre sur l'écran Windows correspondant.\n\nSi la découverte échoue : saisissez l'adresse IP de ce PC (port 18766) dans Android.\nSi le réseau bloque les échanges Wi-Fi entre clients, contactez l'administrateur du réseau."] = "Text_4ff1d39970ff",
        ["Autoriser sur le réseau privé : TCP 18766, UDP 18767, et mDNS UDP 5353. Ne pas ouvrir les ports à Internet. Des commandes de pare-feu facultatives sont dans scripts/.\nSur un PC professionnel, demandez l'accord du service informatique."] = "Text_50e89291523d",
        ["● Service actif — HTTPS port 18766"] = "Text_1554737df5c4",
        ["● Service arrêté"] = "Text_4a1228c2a98b",
        ["Ouvrir Taskbar Touch"] = "Text_bdfd051f94f0",
        ["Afficher le code d'association"] = "Text_8ab37b111ad7",
        ["Ouvrir le dossier de diagnostics"] = "Text_ef5c67788663",
        ["Quitter complètement"] = "Text_fb6d77b46c8d",
        ["Taskbar Touch — démarrage..."] = "Text_5290ce98dfe4",
        ["Taskbar Touch — actif (HTTPS 18766)"] = "Text_bb03c4a9b310",
        ["Taskbar Touch — réseau indisponible"] = "Text_e97de105f8a1",
        ["ID Chrome · 32 lettres a-p"] = "Text_9145349d58ca",
        ["ID Edge · 32 lettres a-p"] = "Text_1f238cc1378d",
        ["Langue locale (le smartphone reste prioritaire)"] = "Text_3570d53740fc",
        ["Barre des tâches : masquage automatique"] = "Text_0ccf868b50fa",
        ["Barre des tâches : affichage normal"] = "Text_4359bdb6f971",
        ["Préférence pilotée par le smartphone connecté"] = "Text_7cfd454174f5",
        ["Connexion locale"] = "Design_eacef71ef0d8",
        ["Votre téléphone pilote les fenêtres de ce PC, sur votre réseau local."] = "Design_47ddd0da6146",
        ["Associer un smartphone"] = "Design_365017cd61c5",
        ["Fenêtres ouvertes"] = "Design_4d42835578f4",
        ["Le PC reste sous votre contrôle."] = "Design_94ea3765a0da",
        ["Revenir au tray"] = "Design_619e5430bc90",
        ["Association manuelle de secours"] = "Design_b7123e70f4fb",
        ["Utiliser uniquement si la liaison automatique échoue."] = "Design_be382430383c",
        ["Clair"] = "Design_addc12a8f809",
        ["Sombre"] = "Design_9a3477edfb6a",
        ["Bleu"] = "Design_573a30914f3e",
        ["Vert"] = "Design_ccd3bc7eac6c",
        ["Orange"] = "Design_78e7771b8b46",
        ["Violet"] = "Design_2a36428839a3",
        ["Rose"] = "Design_e10d850954a8",
        ["Apparence de l'agent"] = "Design_cf9760dd78a4",
        ["Même identité visuelle que le téléphone. Réglage local à cet agent."] = "Design_a9e5a913fca6",
        ["Barre des tâches Windows"] = "Design_9d130d0cea96",
        ["Écrans"] = "Design_8711492b254e",
        ["Appareils"] = "Design_3e419b4ff502",
        ["onglets"] = "Design_a7a983b860e4",
        ["Portrait"] = "Design_f71094c30160",
        ["Paysage"] = "Design_ddd784bbd3e2",
        ["Taskbar Touch — Agent Windows R10.2-HF1"] = "Design_8f462c63c39a",
    };
    private sealed class Remember { public string Source="", Output=""; }
    private static readonly ConditionalWeakTable<object,Remember> Originals = new();
    public static string T(string text)
    {
        if (LocalPreferences.Language != "en") return text;
        if (Keys.TryGetValue(text, out var key)) return Resources.GetString(key, CultureInfo.GetCultureInfo("en")) ?? text;
        if (text.StartsWith("Valide jusqu'à ", StringComparison.Ordinal)) return "Valid until " + text["Valide jusqu'à ".Length..];
        if (text.StartsWith("Nom : ", StringComparison.Ordinal)) return "Name: " + text[6..];
        if (text.StartsWith("● Extension connectée · ", StringComparison.Ordinal)) return text.Replace("Extension connectée", "Extension connected").Replace(" onglets", " tabs");
        return text; // Third-party diagnostics, window titles and app identities must not be rewritten.
    }
    private static string RememberText(object obj,string text)
    {
        var r=Originals.GetValue(obj, _ => new Remember());
        if(text!=r.Output)r.Source=text;
        return r.Output=T(r.Source);
    }
    public static void Apply(Control control)
    {
        if(control is TextBox box) box.PlaceholderText=RememberText(box,box.PlaceholderText);
        else if(control is not ListView && control is not ComboBox)control.Text=RememberText(control,control.Text);
        if(control is ListView list)foreach(ColumnHeader h in list.Columns)h.Text=RememberText(h,h.Text);
        foreach(Control child in control.Controls)Apply(child);
    }
    public static void Apply(ToolStrip strip)
    {foreach(ToolStripItem item in strip.Items)item.Text=RememberText(item,item.Text);}
}
