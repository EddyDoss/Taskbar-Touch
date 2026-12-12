using System.Net;
using System.Text.Json;
using Microsoft.AspNetCore.Builder;
using Microsoft.AspNetCore.Hosting;
using Microsoft.Extensions.Logging;
using Microsoft.AspNetCore.Server.Kestrel.Https;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Server.Kestrel.Core;
using Microsoft.Extensions.Hosting;
using TaskbarTouch.Agent.Browser;
using TaskbarTouch.Agent.Core;
using TaskbarTouch.Agent.Windows;

namespace TaskbarTouch.Agent.Network;

internal sealed partial class ApiServer : IAsyncDisposable
{
    private readonly AgentSettingsStore _settings;
    private readonly CertificateIdentity _identity;
    private readonly PairingAuthority _pair;
    private readonly WindowManager _windows;
    private readonly BrowserBridgeHub _browser;
    private readonly UiDispatcher _ui;
    private WebApplication? _web;

    public ApiServer(AgentSettingsStore settings, CertificateIdentity identity,
        PairingAuthority pair, WindowManager windows, BrowserBridgeHub browser, UiDispatcher ui)
    {
        _settings = settings; _identity = identity; _pair = pair;
        _windows = windows; _browser = browser; _ui = ui;
    }

    private static async Task<JsonElement?> ReadJson(HttpContext ctx)
    {
        if (ctx.Request.ContentLength is < 2 or > 65_536) return null;
        try
        {
            using var memory = new MemoryStream();
            var buffer = new byte[4096];
            while (true)
            {
                int read = await ctx.Request.Body.ReadAsync(buffer.AsMemory(), ctx.RequestAborted);
                if (read == 0) break;
                if (memory.Length + read > 65_536) return null;
                memory.Write(buffer, 0, read);
            }
            using var doc = JsonDocument.Parse(memory.ToArray(), new JsonDocumentOptions { MaxDepth = 32 });
            return doc.RootElement.ValueKind == JsonValueKind.Object ? doc.RootElement.Clone() : null;
        }
        catch (JsonException) { return null; }
    }

    private static IResult Result(bool success, string message) =>
        success ? Results.Json(new { success, message }) : Results.Json(new { success, message }, statusCode: 409);
    private static IResult Result(BrowserBridgeHub.BridgeResponse r) =>
        Results.Json(new {r.success,r.message,r.code},statusCode:r.success?200:409);
    private static IResult Result(WindowResult r) => r.success
        ? Results.Json(new { r.success, r.message, r.moved, r.focused })
        : Results.Json(new { r.success, r.message, r.moved, r.focused }, statusCode: 409);
    private static string Value(JsonElement? o, string k) => o.HasValue ? BrowserBridgeHub.GetString(o.Value, k) : "";
    private static bool Bool(JsonElement? o, string k) => o.HasValue && BrowserBridgeHub.GetBool(o.Value, k);

    public async Task StartAsync(CancellationToken ct)
    {
        var builder = WebApplication.CreateBuilder(new WebApplicationOptions
        {
            Args = [], ContentRootPath = AgentPaths.Root, EnvironmentName = Environments.Production
        });
        builder.Logging.ClearProviders(); // logging to %LOCALAPPDATA%/TaskbarTouch/agent.log
        builder.WebHost.ConfigureKestrel(k =>
        {
            k.Limits.MaxRequestBodySize = 26 * 1024 * 1024;
            k.Listen(IPAddress.Any, 18766, l => l.UseHttps(_identity.Certificate));
        });
        var web = builder.Build();
        web.Use(async (c, next) =>
        {
            // No website, no CORS: only local-device clients that passed the TLS pin + token.
            c.Response.Headers["Cache-Control"] = "no-store";
            if (c.Request.Method == "OPTIONS") { c.Response.StatusCode = 405; return; }
            if (c.Request.Path.StartsWithSegments("/api/v1") &&
                c.Request.Path != "/api/v1/info" && c.Request.Path != "/api/v1/pair" &&
                !_settings.Authorized(c.Request.Headers["X-Device-Id"].ToString(),
                    c.Request.Headers["X-Device-Token"].ToString()))
            {
                c.Response.StatusCode = 401;
                await c.Response.WriteAsJsonAsync(new { success = false, message = "Appareil non associé" });
                return;
            }
            await next(c);
        });
        MapR10(web);
        web.MapGet("/api/v1/info", () => Results.Json(new
        {
            protocol = 1, name = Environment.MachineName,
            fingerprint = _identity.Fingerprint,
            product = "Taskbar Touch", port = 18766
        }));
        web.MapPost("/api/v1/pair", async (HttpContext c) =>
        {
            var o = await ReadJson(c);
            if (o is null) return Results.BadRequest(new { success = false, message = "JSON invalide" });
            var remote = c.Connection.RemoteIpAddress?.ToString() ?? "unknown";
            var token = _pair.Pair(remote, Value(o,"deviceId"), Value(o,"deviceName"), Value(o,"pin"));
            return token is null
                ? Results.Json(new { success = false, message = "Code faux, expiré ou limite de tentatives" }, statusCode: 403)
                : Results.Json(new { token });
        });
        web.MapGet("/api/v1/status", () => Results.Json(new
        {
            online = true, pc = Environment.MachineName, protocol = 1,
            browserConnected = _browser.HasConnectedExtensions, tabs = _browser.TabCount
        }));
        web.MapGet("/api/v1/displays", () => Results.Json(DisplayManager.GetDisplays()));
        web.MapGet("/api/v1/windows", () => Results.Json(_windows.ReadWindows()));
        web.MapPost("/api/v1/windows/activate", async (HttpContext c) =>
        {
            var o = await ReadJson(c);
            var r = await _ui.RunAsync(() => _windows.Activate(Value(o,"windowId")));
            return Result(r);
        });
        web.MapPost("/api/v1/windows/move", async (HttpContext c) =>
        {
            var o = await ReadJson(c);
            if (o is null) return Results.BadRequest(new { success = false, message = "JSON invalide" });
            var r = await _ui.RunAsync(() => _windows.Move(Value(o,"windowId"), Value(o,"monitorId"), Bool(o,"maximize")));
            return Result(r);
        });
        web.MapPost("/api/v1/windows/minimize", async (HttpContext c) =>
        {
            var o = await ReadJson(c); var id = Value(o,"windowId");
            if (id.StartsWith("bw_", StringComparison.Ordinal))
            {
                var answer = await _browser.MinimizeBrowserWindowAsync(id, c.RequestAborted);
                return Result(answer);
            }
            var r = await _ui.RunAsync(() => _windows.Minimize(id));
            return Result(r.success, r.message);
        });
        // Fermeture normale. Une fenêtre Chromium enfant est fermée par son tabId,
        // et non par WM_CLOSE sur tout le navigateur.
        web.MapPost("/api/v1/windows/toggle-maximize", async (HttpContext c) =>
        {
            var o = await ReadJson(c);
            if (o is null) return Results.BadRequest(new { success = false, message = "JSON invalide" });
            var r = await _ui.RunAsync(() => _windows.ToggleMaximize(Value(o, "windowId")));
            return Result(r.success, r.message);
        });
        web.MapPost("/api/v1/tabs/toggle-maximize", async (HttpContext c) =>
        {
            var o = await ReadJson(c);
            if (o is null) return Results.BadRequest(new { success = false, message = "JSON invalide" });
            var r = await _browser.ToggleMaximizeTabAsync(Value(o, "tabId"), c.RequestAborted);
            return Result(r);
        });
        web.MapPost("/api/v1/windows/close", async (HttpContext c) =>
        {
            var o = await ReadJson(c);
            if (o is null) return Results.BadRequest(new { success = false, message = "JSON invalide" });
            var r = await _ui.RunAsync(() => _windows.Close(Value(o, "windowId")));
            return Result(r.success, r.message);
        });
        web.MapPost("/api/v1/tabs/close", async (HttpContext c) =>
        {
            var o = await ReadJson(c);
            if (o is null) return Results.BadRequest(new { success = false, message = "JSON invalide" });
            var r = await _browser.CloseTabAsync(Value(o, "tabId"), c.RequestAborted);
            return Result(r);
        });
        // Compatibility only; favorites of this prototype are ephemeral and held by Android.
        web.MapGet("/api/v1/windows/favorites", () => Results.Json(Array.Empty<object>()));
        web.MapPost("/api/v1/windows/favorites", () => Results.Json(new { success = false, message = "Favoris de session gérés sur Android" }));
        web.MapDelete("/api/v1/windows/favorites/{id}", (string id) => Results.NoContent());
        web.MapGet("/api/v1/state", () =>
        {
            var displays = DisplayManager.GetDisplays();
            var windows = _windows.ReadWindows();
            var tabs = _browser.GetTabs(windows);
            return Results.Json(new { protocol = 1, agentVersion = "0.4.2.1", release = "R10.2-HF1",
                displays, windows, tabs, browserConnected = _browser.HasConnectedExtensions });
        });
        web.MapPost("/api/v1/windows/touch", async (HttpContext c) =>
        {
            var o = await ReadJson(c);
            if (o is null) return Results.BadRequest(new { success = false, message = "JSON invalide" });
            return Result(await _ui.RunAsync(() => _windows.Touch(Value(o, "windowId"), Value(o, "monitorId"),
                Bool(o, "maximize"), Bool(o, "allowMinimize"), Bool(o, "directMaximize"), Bool(o, "toggleMaximize"))));
        });
        web.MapPost("/api/v1/tabs/touch", async (HttpContext c) =>
        {
            var o = await ReadJson(c);
            if (o is null) return Results.BadRequest(new { success = false, message = "JSON invalide" });
            var result = await _browser.TouchTabAsync(Value(o, "tabId"), Value(o, "monitorId"),
                Bool(o, "maximize"), Bool(o, "allowMinimize"), c.RequestAborted,
                Bool(o, "directMaximize"), Bool(o, "toggleMaximize"));
            return Result(result);
        });
        web.MapGet("/api/v1/tabs", () => Results.Json(_browser.GetTabs(_windows.ReadWindows())));
        web.MapPost("/api/v1/tabs/activate", async (HttpContext c) =>
        {
            var o = await ReadJson(c);
            var r = await _browser.ActivateTabAsync(Value(o,"tabId"), c.RequestAborted);
            return Result(r);
        });
        web.MapPost("/api/v1/tabs/move", async (HttpContext c) =>
        {
            var o = await ReadJson(c);
            var r = await _browser.MoveTabAsync(Value(o,"tabId"), Value(o,"monitorId"), Bool(o,"maximize"), c.RequestAborted);
            return Result(r);
        });
        web.MapGet("/api/v1/browser/status", () => Results.Json(new
        { connected = _browser.HasConnectedExtensions, tabs = _browser.TabCount, peers = _browser.Diagnostics() }));
        web.MapGet("/api/v1/tiles", () => Results.Json(Array.Empty<object>()));
        web.MapPost("/api/v1/action", () => Results.Json(new { success = false, message = "Aucune macro configurée dans ce prototype" }, statusCode: 409));
        web.MapGet("/api/v1/clipboard", async () => Results.Json(new { text = await _ui.RunAsync(() => System.Windows.Forms.Clipboard.ContainsText() ? System.Windows.Forms.Clipboard.GetText() : "") }));
        web.MapPost("/api/v1/clipboard", async (HttpContext c) =>
        {
            var o = await ReadJson(c); var text = Value(o, "text");
            if (text.Length > 20_000) return Results.BadRequest(new { success = false, message = "Texte trop long" });
            await _ui.RunAsync(() => { System.Windows.Forms.Clipboard.SetText(text.Length > 0 ? text : " "); return true; });
            return Results.Json(new { success = true, message = "Presse-papiers mis à jour" });
        });
        web.MapPost("/api/v1/text", async (HttpContext c) =>
        {
            var o = await ReadJson(c); var text = Value(o, "text");
            if (text.Length > 20_000) return Results.BadRequest(new { success = false, message = "Texte trop long" });
            await _ui.RunAsync(() => { System.Windows.Forms.Clipboard.SetText(text.Length > 0 ? text : " "); return true; });
            return Results.Json(new { success = true, message = "Texte copié. Coller dans la fenêtre souhaitée." });
        });
        web.MapPost("/api/v1/mouse", async (HttpContext c) =>
        {
            var o = await ReadJson(c);
            if (o is null) return Results.BadRequest(new { success = false, message = "JSON invalide" });
            int dx = Math.Clamp(BrowserBridgeHub.GetInt(o.Value,"dx"), -500, 500);
            int dy = Math.Clamp(BrowserBridgeHub.GetInt(o.Value,"dy"), -500, 500);
            await _ui.RunAsync(() =>
            {
                var old = System.Windows.Forms.Cursor.Position;
                System.Windows.Forms.Cursor.Position = new System.Drawing.Point(old.X + dx, old.Y + dy);
                if (Bool(o,"click"))
                {
                    NativeWindows.mouse_event(NativeWindows.MOUSEEVENTF_LEFTDOWN, 0, 0, 0, UIntPtr.Zero);
                    NativeWindows.mouse_event(NativeWindows.MOUSEEVENTF_LEFTUP, 0, 0, 0, UIntPtr.Zero);
                }
                return true;
            });
            return Results.Json(new { success = true });
        });
        web.MapPost("/api/v1/files/upload", async (HttpContext c) =>
        {
            const long limit = 25L * 1024 * 1024;
            if (c.Request.ContentLength is null or < 1 or > limit) return Results.StatusCode(413);
            string decoded;
            try { decoded = Uri.UnescapeDataString(c.Request.Headers["X-Filename"].ToString()); }
            catch { return Results.BadRequest(new { message = "Nom invalide" }); }
            var name = Path.GetFileName(decoded);
            if (string.IsNullOrWhiteSpace(name) || name.Length > 150 || name.Contains(':') || name.Contains('\\'))
                return Results.BadRequest(new { message = "Nom de fichier invalide" });
            var inbox = Path.Combine(AgentPaths.Root, "Inbox"); Directory.CreateDirectory(inbox);
            var safe = $"{DateTime.UtcNow:yyyyMMddHHmmss}_{Guid.NewGuid():N}_{name}";
            var path = Path.Combine(inbox, safe);
            await using (var output = new FileStream(path, FileMode.CreateNew, FileAccess.Write))
                await c.Request.Body.CopyToAsync(output, c.RequestAborted);
            return Results.Json(new { fileName = safe });
        });
        web.MapGet("/api/v1/files/outbox", () =>
        {
            var dir = Path.Combine(AgentPaths.Root, "Outbox"); Directory.CreateDirectory(dir);
            return Results.Json(Directory.EnumerateFiles(dir).Take(100).Select(p => new { fileName = Path.GetFileName(p), size = new FileInfo(p).Length }));
        });
        web.MapGet("/api/v1/files/outbox/{filename}", (string filename) =>
        {
            var name = Path.GetFileName(filename);
            if (name != filename) return Results.BadRequest();
            var p = Path.Combine(AgentPaths.Root, "Outbox", name);
            return File.Exists(p) ? Results.File(p, "application/octet-stream", name) : Results.NotFound();
        });
        _web = web;
        await web.StartAsync(ct);
        AgentLog.Write("API HTTPS active, port 18766");
    }

    public async ValueTask DisposeAsync()
    {
        if (_web is not null)
        {
            try { using var timeout = new CancellationTokenSource(TimeSpan.FromSeconds(2)); await _web.StopAsync(timeout.Token).ConfigureAwait(false); } catch { }
            await _web.DisposeAsync().ConfigureAwait(false);
        }
    }
}
