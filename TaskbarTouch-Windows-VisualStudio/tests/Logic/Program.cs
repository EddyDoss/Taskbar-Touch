using System.Buffers.Binary;
using System.Drawing;
using System.Text;
using TaskbarTouch.Agent.Browser;
using TaskbarTouch.Agent.Windows;

static void Check(bool condition, string label) {
    if (!condition) throw new Exception("ECHEC : " + label);
    Console.WriteLine("OK : " + label);
}
static async Task Throws<T>(Func<Task> call, string label) where T:Exception {
    try { await call(); } catch (T) { Console.WriteLine("OK : " + label); return; }
    throw new Exception("Exception attendue absente : " + label);
}
AgentProcessModeTests.Run();
Check(BundledExtension.ComputeId(BundledExtension.PublicKey) == BundledExtension.Id, "ID extension dérivé de la clé publique");
var appId = "Chrome._crx_" + new string('a',32);
Check(WindowAppIdentityResolver.BrowserForPwa("chrome",appId)=="chrome", "Identité applicative Chrome");
Check(WindowAppIdentityResolver.BrowserForPwa("msedge","MSEdge._crx_"+new string('b',32)+".Profile 1")=="edge", "Edge et profil séparés");
Check(WindowAppIdentityResolver.BrowserForPwa("chrome","Chrome.Default")==null, "Profil navigateur non pris pour PWA");
Check(WindowAppIdentityResolver.BrowserForPwa("cmd",appId)==null, "Processus incompatible rejeté");
Check(WindowAppIdentityResolver.BrowserForPwa("chrome","ChatGPT")==null, "Aucune détection par nom d'application");
var pwa = new WindowDto("native","Application","chrome","screen",pwaId:appId,pwaName:"Application",pwaBrowser:"chrome");
var popup = new PwaWindowMatcher.ChromiumWindow("parent","chrome",new Rectangle(0,0,800,900),"popup",1,"Application");
Check(PwaWindowMatcher.ConfirmedParents([pwa],[popup]).Contains("parent"), "Correspondance popup unique avec PWA native");
Check(PwaWindowMatcher.ConfirmedParents([pwa],[popup with {Kind="normal"}]).Count==0, "Fenêtre normale jamais masquée sur un simple titre");
var normal=pwa with {id="normal",pwaId=null,pwaName=null,pwaBrowser=null};
Check(PwaWindowMatcher.ConfirmedParents([pwa,normal],[popup]).Count==0, "Contre-candidat natif ordinaire empêche la déduplication");
Check(PwaWindowMatcher.ConfirmedParents([pwa],[popup,popup with{ParentId="parent2"}]).Count==0, "Deux candidats Chromium : conserver les deux");
Check(PwaWindowMatcher.ConfirmedParents([pwa with{minimized=true}],[popup]).Count==0, "PWA minimisée : géométrie non fiable non utilisée");
using var guard=new SemaphoreSlim(1,1);
using var memory=new MemoryStream();
var text="{\"titre\":\"Écran — 日本語 🚀\"}";
await NativeFrames.WriteAsync(memory,text,guard,CancellationToken.None);
using var fragmented=new FragmentedStream(memory.ToArray());
Check(await NativeFrames.ReadAsync(fragmented,CancellationToken.None)==text,"Trame UTF8 lue un octet à la fois");
Check(await NativeFrames.ReadAsync(fragmented,CancellationToken.None)==null,"Fin de flux normale");
await Throws<EndOfStreamException>(async()=> { using var m=new MemoryStream(new byte[]{1,2}); await NativeFrames.ReadAsync(m,CancellationToken.None); },"En-tête interrompu");
await Throws<InvalidDataException>(async()=> { var h=new byte[4];BinaryPrimitives.WriteUInt32LittleEndian(h,1_000_001);using var m=new MemoryStream(h);await NativeFrames.ReadAsync(m,CancellationToken.None);},"Trame trop volumineuse");
await Throws<DecoderFallbackException>(async()=> { using var m=new MemoryStream(new byte[]{1,0,0,0,255});await NativeFrames.ReadAsync(m,CancellationToken.None);},"UTF8 invalide rejeté");
var area = new Rectangle(-1921,-1080,1921,1081);
var left = TaskbarTouch.Agent.Remote.WindowLayout.Calculate(area,"left")!.Value;
var right = TaskbarTouch.Agent.Remote.WindowLayout.Calculate(area,"right")!.Value;
Check(left.Right==right.Left && left.Width+right.Width==area.Width,"R10 moitiés sans perte de pixel sur largeur impaire");
Check(right.Right==area.Right && left.Top==area.Top,"R10 coordonnées négatives et écran portrait");
Check(TaskbarTouch.Agent.Remote.WindowLayout.Calculate(area,"unknown")==null,"R10 disposition inconnue rejetée");
Check(TaskbarTouch.Agent.Remote.WindowLayout.Calculate(new Rectangle(0,0,99,99),"left")==null,"R10 surface trop petite rejetée");
// R10.2: consent/rate-limit logic only. NEVER call PowerCommands/ExitWindowsEx in these tests.
long now=100_000;
var power=new TaskbarTouch.Agent.Remote.PowerConfirmationStore(()=>now);
Check(power.Issue("phone","format")==null,"R10.2 arbitrary power command rejected");
var consent=power.Issue("phone","shutdown")!;
Check(consent.Length==48,"R10.2 unpredictable 192-bit confirmation token");
Check(!power.Consume("other","shutdown",consent),"R10.2 confirmation bound to authenticated device");
Check(!power.Consume("phone","restart",consent),"R10.2 confirmation bound to action");
Check(power.Consume("phone","shutdown",consent),"R10.2 one valid confirmation accepted");
Check(!power.Consume("phone","shutdown",consent),"R10.2 confirmation cannot be replayed");
Check(power.Issue("phone","restart")==null,"R10.2 cooldown after an accepted command");
now+=10_001;
var expired=power.Issue("phone","logoff")!;now+=30_001;
Check(!power.Consume("phone","logoff",expired),"R10.2 old confirmation rejected");
var superseded=power.Issue("phone","shutdown")!;
var replacement=power.Issue("phone","restart")!;
Check(!power.Consume("phone","shutdown",superseded),"R10.2 new dialog supersedes older dialog for same phone");
var otherPhone=power.Issue("second-phone","shutdown")!;
Check(power.Consume("phone","restart",replacement),"R10.2 replacement confirmation accepted");
now+=10_001;
Check(!power.Consume("second-phone","shutdown",otherPhone),"R10.2 accepted command invalidates pending confirmations");
using var declared=System.Text.Json.JsonDocument.Parse("""
 {"version":"0.4.2","extensionId":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","capabilities":["touchTab"]}
 """);
var caps=BrowserCapabilities.Read(declared.RootElement);
Check(caps.Supports("touchTab"),"R10.2 touch does not require unrelated layout feature");
Check(!caps.Supports("touchTab",optionalFavorite:true),"R10.2 optional favorite has its own feature gate");
Check(!caps.Supports("layoutTab"),"R10.2 missing capability remains missing despite version label");
using var legacy=System.Text.Json.JsonDocument.Parse("""
 {"capabilities":["touchTab","optionalFavorite","layoutTab"]}
 """);
Check(BrowserCapabilities.Read(legacy.RootElement).Supports("touchTab",true,true),"R10.2 real R10.1 legacy declaration remains compatible");
Check(!BrowserCapabilities.Empty.Received,"R10.2 unknown handshake is not classified as old version");
using var invalid=System.Text.Json.JsonDocument.Parse("""
 {"version":"nonsense","extensionId":"not an id","capabilities":"touchTab"}
 """);
var badCaps=BrowserCapabilities.Read(invalid.RootElement);
Check(!badCaps.Received&&badCaps.Version==""&&badCaps.ExtensionId=="","R10.2 malformed diagnostics bounded and rejected");
Console.WriteLine("LOGIQUE C# OK. Ceci n'est PAS un test WinForms, COM réel ou Native Messaging réel.");
sealed class FragmentedStream(byte[] data) : MemoryStream(data) {
    public override ValueTask<int> ReadAsync(Memory<byte> buffer,CancellationToken cancellationToken=default) =>
        base.ReadAsync(buffer[..Math.Min(1,buffer.Length)],cancellationToken);
}
