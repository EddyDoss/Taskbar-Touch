using System.Drawing;
using TaskbarTouch.Agent.Windows;

namespace TaskbarTouch.Agent.Browser;

/// <summary>
/// Ne déduire JAMAIS une PWA du titre seul, ni du type popup seul.
/// Une entrée Chromium n'est masquée que si elle possède une correspondance
/// unique avec une véritable fenêtre native dont l'AUMID est déjà vérifié.
/// Les coordonnées servent ici uniquement à identifier le doublon, pas à
/// prouver le caractère PWA (seul Windows fournit cette preuve).
/// </summary>
internal static class PwaWindowMatcher
{
    internal sealed record ChromiumWindow(string ParentId, string Browser,
        Rectangle Bounds, string Kind, int TabCount, string TabTitle);

    internal static HashSet<string> ConfirmedParents(
        IReadOnlyList<WindowDto> windows,
        IReadOnlyList<ChromiumWindow> chromiumWindows)
    {
        var native = windows.Where(w => !string.IsNullOrWhiteSpace(w.pwaId) &&
            (w.pwaBrowser == "chrome" || w.pwaBrowser == "edge") &&
            !w.minimized && w.width > 0 && w.height > 0).ToList();
        // On ne supprime jamais la seule référence à une PWA native.
        if (native.Count == 0 || chromiumWindows.Count == 0) return new();

        var candidates = new List<(string NativeId, string ParentId)>();
        foreach (var w in native)
        {
            foreach (var cw in chromiumWindows)
            {
                if (cw.TabCount != 1 || cw.Kind != "popup" || !SameBrowser(w.pwaBrowser!, cw.Browser)) continue;
                // Une fenêtre navigateur ordinaire peut avoir le même titre et la même
                // taille qu'une PWA. Elle invalide alors la déduplication, même si elle
                // ne possède pas de pwaId. En cas de doute, conserver les deux entrées.
                if (windows.Any(other => other.id != w.id && !other.minimized &&
                    SameBrowser(w.pwaBrowser!, other.application) &&
                    SameGeometry(new Rectangle(other.x, other.y, other.width, other.height), cw.Bounds) &&
                    SameTitle(other.title, cw.TabTitle))) continue;
                var bounds = new Rectangle(w.x, w.y, w.width, w.height);
                if (!SameGeometry(bounds, cw.Bounds)) continue;
                // La forme 'popup' seule ne prouve rien : une correspondance
                // exige aussi un titre ou un nom d'app cohérent, en plus du HWND
                // PWA reconnu par Windows, de la géométrie et du navigateur.
                if (!SameTitle(w.title, cw.TabTitle) &&
                    !SameTitle(w.pwaName ?? "", cw.TabTitle)) continue;
                candidates.Add((w.id, cw.ParentId));
            }
        }
        var countByNative = candidates.GroupBy(c => c.NativeId)
            .ToDictionary(g => g.Key, g => g.Count());
        var countByParent = candidates.GroupBy(c => c.ParentId)
            .ToDictionary(g => g.Key, g => g.Count());
        return candidates.Where(c => countByNative[c.NativeId] == 1 &&
            countByParent[c.ParentId] == 1).Select(c => c.ParentId).ToHashSet();
    }

    private static bool SameBrowser(string native, string chromium) =>
        (native.Equals("edge", StringComparison.OrdinalIgnoreCase) &&
         (chromium.Equals("msedge", StringComparison.OrdinalIgnoreCase) ||
          chromium.Equals("edge", StringComparison.OrdinalIgnoreCase))) ||
        (native.Equals("chrome", StringComparison.OrdinalIgnoreCase) &&
         chromium.Equals("chrome", StringComparison.OrdinalIgnoreCase));

    private static bool SameGeometry(Rectangle native, Rectangle chromium) =>
        Math.Abs((long)native.Left - chromium.Left) <= 24 &&
        Math.Abs((long)native.Top - chromium.Top) <= 24 &&
        Math.Abs((long)native.Width - chromium.Width) <= 56 &&
        Math.Abs((long)native.Height - chromium.Height) <= 56;

    private static bool SameTitle(string native, string tabTitle)
    {
        static string Normalize(string title) => title.Trim()
            .Replace(" - Google Chrome", "", StringComparison.OrdinalIgnoreCase)
            .Replace(" - Microsoft Edge", "", StringComparison.OrdinalIgnoreCase)
            .Replace(" — Google Chrome", "", StringComparison.OrdinalIgnoreCase)
            .Replace(" — Microsoft Edge", "", StringComparison.OrdinalIgnoreCase)
            .Trim();
        return !string.IsNullOrWhiteSpace(native) && !string.IsNullOrWhiteSpace(tabTitle) &&
            Normalize(native).Equals(Normalize(tabTitle), StringComparison.OrdinalIgnoreCase);
    }
}
