using Microsoft.AspNetCore.Builder;
using Microsoft.AspNetCore.Http;
using TaskbarTouch.Agent.Remote;
using System.Text.Json;
namespace TaskbarTouch.Agent.Network;

internal sealed partial class ApiServer
{
    private readonly PinnedApps _pins = new();
    private readonly PowerConfirmationStore _powerConfirmations = new();
    private void MapR10(WebApplication web)
    {
        web.MapGet("/api/v1/capabilities", () => Results.Json(new {
            release = "R10.2-HF1", version = "0.4.2.1", maxMonitors = 5,
            optionalFavorite = true, directMaximize = true, layout = true, remote = true, audio = true,
            pins = true, pinsPartial = true, tray = false, trayExperimental = false, power = true,
            taskbar = true, languages = new[] { "fr", "en" }, billing = false
        }));
        web.MapGet("/api/v1/remote/state", async () => Results.Json(await _ui.RunAsync(() => new {
            audio = CoreAudio.Read(), taskbar = TaskbarState.Read(), language = LocalPreferences.Language
        })));
        web.MapPost("/api/v1/remote/action", async (HttpContext c) => {
            var o = await ReadJson(c);
            if (o is null) return Results.BadRequest();
            var command = Value(o, "command");
            return Result(await _ui.RunAsync(() => DesktopCommands.Run(command, _windows)));
        });
        // The normal device authentication middleware also protects these two routes.
        // A prepare request has no side effects. Confirm consumes a nonce once, no auto-retry.
        web.MapPost("/api/v1/remote/power/prepare", async (HttpContext c) => {
            var o = await ReadJson(c);
            if (o is null || !PowerConfirmationStore.IsAction(Value(o,"command")))
                return Results.BadRequest(new { success=false, code="POWER_UNSUPPORTED" });
            var nonce = _powerConfirmations.Issue(c.Request.Headers["X-Device-Id"].ToString(), Value(o,"command"));
            return nonce is null
                ? Results.Json(new { success=false, code="POWER_BUSY" }, statusCode:409)
                : Results.Json(new { success=true, nonce, expiresInSeconds=30, pc=Environment.MachineName });
        });
        web.MapPost("/api/v1/remote/power/confirm", async (HttpContext c) => {
            var o = await ReadJson(c);
            if (o is null || !_powerConfirmations.Consume(c.Request.Headers["X-Device-Id"].ToString(), Value(o,"command"), Value(o,"nonce")))
                return Results.Json(new { success=false, code="POWER_CONFIRMATION_EXPIRED" }, statusCode:409);
            var command = Value(o,"command");
            TaskbarTouch.Agent.Core.AgentLog.Write("Commande Windows confirmée par téléphone associé : " + command);
            var result = await _ui.RunAsync(() => PowerCommands.Run(command));
            return Results.Json(result, statusCode:result.success ? 200 : 409);
        });
        web.MapPost("/api/v1/remote/audio", async (HttpContext c) => {
            var o = await ReadJson(c);
            if (o is null) return Results.BadRequest();
            int? volume = null; bool? muted = null;
            if (o.Value.TryGetProperty("volume", out var level)) {
                if (level.ValueKind != JsonValueKind.Number || !level.TryGetInt32(out var n) || n < 0 || n > 100) return Results.BadRequest();
                volume = n;
            }
            if (o.Value.TryGetProperty("muted", out var m)) {
                if (m.ValueKind is not (JsonValueKind.True or JsonValueKind.False)) return Results.BadRequest();
                muted = m.GetBoolean();
            }
            var state = await _ui.RunAsync(() => CoreAudio.Set(volume, muted));
            return Results.Json(new { success = state.available, state, message = state.message });
        });
        web.MapPost("/api/v1/preferences", async (HttpContext c) => {
            var o = await ReadJson(c); if (o is null) return Results.BadRequest();
            var language = Value(o, "language");
            if (language.Length > 0 && language is not ("fr" or "en")) return Results.BadRequest();
            bool? hide = null;
            if (o.Value.TryGetProperty("autoHide", out var v)) {
                if (v.ValueKind is not (JsonValueKind.True or JsonValueKind.False)) return Results.BadRequest();
                hide = v.GetBoolean();
            }
            var state = await _ui.RunAsync(() => {
                LocalPreferences.Update(language, hide, true);
                return hide.HasValue ? TaskbarState.Set(hide.Value) : TaskbarState.Read();
            });
            await _browser.BroadcastLanguageAsync(LocalPreferences.Language, c.RequestAborted);
            return Results.Json(new { success = !hide.HasValue || (state.available && state.autoHide == hide.Value),
                taskbar = state, language = LocalPreferences.Language, message = state.message });
        });
        web.MapPost("/api/v1/windows/layout", async (HttpContext c) => {
            var o = await ReadJson(c); if (o is null) return Results.BadRequest();
            return Result(await _ui.RunAsync(() => _windows.Layout(Value(o,"windowId"),Value(o,"monitorId"),Value(o,"layout"))));
        });
        web.MapPost("/api/v1/tabs/layout", async (HttpContext c) => {
            var o = await ReadJson(c); if (o is null) return Results.BadRequest();
            var result = await _browser.LayoutTabAsync(Value(o,"tabId"),Value(o,"monitorId"),Value(o,"layout"),c.RequestAborted);
            return Result(result);
        });
        web.MapGet("/api/v1/pins", async () => Results.Json(await Task.Run(() => _pins.Read(_windows.CachedWindows))));
        web.MapPost("/api/v1/pins/launch", async (HttpContext c) => {
            var o = await ReadJson(c); if (o is null) return Results.BadRequest();
            return Result(await _ui.RunAsync(() => _pins.Launch(Value(o,"id"), _windows)));
        });

    }
}
