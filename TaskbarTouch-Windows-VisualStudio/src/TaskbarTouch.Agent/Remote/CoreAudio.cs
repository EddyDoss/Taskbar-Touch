using System.Runtime.InteropServices;
namespace TaskbarTouch.Agent.Remote;

internal sealed record AudioSnapshot(bool available, int? volume, bool? muted, string? message = null);
/// <summary>Re-resolve the default multimedia endpoint on each request; unplugging a headset does not leave stale COM state.</summary>
internal static class CoreAudio
{
    public static AudioSnapshot Read() => Access(null, null);
    public static AudioSnapshot Set(int? volume, bool? muted) => Access(volume, muted);
    private static AudioSnapshot Access(int? requestedVolume, bool? requestedMute)
    {
        IMMDeviceEnumerator? enumerator = null; IMMDevice? device = null; IAudioEndpointVolume? endpoint = null;
        try
        {
            enumerator = (IMMDeviceEnumerator)new MMDeviceEnumerator();
            Marshal.ThrowExceptionForHR(enumerator.GetDefaultAudioEndpoint(0, 1, out device));
            var iid = typeof(IAudioEndpointVolume).GUID;
            Marshal.ThrowExceptionForHR(device.Activate(ref iid, 23, 0, out var raw));
            endpoint = (IAudioEndpointVolume)raw;
            var context = Guid.Empty;
            if (requestedVolume.HasValue)
                Marshal.ThrowExceptionForHR(endpoint.SetMasterVolumeLevelScalar(Math.Clamp(requestedVolume.Value, 0, 100) / 100f, ref context));
            if (requestedMute.HasValue)
                Marshal.ThrowExceptionForHR(endpoint.SetMute(requestedMute.Value, ref context));
            Marshal.ThrowExceptionForHR(endpoint.GetMasterVolumeLevelScalar(out var level));
            Marshal.ThrowExceptionForHR(endpoint.GetMute(out var mute));
            return new(true, (int)Math.Round(level * 100), mute);
        }
        catch (Exception ex) when (ex is COMException or InvalidCastException)
        { return new(false, null, null, "Aucune sortie audio accessible"); }
        finally
        {
            if (endpoint != null) Marshal.ReleaseComObject(endpoint);
            if (device != null) Marshal.ReleaseComObject(device);
            if (enumerator != null) Marshal.ReleaseComObject(enumerator);
        }
    }
    [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")] private class MMDeviceEnumerator { }
    [ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IMMDeviceEnumerator
    {
        [PreserveSig] int EnumAudioEndpoints(int flow, uint mask, out nint devices);
        [PreserveSig] int GetDefaultAudioEndpoint(int flow, int role, out IMMDevice device);
    }
    [ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IMMDevice
    {
        [PreserveSig] int Activate(ref Guid iid, uint context, nint args, [MarshalAs(UnmanagedType.IUnknown)] out object instance);
    }
    // Ordering matches endpointvolume.h. Even unused methods before a called method must occupy their vtable slots.
    [ComImport, Guid("5CDF2C82-841E-4546-9722-0CF74078229A"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IAudioEndpointVolume
    {
        [PreserveSig] int RegisterControlChangeNotify(nint callback);
        [PreserveSig] int UnregisterControlChangeNotify(nint callback);
        [PreserveSig] int GetChannelCount(out uint count);
        [PreserveSig] int SetMasterVolumeLevel(float level, ref Guid context);
        [PreserveSig] int SetMasterVolumeLevelScalar(float level, ref Guid context);
        [PreserveSig] int GetMasterVolumeLevel(out float level);
        [PreserveSig] int GetMasterVolumeLevelScalar(out float level);
        [PreserveSig] int SetChannelVolumeLevel(uint channel, float level, ref Guid context);
        [PreserveSig] int SetChannelVolumeLevelScalar(uint channel, float level, ref Guid context);
        [PreserveSig] int GetChannelVolumeLevel(uint channel, out float level);
        [PreserveSig] int GetChannelVolumeLevelScalar(uint channel, out float level);
        [PreserveSig] int SetMute([MarshalAs(UnmanagedType.Bool)] bool mute, ref Guid context);
        [PreserveSig] int GetMute([MarshalAs(UnmanagedType.Bool)] out bool mute);
    }
}
