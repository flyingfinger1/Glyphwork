package de.flyingfinger.glyphwork.menu;

import de.flyingfinger.glyphwork.api.View;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/** What the API offers of the YAML menus' machinery: cooldowns, feeds and web sources (since 1.6). */
public final class MenuApi {

    private MenuApi() {
    }

    /** Time left of a cooldown under {@code key} (same player data as YAML "cooldown-key"). */
    public static Duration cooldownLeft(@Nullable Player p, String key, Duration length) {
        long used = PlayerData.getLong(p, dataKey(key));
        long left = used <= 0 ? 0 : used + length.toMillis() - System.currentTimeMillis();
        return Duration.ofMillis(Math.max(0, left));
    }

    /** Marks the cooldown under {@code key} as used now. */
    public static void startCooldown(@Nullable Player p, String key) {
        PlayerData.setLong(p, dataKey(key), System.currentTimeMillis());
    }

    private static String dataKey(String key) {
        return "used/" + key.trim().toLowerCase();
    }

    /**
     * Entries of a feed, from the cache (loaded in the background like {@code items-from: "rss:..."}).
     * While the first load runs the list is empty and the view is drawn again shortly after.
     */
    public static List<Map<String, String>> feed(@Nullable View v, String url) {
        if (Feeds.problem(url) != null) {
            return List.of();
        }
        Feeds.Result r = Feeds.get(url);
        if (r.loading() && v != null) {
            v.redrawAfter(Duration.ofMillis(500));
        }
        return r.items();
    }

    /** Entries of a web source of config.yml ({@code "name.path.to.list"}), like {@code items-from: "web:..."}. */
    public static List<Map<String, String>> web(@Nullable View v, String spec) {
        String s = spec.trim();
        String name = s.contains(".") ? s.substring(0, s.indexOf('.')) : s;
        return WebSources.known(name) ? WebSources.items(v, s) : List.of();
    }
}
