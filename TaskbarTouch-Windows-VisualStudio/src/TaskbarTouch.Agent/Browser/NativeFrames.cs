using System.Buffers.Binary;
using System.Text;

namespace TaskbarTouch.Agent.Browser;

/// <summary>Length-prefixed UTF-8 framing shared by Chromium Native Messaging and the user-local pipe.</summary>
internal static class NativeFrames
{
    private static readonly Encoding StrictUtf8 = new UTF8Encoding(false, true);
    private const int MaxBytes = 1_000_000;

    public static async Task<string?> ReadAsync(Stream source, CancellationToken ct)
    {
        var header = new byte[4];
        if (!await ReadExactlyOrEofAsync(source, header, ct)) return null;
        var size = BinaryPrimitives.ReadUInt32LittleEndian(header);
        if (size == 0 || size > MaxBytes) throw new InvalidDataException("Native Messaging: taille invalide.");
        var buffer = new byte[(int)size];
        if (!await ReadExactlyOrEofAsync(source, buffer, ct)) throw new EndOfStreamException("Message incomplet");
        return StrictUtf8.GetString(buffer);
    }

    public static async Task WriteAsync(Stream target, string json, SemaphoreSlim guard, CancellationToken ct)
    {
        var bytes = StrictUtf8.GetBytes(json);
        if (bytes.Length is < 2 or > MaxBytes) throw new InvalidDataException("Message trop volumineux.");
        var header = new byte[4];
        BinaryPrimitives.WriteUInt32LittleEndian(header, (uint)bytes.Length);
        await guard.WaitAsync(ct);
        try
        {
            await target.WriteAsync(header, ct);
            await target.WriteAsync(bytes, ct);
            await target.FlushAsync(ct);
        }
        finally { guard.Release(); }
    }

    private static async Task<bool> ReadExactlyOrEofAsync(Stream s, byte[] buffer, CancellationToken ct)
    {
        var total = 0;
        while (total < buffer.Length)
        {
            var n = await s.ReadAsync(buffer.AsMemory(total, buffer.Length - total), ct);
            if (n == 0)
            {
                if (total == 0) return false;
                throw new EndOfStreamException("Trame Native Messaging interrompue");
            }
            total += n;
        }
        return true;
    }
}
