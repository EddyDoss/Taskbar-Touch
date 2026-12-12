using System.Security.Cryptography;
using System.Security.Cryptography.X509Certificates;
using System.Net;

namespace TaskbarTouch.Agent.Core;

/// <summary>Certificate is stored with its private key in the CURRENT USER Windows certificate store.</summary>
internal sealed class CertificateIdentity : IDisposable
{
    public X509Certificate2 Certificate { get; }
    public string Fingerprint => Convert.ToHexString(SHA256.HashData(Certificate.RawData));

    public CertificateIdentity(AgentSettingsStore settings)
    {
        using var store = new X509Store(StoreName.My, StoreLocation.CurrentUser);
        store.Open(OpenFlags.ReadWrite);
        if (!string.IsNullOrWhiteSpace(settings.CertificateThumbprint))
        {
            var found = store.Certificates.Find(X509FindType.FindByThumbprint,
                settings.CertificateThumbprint, validOnly: false);
            var valid = found.Cast<X509Certificate2>().FirstOrDefault(x => x.HasPrivateKey && x.NotAfter > DateTime.Now);
            if (valid is not null)
            {
                Certificate = valid;
                return;
            }
        }

        using var rsa = RSA.Create(3072);
        var req = new CertificateRequest("CN=TaskbarTouch Agent", rsa,
            HashAlgorithmName.SHA256, RSASignaturePadding.Pkcs1);
        req.CertificateExtensions.Add(new X509BasicConstraintsExtension(false, false, 0, true));
        req.CertificateExtensions.Add(new X509KeyUsageExtension(X509KeyUsageFlags.DigitalSignature |
            X509KeyUsageFlags.KeyEncipherment, true));
        req.CertificateExtensions.Add(new X509EnhancedKeyUsageExtension(
            new OidCollection { new Oid("1.3.6.1.5.5.7.3.1") }, true));
        var san = new SubjectAlternativeNameBuilder();
        san.AddDnsName(Environment.MachineName);
        san.AddDnsName("localhost");
        san.AddIpAddress(IPAddress.Loopback);
        req.CertificateExtensions.Add(san.Build());
        using var fresh = req.CreateSelfSigned(DateTimeOffset.UtcNow.AddDays(-1),
            DateTimeOffset.UtcNow.AddYears(5));
        // Reimport as persisted, not ephemeral, before adding to the Windows store.
        var password = Convert.ToHexString(RandomNumberGenerator.GetBytes(24));
        var pfx = fresh.Export(X509ContentType.Pfx, password);
#pragma warning disable SYSLIB0057
        using var persist = new X509Certificate2(pfx, password,
            X509KeyStorageFlags.UserKeySet | X509KeyStorageFlags.PersistKeySet);
#pragma warning restore SYSLIB0057
        store.Add(persist);
        var reopened = store.Certificates.Find(X509FindType.FindByThumbprint,
            persist.Thumbprint, validOnly: false);
        Certificate = reopened.Cast<X509Certificate2>().FirstOrDefault(x => x.HasPrivateKey)
            ?? throw new InvalidOperationException("La clé privée TLS n'a pas été enregistrée dans Windows.");
        settings.CertificateThumbprint = Certificate.Thumbprint;
        AgentLog.Write("Nouvelle identité TLS générée. Le téléphone devra être associé une fois.");
    }

    public void Dispose() => Certificate.Dispose();
}
