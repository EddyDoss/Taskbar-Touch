using System.Text.Json;
namespace TaskbarTouch.Agent.Browser;

/// <summary>Actual negotiated features, not a product-name or unrelated-feature version guess.</summary>
internal sealed record BrowserCapabilities(bool Received, IReadOnlySet<string> Features, string Version, string ExtensionId)
{
    public static BrowserCapabilities Empty { get; } = new(false,new HashSet<string>(),"","");
    public static BrowserCapabilities Read(JsonElement message)
    {
        bool received = message.TryGetProperty("capabilities",out var values) && values.ValueKind==JsonValueKind.Array;
        var features = new HashSet<string>(StringComparer.Ordinal);
        if(received) foreach(var value in values.EnumerateArray().Take(64))
            if(value.ValueKind==JsonValueKind.String && value.GetString() is {Length: >0 and <=40} f &&
               f.All(char.IsAsciiLetterOrDigit)) features.Add(f);
        string Text(string key) => message.TryGetProperty(key,out var value) && value.ValueKind==JsonValueKind.String ? value.GetString()??"" : "";
        string version=Text("version"); if(!System.Version.TryParse(version,out _))version="";
        string id=Text("extensionId"); if(id.Length!=32 || id.Any(c=>c<'a'||c>'p'))id="";
        return new(received,features,version,id);
    }
    public bool Supports(string command, bool optionalFavorite=false, bool touchModes=false)
    {
        if(!Received || !Features.Contains(command))return false;
        if(optionalFavorite && !Features.Contains("optionalFavorite"))return false;
        // R10/R10.1 already implement these modes but advertise them through this documented pair.
        bool modes=Features.Contains("touchModes") ||
            (Features.Contains("optionalFavorite") && Features.Contains("layoutTab"));
        return !touchModes || modes;
    }
}
