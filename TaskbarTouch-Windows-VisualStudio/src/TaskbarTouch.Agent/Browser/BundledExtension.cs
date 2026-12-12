using System.Security.Cryptography;

namespace TaskbarTouch.Agent.Browser;

/// <summary>
/// Public DEV identity for the unpacked extension. Not a secret or a signature check.
/// Chrome/Edge's exact allowed_origins remains the admission check. Before store
/// publication, replace this key/ID with the IDs allocated by the stores.
/// </summary>
internal static class BundledExtension
{
    public const string PublicKey = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAtA2xHjQzdT2GLsMN9Dc6ikuezuOg4f4hnZ3DJwtCId7r7Z2kdOyo7Ol1YWJjbp1+zw9eCVi1cNsTcHucmssUrd7TdpXqCFynrL32SYsKn53uHT+xxmo+chKF/5C0A1J1EILo3Z0chKTqCYtHyednFN1Mp7UbnF1S4uBqC6J1+2XS5z3MOC8lE3FcBd7otJ6beexPM6YXev9Qcd9pXTeBW8Gml+vbyFX+lDECoCouvjZkAzj1tmB9OCO9j4o7PI7g0rKlHykS/TGhDmvX3N73mvRc/Ir8L/XaR8jXXStt0tHCzVO7SFkkLmjd+okPvpAaDh0Fj7g/zU1bPWkBauoUmwIDAQAB";
    public const string Id = "ldhocjaoghajoalahkgkbifoheghdnig";
    public static string Origin => $"chrome-extension://{Id}/";
    internal static string ComputeId(string publicKey)
    {
        var digest = SHA256.HashData(Convert.FromBase64String(publicKey));
        return string.Concat(digest.Take(16).SelectMany(value => new[]
            { (char)('a' + (value >> 4)), (char)('a' + (value & 15)) }));
    }
}
