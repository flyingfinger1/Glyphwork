package de.flyingfinger.glyphwork.render;

import de.flyingfinger.glyphwork.api.Badge;
import de.flyingfinger.glyphwork.api.Bar;
import de.flyingfinger.glyphwork.api.Chart;
import de.flyingfinger.glyphwork.api.Section;
import de.flyingfinger.glyphwork.api.Segments;
import de.flyingfinger.glyphwork.api.Stepper;
import de.flyingfinger.glyphwork.api.Table;
import de.flyingfinger.glyphwork.api.Button;
import de.flyingfinger.glyphwork.api.Checkbox;
import de.flyingfinger.glyphwork.api.Choice;
import de.flyingfinger.glyphwork.api.Slider;
import de.flyingfinger.glyphwork.api.Tabs;
import de.flyingfinger.glyphwork.api.Scroll;
import de.flyingfinger.glyphwork.api.Click;
import de.flyingfinger.glyphwork.api.Element;
import de.flyingfinger.glyphwork.api.Grid;
import de.flyingfinger.glyphwork.api.Head;
import de.flyingfinger.glyphwork.api.Hitbox;
import de.flyingfinger.glyphwork.api.Icon;
import de.flyingfinger.glyphwork.api.Image;
import de.flyingfinger.glyphwork.api.Label;
import de.flyingfinger.glyphwork.api.ListView;
import de.flyingfinger.glyphwork.api.Panel;
import de.flyingfinger.glyphwork.api.Scene;
import de.flyingfinger.glyphwork.api.View;
import de.flyingfinger.glyphwork.font.FillSheets;
import de.flyingfinger.glyphwork.font.Glyph;
import de.flyingfinger.glyphwork.font.IconCatalog;
import de.flyingfinger.glyphwork.font.ShiftFonts;
import de.flyingfinger.glyphwork.font.VanillaText;
import de.flyingfinger.glyphwork.theme.Frame;
import de.flyingfinger.glyphwork.theme.Theme;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.event.HoverEventSource;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Logger;

/** Turns a {@link Scene} into text lines for one viewer. */
public final class SceneRenderer {

    /** Creates the click event for an action (production: a callback; tests: a named command). */
    @FunctionalInterface
    public interface Binder {
        ClickEvent bind(String name, Consumer<Click> action);
    }

    private static final TextColor WHITE = TextColor.color(0xFFFFFF);
    private static final TextColor DISABLED_TEXT = TextColor.color(0xA0A0A0);

    private final VanillaText text;
    private final Theme theme;
    private final Glyph hit;
    private final int maxHeight;
    private final Logger log;
    private final @Nullable IconCatalog icons;
    private final Set<String> warned = ConcurrentHashMap.newKeySet();

    public SceneRenderer(VanillaText text, Theme theme, Glyph hit, int maxHeight, Logger log) {
        this(text, theme, hit, maxHeight, log, null);
    }

    /** @param icons item icons in the pack, or null if disabled */
    public SceneRenderer(VanillaText text, Theme theme, Glyph hit, int maxHeight, Logger log, @Nullable IconCatalog icons) {
        this.icons = icons;
        this.text = text;
        this.theme = theme;
        this.hit = hit;
        this.maxHeight = maxHeight;
        this.log = log;
    }

    /** Strips for pixel-exact bar fills (in the pack); without them bars fill in whole tiles. */
    private @Nullable FillSheets fills;

    /** Own fonts of config.yml by name; without them all text uses the Minecraft font. */
    private java.util.function.Function<String, de.flyingfinger.glyphwork.font.@Nullable TextFont> fonts = id -> null;

    public SceneRenderer fonts(java.util.function.Function<String, de.flyingfinger.glyphwork.font.@Nullable TextFont> fonts) {
        this.fonts = fonts;
        return this;
    }

    /**
     * The font an element's text is drawn in: its own, else the one in use (the scene's font, the
     * font of the tab or scroll pane around it, or the Minecraft font). Unknown names are logged once.
     */
    private de.flyingfinger.glyphwork.font.TextFont fontOf(Element e, de.flyingfinger.glyphwork.font.TextFont current) {
        String id = switch (e) {
            case Label l -> l.font();
            case Button b -> b.font();
            case ListView<?> l -> l.font();
            case Grid<?> g -> g.font();
            case Checkbox cb -> cb.font();
            case Choice ch -> ch.font();
            case Tabs t -> t.font();
            case Bar b -> b.font();
            case Section s -> s.font();
            case Segments s -> s.font();
            case Stepper s -> s.font();
            case Table<?> t -> t.font();
            default -> null;
        };
        return id == null || id.isBlank() ? current : font(id);
    }

    private de.flyingfinger.glyphwork.font.TextFont font(String id) {
        String name = id.trim().toLowerCase(java.util.Locale.ROOT);
        if (name.equals(de.flyingfinger.glyphwork.font.CustomFont.MINECRAFT)) {
            return text;                              // the Minecraft font, also inside a menu or tab with an own font
        }
        de.flyingfinger.glyphwork.font.TextFont f = fonts.apply(name);
        if (f == null) {
            warnOnce("font:" + id, "Font '" + id + "' is not in config.yml (fonts:) or could not be read; using the Minecraft font");
            return text;
        }
        return f;
    }

    public SceneRenderer fills(@Nullable FillSheets fills) {
        this.fills = fills;
        return this;
    }

    /** The server's pictures (images/); without them image elements draw nothing. */
    private de.flyingfinger.glyphwork.font.ImageCatalog images = de.flyingfinger.glyphwork.font.ImageCatalog.empty();

    public SceneRenderer images(de.flyingfinger.glyphwork.font.ImageCatalog images) {
        this.images = images;
        return this;
    }

    /** Squares and skin faces for big heads; without them big heads fall back to the client's 8 x 8 head. */
    private de.flyingfinger.glyphwork.font.@Nullable SquareSheets squares;
    private @Nullable FaceSource faces;
    /** Faces asked for in the current pass that are still loading. */
    private final java.util.Set<String> missingFaces = new java.util.HashSet<>();

    public SceneRenderer bigHeads(de.flyingfinger.glyphwork.font.SquareSheets squares, FaceSource faces) {
        this.squares = squares;
        this.faces = faces;
        return this;
    }

    public @Nullable FaceSource faces() {
        return faces;
    }

    /** Faces the last render could not draw yet (still loading); empties the set. */
    public java.util.Set<String> takeMissingFaces() {
        java.util.Set<String> s = java.util.Set.copyOf(missingFaces);
        missingFaces.clear();
        return s;
    }

    /**
     * A face of {@code size} px (8..32) with its top-left at (x, y), painted from the skin. While
     * the skin loads (or without skins), the client's 8 x 8 head stands in, centered.
     */
    private void bigHead(LineBuilder line, String who, int x, int y, int size) {
        int px = Math.max(1, Math.min(4, size / 8));
        int[] face = squares == null || faces == null ? null : faces.face(who);
        if (face == null) {
            if (faces != null) {
                missingFaces.add(who);
            }
            Component small = headOf("head:" + who);
            if (small != null) {
                line.head(small, x + (size - LineBuilder.HEAD) / 2, y + (size - LineBuilder.HEAD) / 2);
            }
            return;
        }
        Glyph g = squares.square(px);
        for (int i = 0; i < 64; i++) {
            line.glyph(g, x + (i % 8) * px, y + (i / 8) * px, TextColor.color(face[i] & 0xFFFFFF), null, null);
        }
    }

    /** "head:Name" -> "Name", otherwise null. */
    private static @Nullable String headName(@Nullable String item) {
        return isHead(item) ? item.substring(5).trim() : null;
    }

    public LineBuilder render(Scene scene, View view, Binder binder) {
        return render(scene, view, binder, true, true);
    }

    public LineBuilder render(Scene scene, View view, Binder binder, boolean showIcons) {
        return render(scene, view, binder, showIcons, true);
    }

    /** Whether the viewer has the server's pack, so icons of its own textures can be drawn. */
    private boolean packIconsThisPass = true;

    /** Whether icons are drawn in the current pass (renders run on the main thread, one at a time). */
    private boolean iconsThisPass = true;

/**
     * @param showIcons     false: no item icons; grid cells without a label show a short item name
     * @param packTextures  false: the viewer lacks the server's pack, so icons that need its
     *                      textures are left out (the client would draw boxes for them)
     */
    public LineBuilder render(Scene scene, View view, Binder binder, boolean showIcons, boolean packTextures) {
        missingFaces.clear();
        iconsThisPass = showIcons;
        packIconsThisPass = packTextures;
        if (scene.height() > maxHeight) {
            warnOnce(scene.id() + ":height", "Scene " + scene.id() + " is " + scene.height()
                + " px high, the pack covers " + maxHeight + " px (raise max-height in config.yml for scenes of plugins)");
        }
        LineBuilder line = new LineBuilder(text, maxHeight);
        if (scene.font() != null && !scene.font().isBlank()) {
            line.font(font(scene.font()));
        }
        elements(line, scene.elements(), view, binder, i -> scene.id() + "#" + i, scene);
        return line;
    }

    /**
     * Elements of one list (the scene, a tab, a scroll pane, a section) in order. Below a closed
     * section (y at or under its bottom edge, and in its column: overlapping it from left to right)
     * everything later in the list moves up by the height of its folded area, so stacked sections
     * close the gap; a column next to it stays where it is.
     */
    private void elements(LineBuilder line, List<Element> list, View view, Binder binder,
                          java.util.function.IntFunction<String> nameOf, Scene scene) {
        List<int[]> folds = new java.util.ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            Element e = list.get(i);
            int dy = 0;
            for (int[] f : folds) {
                if (e.y() >= f[0] && inColumn(e, f[2], f[3])) {
                    dy += f[1];
                }
            }
            line.move(-dy);
            try {
                element(line, e, view, binder, nameOf.apply(i), scene);
            } finally {
                line.move(dy);
            }
            if (e instanceof Section sec && sec.body() > 0 && Boolean.TRUE.equals(sec.visible().test(view)) && !sec.isOpen(view)) {
                folds.add(new int[] {sec.y() + sec.height(), sec.body(), sec.x(), sec.x() + sec.width()});
            }
        }
    }

    /** Whether an element overlaps [left, right) horizontally (elements of unknown width: where they start). */
    static boolean inColumn(Element e, int left, int right) {
        int w = switch (e) {
            case Label l -> Math.max(0, l.width());
            case Button b -> b.width();
            case Panel p -> p.width();
            case Hitbox h -> h.width();
            case Icon i -> IconCatalog.SIZE;
            case ListView<?> l -> l.width();
            case Grid<?> g -> g.cols() * g.cellPitch();
            case Slider s -> s.width();
            case Checkbox c -> Checkbox.SIZE;
            case Choice c -> c.width();
            case Bar b -> b.width();
            case Image i -> Math.max(0, i.width());
            case Head h -> h.size();
            case Tabs t -> t.width();
            case Scroll s -> s.width();
            case Section s -> s.width();
            case Segments s -> s.width();
            case Stepper s -> s.width();
            case Table<?> t -> t.width();
            case Badge b -> Badge.HEIGHT;
            case Chart c -> c.width();
        };
        return e.x() < right && e.x() + Math.max(1, w) > left;
    }

    /** One element; hidden ones are skipped (their number still counts, so click names stay stable). */
    private void element(LineBuilder line, Element e, View view, Binder binder, String name, Scene scene) {
        de.flyingfinger.glyphwork.font.TextFont before = line.font();
        try {
            if (!Boolean.TRUE.equals(e.visible().test(view))) {
                return;
            }
            line.font(fontOf(e, before));
            switch (e) {
                case Panel p -> panel(line, p, view, binder, name, scene);
                case Label l -> label(line, l, view, name, scene);
                case Button b -> button(line, b, view, binder, name);
                case Hitbox h -> hitbox(line, h.x(), h.y(), h.width(), h.height(),
                    h.onClick() == null ? null : binder.bind(name, h.onClick()), tooltip(h.tooltip(), view));
                case Icon ic -> {
                    String item = ic.item().apply(view);
                    int dy = headOf(item) != null
                        ? headShift("Icon", name, ic.y(), ic.y() + (IconCatalog.SIZE - LineBuilder.HEAD) / 2) : 0;
                    if (icon(line, item, ic.x(), ic.y() + dy, ic.tint() == null ? null : ic.tint().apply(view))) {
                        count(line, ic.count() == null ? null : ic.count().apply(view), ic.x(), ic.y() + dy);
                    }
                    HoverEventSource<?> itemTip = ic.hoverItem() != null ? safeItem(ic.hoverItem().apply(view))
                        : ic.itemTooltip() ? itemHover(item) : null;
                    hitbox(line, ic.x(), ic.y() + dy, IconCatalog.SIZE, IconCatalog.SIZE,
                        ic.onClick() == null ? null : binder.bind(name, ic.onClick()),
                        itemTip != null ? itemTip : tooltip(ic.tooltip(), view));
                }
                case ListView<?> l -> list(line, l, view, binder, name);
                case Grid<?> g -> grid(line, g, view, binder, name);
                case Slider s -> slider(line, s, view, binder, name);
                case Checkbox cb -> checkbox(line, cb, view, binder, name);
                case Choice ch -> choice(line, ch, view, binder, name);
                case Bar b -> bar(line, b, view);
                case Image im -> image(line, im, view, binder, name);
                case Tabs t -> tabs(line, t, view, binder, name, scene);
                case Scroll sc -> scroll(line, sc, view, binder, name, scene);
                case Section sec -> section(line, sec, view, binder, name, scene);
                case Segments sg -> segments(line, sg, view, binder, name);
                case Stepper st -> stepper(line, st, view, binder, name);
                case Table<?> tb -> table(line, tb, view, binder, name);
                case Badge bd -> badge(line, bd, view);
                case Chart ct -> chart(line, ct, view);
                case Head hd -> {
                    String who = hd.player().apply(view);
                    if (who != null && !who.isBlank()) {
                        bigHead(line, who.trim(), hd.x(), hd.y(), hd.size());
                        hitbox(line, hd.x(), hd.y(), hd.size(), hd.size(),
                            hd.onClick() == null ? null : binder.bind(name, hd.onClick()), tooltip(hd.tooltip(), view));
                    }
                }
            }
        } catch (RuntimeException ex) {
            // a failing binding hides this element instead of breaking the whole screen
            warnOnce("render:" + name + ":" + ex, "Element " + name + " failed to render: " + ex);
        } finally {
            line.font(before);
        }
    }

    /** No color stands for "the skin's text color" (dark gray in vanilla, light on dark skins). */
    private TextColor skinText(@Nullable TextColor color) {
        return color == null ? TextColor.color(theme.text()) : color;
    }

    /**
     * "head:Name" or "head:&lt;uuid&gt;": the player's head as a component, or null if {@code item} is
     * no head. Online players send their skin along (no lookup by the client).
     */
    static @Nullable Component headOf(@Nullable String item) {
        if (item == null || !item.regionMatches(true, 0, "head:", 0, 5)) {
            return null;
        }
        String who = item.substring(5).trim();
        if (who.isEmpty()) {
            return null;
        }
        try {
            java.util.UUID id = java.util.UUID.fromString(who);
            org.bukkit.entity.Player online = org.bukkit.Bukkit.getServer() == null ? null : org.bukkit.Bukkit.getPlayer(id);
            return online instanceof PlayerHeadObjectContents.SkinSource src
                ? Component.object(ObjectContents.playerHead(src)) : Component.object(ObjectContents.playerHead(id));
        } catch (IllegalArgumentException notUuid) {
            if (!who.matches("[A-Za-z0-9_]{1,16}")) {
                return null;
            }
            org.bukkit.entity.Player online = org.bukkit.Bukkit.getServer() == null ? null : org.bukkit.Bukkit.getPlayerExact(who);
            return online instanceof PlayerHeadObjectContents.SkinSource src
                ? Component.object(ObjectContents.playerHead(src)) : Component.object(ObjectContents.playerHead(who));
        }
    }

    /**
     * How far an element must move so that its player head (wanted at {@code headTop}) lands on the
     * 9 px text grid: heads cannot be shifted, so the element moves with them (at most 4 px). Logs
     * once which position avoids the move.
     */
    private int headShift(String what, String name, int y, int headTop) {
        int index = Math.max(1, Math.round((headTop + 1) / (float) ShiftFonts.LINE));
        int dy = index * ShiftFonts.LINE - 1 - headTop;
        if (dy != 0 && hinted.add(name + ":" + y + ":" + dy)) {
            log.info(what + " " + name + " at y=" + y + " moved " + Math.abs(dy) + " px " + (dy > 0 ? "down" : "up")
                + " so that its player head sits in the middle (heads only fit the 9 px text grid); y=" + (y + dy)
                + " avoids the move");
        }
        return dy;
    }

    /**
     * Elements at least this high keep their place when they show a player head: the head moves
     * instead (at most 4 px from the middle, so it stays inside), which in a big button or cell is
     * barely seen, while moved frames make a board look uneven. Smaller ones move with the head.
     */
    static final int KEEP_PLACE = 24;

    static boolean keepsPlace(int height) {
        return height >= KEEP_PLACE;
    }

    /** Elements already reported by {@link #headShift}. */
    private final java.util.Set<String> hinted = new java.util.HashSet<>();

    static boolean isHead(@Nullable String item) {
        return item != null && item.regionMatches(true, 0, "head:", 0, 5);
    }

    /** Draws a head with its left edge at x, centered on {@code middle}; returns its top, or null. */
    private static @Nullable Integer head(LineBuilder line, @Nullable String item, int x, int middle) {
        Component head = headOf(item);
        return head == null ? null : line.head(head, x, middle - LineBuilder.HEAD / 2);
    }

    /**
     * Draws an item icon (16 x 16) or a player head ("head:Name", 8 x 8 in the middle of the icon's
     * place); unknown items (or icons disabled) draw nothing. Returns whether it drew.
     */
    private boolean icon(LineBuilder line, @Nullable String item, int x, int y, @Nullable TextColor tint) {
        if (isHead(item)) {
            // heads come from the client, not from the pack: shown in every display mode
            return head(line, item, x + (IconCatalog.SIZE - LineBuilder.HEAD) / 2, y + IconCatalog.SIZE / 2) != null;
        }
        if (item == null || item.isBlank() || !iconsThisPass) {
            return false;
        }
        if (icons == null) {
            warnOnce("icons-off", "Item icons are disabled (icons: false in config.yml); icons are not drawn");
            return false;
        }
        List<IconCatalog.Layer> layers = icons.icon(item);
        if (layers == null) {
            warnOnce("icon:" + item, "No icon for item '" + item + "' (unknown, or drawn by a special renderer"
                + " like heads, chests, beds, banners)");
            return false;
        }
        if (!packIconsThisPass && layers.stream().anyMatch(l -> l.texture().fromPack())) {
            return false;
        }
        line.icon(layers, x, y, tint);
        return true;
    }

    /** Inventory count color and its shadow (a quarter of the brightness, like vanilla). */
    private static final ShadowColor COUNT_SHADOW = LineBuilder.shadowOf(WHITE);

    /**
     * The stack size at the bottom right of a 16 x 16 icon at (x, y), placed like in the inventory:
     * right edge at x + 17 (with shadow), top at y + 9. "1" and empty show nothing.
     */
    private void count(LineBuilder line, @Nullable String count, int x, int y) {
        count(line, count, x, y, Integer.MAX_VALUE);
    }

    /** Same, but the count (7 px + 1 px shadow) ends above {@code bottom}, e.g. the end of a list row. */
    private void count(LineBuilder line, @Nullable String count, int x, int y, int bottom) {
        if (count == null) {
            return;
        }
        String s = count.trim();
        if (s.isEmpty() || s.equals("1")) {
            return;
        }
        line.text(s, x + 17 - line.textWidth(s), Math.min(y + 9, bottom - 8), WHITE, COUNT_SHADOW);
    }

    /**
     * Words of {@code text} in lines no wider than {@code width} px; "\n" starts a new line and a
     * word longer than a line is cut into pieces.
     */
    static List<String> wrapText(LineBuilder line, String text, int width) {
        List<String> out = new java.util.ArrayList<>();
        for (String para : text.split("\n", -1)) {
            StringBuilder cur = new StringBuilder();
            for (String word : para.split(" ")) {
                String next = cur.isEmpty() ? word : cur + " " + word;
                if (line.visibleWidth(next) <= width) {
                    cur.setLength(0);
                    cur.append(next);
                    continue;
                }
                if (!cur.isEmpty()) {
                    out.add(cur.toString());
                    cur.setLength(0);
                }
                // a word that does not fit on a line of its own is cut
                String w = word;
                while (line.visibleWidth(w) > width && w.length() > 1) {
                    int n = w.length() - 1;
                    while (n > 1 && line.visibleWidth(w.substring(0, n)) > width) {
                        n--;
                    }
                    out.add(w.substring(0, n));
                    w = w.substring(n);
                }
                cur.append(w);
            }
            out.add(cur.toString());
        }
        return out;
    }

    /** The vanilla tooltip of an item id ("diamond"), or null for heads, unknown and non-vanilla items. */
    private @Nullable HoverEventSource<?> itemHover(@Nullable String item) {
        if (item == null || isHead(item)) {
            return null;
        }
        String id = item.trim().toLowerCase();
        if (id.startsWith("minecraft:")) {
            id = id.substring("minecraft:".length());
        }
        // the client rejects the whole dialog for an item it does not know, so only catalog items
        if (id.contains(":") || icons == null || icons.icon(id) == null) {
            return null;
        }
        return HoverEvent.showItem(Key.key("minecraft", id), 1);
    }

    /** An item hover from the API; item ids that are not vanilla items are dropped (see itemHover). */
    private @Nullable HoverEventSource<?> safeItem(@Nullable HoverEventSource<?> src) {
        if (src == null) {
            return null;
        }
        HoverEvent<?> e = src.asHoverEvent();
        if (e.action() == HoverEvent.Action.SHOW_ITEM && e.value() instanceof HoverEvent.ShowItem si
            && si.item().namespace().equals("minecraft") && icons != null && icons.icon(si.item().value()) == null) {
            return null;
        }
        return src;
    }

    /**
     * Frame ("slot") with a fill from the left: value / max of the inner width (1 px inset),
     * pixel exact with the fill strips, otherwise in whole tiles; text in the middle.
     */
    private void bar(LineBuilder line, Bar b, View view) {
        Frame bg = frame(b.frame());
        int t = bg == null ? 8 : bg.tileSize();
        int w = Math.max(t, b.width() / t * t);
        int h = Math.max(t, b.height() / t * t);
        if (bg != null) {
            line.frame(bg, b.x(), b.y(), w, h, null, null, null);
        }
        double ratio = Bar.ratio(b.value().apply(view), b.max().apply(view));
        int inner = w - 2;
        int fill = (int) Math.round(ratio * inner);
        TextColor color = b.fill().apply(view);
        de.flyingfinger.glyphwork.font.Sheet strips = fills == null ? null : fills.forHeight(h - 2);
        if (fill > 0 && strips != null) {
            int x = b.x() + 1;
            int rest = fill;
            for (int i = 0; i < FillSheets.WIDTHS.length; i++) {
                while (rest >= FillSheets.WIDTHS[i]) {
                    line.glyph(strips.glyph(i), x, b.y() + 1, color, null, null);
                    x += FillSheets.WIDTHS[i];
                    rest -= FillSheets.WIDTHS[i];
                }
            }
        } else if (fill > 0) {
            Frame f = frame("button");
            int tiles = Math.max(1, (int) Math.round(ratio * w / t));
            if (f != null) {
                line.frame(f, b.x(), b.y(), tiles * t, h, color, null, null);
            }
        }
        String s = b.text().apply(view);
        if (s != null && !s.isEmpty()) {
            s = line.fit(s, w - 4);
            // a bar 8 px high has no room for text: it goes above, like the experience level in vanilla
            int ty = h <= 8 ? b.y() - 9 : b.y() + (h - 7) / 2;
            line.centered(s, b.x(), w, ty, WHITE, LineBuilder.shadowOf(WHITE));
        }
        hitbox(line, b.x(), b.y(), w, h, null, tooltip(b.tooltip(), view));
    }

    private void image(LineBuilder line, Image im, View view, Binder binder, String name) {
        String id = im.image().apply(view);
        if (id == null || id.isBlank()) {
            return;
        }
        de.flyingfinger.glyphwork.font.ImageCatalog.Picture base = images.get(id);
        if (base == null) {
            warnOnce("image:" + id, "No picture '" + id + "' in plugins/Glyphwork/images/ (known: "
                + (images.size() == 0 ? "none" : String.join(", ", images.ids())) + ")");
            return;
        }
        de.flyingfinger.glyphwork.font.ImageCatalog.Picture p = images.sized(base, im.width(), im.height(), im.scale());
        if (p == null) {
            // the size is not in the pack: keep the place (and the click) free, draw nothing
            int[] d = de.flyingfinger.glyphwork.font.ImageCatalog.dims(base.width(), base.height(), im.width(), im.height(), im.scale());
            warnOnce("image-size:" + base.id() + "@" + d[0] + "x" + d[1], "Picture '" + base.id() + "' at " + d[0] + " x "
                + d[1] + " is not in the pack: call Glyphwork.get().imageSize(\"" + base.id() + "\", " + d[0] + ", "
                + d[1] + ") in onEnable (YAML menus add their sizes by themselves)");
            hitbox(line, im.x(), im.y(), d[0], d[1],
                im.onClick() == null ? null : binder.bind(name, im.onClick()), tooltip(im.tooltip(), view));
            return;
        }
        line.image(p, im.x(), im.y(), im.tint() == null ? null : im.tint().apply(view));
        hitbox(line, im.x(), im.y(), Math.max(1, p.width()), Math.max(1, p.height()),
            im.onClick() == null ? null : binder.bind(name, im.onClick()), tooltip(im.tooltip(), view));
    }

    /**
     * Tab buttons side by side (the active one in its own color), the panel below, then the
     * elements of the active tab. A click on a tab selects it and draws the scene again.
     */
    private void tabs(LineBuilder line, Tabs t, View view, Binder binder, String name, Scene scene) {
        List<Tabs.Tab> all = t.tabs();
        if (all.isEmpty()) {
            return;
        }
        Tabs.Tab active = t.active(view);
        Frame frame = frame(t.frame());
        int n = all.size();
        int ts = frame == null ? 8 : frame.tileSize();
        int cols = Math.max(n, t.width() / ts);
        int head = Math.max(1, Tabs.HEADER / ts);
        int body = Math.max(1, (t.height() - Tabs.HEADER) / ts);
        // tabs cover whole tiles, so the active one joins the panel without a seam
        int[] col = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            col[i] = i * cols / n;
        }
        if (frame != null) {
            // the other tabs first, 2 px lower: the panel drawn after them covers their lower edge
            for (int i = 0; i < n; i++) {
                Tabs.Tab tab = all.get(i);
                if (tab == active) {
                    continue;
                }
                ClickEvent click = binder.bind(name + ":tab:" + tab.id(), Redraw.after(c -> t.select(c, tab.id())));
                line.frame(frame, t.x() + col[i] * ts, t.y() + 2, LineBuilder.cells(col[i + 1] - col[i], head), t.inactiveTint(),
                    click, null);
            }
            boolean[][] cells = new boolean[head + body][cols];
            for (int r = 0; r < head + body; r++) {
                for (int c = 0; c < cols; c++) {
                    cells[r][c] = r >= head || (active != null && c >= col[all.indexOf(active)] && c < col[all.indexOf(active) + 1]);
                }
            }
            line.frame(frame, t.x(), t.y(), cells, null, null, null);
        }
        TextColor text = TextColor.color(theme.text());
        for (int i = 0; i < n; i++) {
            Tabs.Tab tab = all.get(i);
            boolean on = tab == active;
            int x0 = t.x() + col[i] * ts;
            int tw = (col[i + 1] - col[i]) * ts;
            int ty = t.y() + (on ? 0 : 2);
            int textX = x0;
            if (tab.icon() != null && icon(line, tab.icon(), x0 + 3, ty, null)) {
                textX += IconCatalog.SIZE + 3;
                tw -= IconCatalog.SIZE + 3;
            }
            line.centered(line.fit(tab.title(), tw - 6), textX, tw, ty + 5, text, null);
        }
        if (active != null) {
            elements(line, active.elements(), view, binder, i -> name + "/" + active.id() + "#" + i, scene);
        }
    }

    /**
     * A window onto its elements: first measured (how far down they reach), then drawn moved up by
     * the position, only what fits completely. The scroll bar comes last, outside the window.
     */
    private void scroll(LineBuilder line, Scroll s, View view, Binder binder, String name, Scene scene) {
        List<Element> inner = s.elements();
        line.window(s.y(), s.y(), 0);
        elements(line, inner, view, (n, a) -> null, i -> name + "/" + i, scene);
        int bottom = line.endWindow();
        int content = bottom == Integer.MIN_VALUE ? 0 : bottom - s.y();
        int step = s.step();
        // the last position shows the end of the content (in whole steps, so it stays reachable)
        int max = Math.max(0, (content - s.height() + step - 1) / step * step);
        int off = Math.min(s.offset(view), max) / step * step;
        if (s.frame() != null) {
            Frame f = frame(s.frame());
            if (f != null) {
                line.frame(f, s.x(), s.y(), s.width(), s.height(), null, null, null);
            }
        }
        line.window(s.y(), s.y() + s.height(), -off);
        elements(line, inner, view, binder, i -> name + "/" + i, scene);
        line.endWindow();
        if (max == 0) {
            return;
        }
        int bx = s.x() + s.width() - Scroll.BAR;
        String key = s.key(view);
        Frame button = frame("button");
        Frame slot = frame("slot");
        boolean up = off > 0;
        boolean down = off < max;
        int arrow = 16;
        if (button != null) {
            line.frame(button, bx, s.y(), Scroll.BAR, arrow, up ? Button.GRAY : Button.DISABLED,
                up ? binder.bind(name + ":up", Redraw.after(c -> c.set(key, Math.max(0, off - step)))) : null, null);
            line.frame(button, bx, s.y() + s.height() - arrow, Scroll.BAR, arrow, down ? Button.GRAY : Button.DISABLED,
                down ? binder.bind(name + ":down", Redraw.after(c -> c.set(key, Math.min(max, off + step)))) : null, null);
        }
        line.centered("▲", bx, Scroll.BAR, s.y() + 4, up ? WHITE : DISABLED_TEXT, up ? LineBuilder.shadowOf(WHITE) : null);
        line.centered("▼", bx, Scroll.BAR, s.y() + s.height() - arrow + 5, down ? WHITE : DISABLED_TEXT,
            down ? LineBuilder.shadowOf(WHITE) : null);
        // track between the arrows; the knob shows which part is visible, a click jumps there
        int ts = slot == null ? 8 : slot.tileSize();
        int top = s.y() + arrow;
        int track = (s.height() - 2 * arrow) / ts * ts;
        if (track < ts) {
            return;
        }
        if (slot != null) {
            line.frame(slot, bx, top, Scroll.BAR, track, null, null, null);
        }
        int knob = Math.max(ts, Math.min(track, track * s.height() / Math.max(1, content) / ts * ts));
        int ky = top + (track - knob) * off / max;
        if (button != null) {
            line.frame(button, bx, ky, Scroll.BAR, knob, null, null, null);
        }
        int segments = track / 8;
        for (int i = 0; i < segments; i++) {
            int target = segments == 1 ? 0 : Math.round((float) i / (segments - 1) * max / step) * step;
            if (target == off) {
                continue;
            }
            hitbox(line, bx, top + i * 8, Scroll.BAR, 8,
                binder.bind(name + ":to" + target, Redraw.after(c -> c.set(key, target))), null);
        }
    }

    /**
     * Title bar ("▼ Title", a button frame) and, while open, the area below with its elements. A
     * click on the title bar opens or closes it; what lies below moves (see {@link #elements}).
     */
    private void section(LineBuilder line, Section sec, View view, Binder binder, String name, Scene scene) {
        boolean open = sec.isOpen(view);
        Frame bar = frame("button");
        ClickEvent click = binder.bind(name + ":toggle", Redraw.after(sec::toggle));
        if (open && sec.body() > 0) {
            Frame body = frame(sec.frame());
            if (body != null) {
                line.frame(body, sec.x(), sec.y() + Section.HEADER, sec.width(), sec.body(), null, null, null);
            }
        }
        if (bar != null) {
            line.frame(bar, sec.x(), sec.y(), sec.width(), Section.HEADER, sec.tint(), click, null);
        } else {
            hitbox(line, sec.x(), sec.y(), sec.width(), Section.HEADER, click, null);
        }
        int w = bar == null ? sec.width() : Math.max(bar.tileSize(), sec.width() / bar.tileSize() * bar.tileSize());
        ShadowColor shadow = LineBuilder.shadowOf(WHITE);
        line.text(open ? "▼" : "▶", sec.x() + 5, sec.y() + 4, WHITE, shadow);
        String title = sec.title().apply(view);
        if (title != null && !title.isEmpty()) {
            line.text(line.fit(title, w - 22), sec.x() + 16, sec.y() + 4, WHITE, shadow);
        }
        if (open) {
            elements(line, sec.elements(), view, binder, i -> name + "/" + i, scene);
        }
    }

    /** Buttons side by side in whole tiles, the picked one in its own color; a click picks another. */
    private void segments(LineBuilder line, Segments sg, View view, Binder binder, String name) {
        List<String> opts = sg.options();
        Frame f = frame("button");
        int ts = f == null ? 8 : f.tileSize();
        int n = opts.size();
        int cols = Math.max(n, sg.width() / ts);
        int h = f == null ? sg.height() : Math.max(ts, sg.height() / ts * ts);
        String picked = sg.picked(view);
        TextColor tint = sg.tint().apply(view);
        ShadowColor shadow = LineBuilder.shadowOf(WHITE);
        for (int i = 0; i < n; i++) {
            String id = opts.get(i);
            int x0 = sg.x() + i * cols / n * ts;
            int w = ((i + 1) * cols / n - i * cols / n) * ts;
            boolean on = id.equals(picked);
            ClickEvent click = on || sg.onChange() == null ? null
                : binder.bind(name + ":" + i, Redraw.after(c -> sg.onChange().accept(c, id)));
            Component tip = sg.tooltip() == null ? null : sg.tooltip().apply(id);
            if (f != null) {
                line.frame(f, x0, sg.y(), w, h, on ? sg.selectedTint() : tint, click, tip);
            } else {
                hitbox(line, x0, sg.y(), w, h, click, tip);
            }
            String s = line.fit(String.valueOf(sg.text().apply(id)), w - 6);
            line.centered(s, x0, w, sg.y() + (h - 7) / 2, WHITE, shadow);
        }
    }

    /** "−" button, the value in a sunken field, "+" button; a button at its limit is grayed out. */
    private void stepper(LineBuilder line, Stepper st, View view, Binder binder, String name) {
        Frame button = frame("button");
        Frame field = frame("slot");
        int ts = button == null ? 8 : button.tileSize();
        int b = Math.max(ts, Stepper.HEIGHT / ts * ts);
        int w = Math.max(2 * b + ts, st.width() / ts * ts);
        double now = st.current(view);
        boolean down = now > st.min() && st.onChange() != null;
        boolean up = now < st.max() && st.onChange() != null;
        ClickEvent minus = down ? binder.bind(name + ":minus", Redraw.after(c -> st.onChange().accept(c, st.stepped(c, -1)))) : null;
        ClickEvent plus = up ? binder.bind(name + ":plus", Redraw.after(c -> st.onChange().accept(c, st.stepped(c, 1)))) : null;
        Component tip = tooltip(st.tooltip(), view);
        if (field != null) {
            line.frame(field, st.x() + b, st.y(), w - 2 * b, Stepper.HEIGHT, null, null, null);
        }
        hitbox(line, st.x() + b, st.y(), w - 2 * b, Stepper.HEIGHT, null, tip);
        if (button != null) {
            line.frame(button, st.x(), st.y(), b, Stepper.HEIGHT, down ? st.tint() : Button.DISABLED, minus,
                down ? Component.text(text(st, st.stepped(view, -1))) : null);
            line.frame(button, st.x() + w - b, st.y(), b, Stepper.HEIGHT, up ? st.tint() : Button.DISABLED, plus,
                up ? Component.text(text(st, st.stepped(view, 1))) : null);
        } else {
            hitbox(line, st.x(), st.y(), b, Stepper.HEIGHT, minus, null);
            hitbox(line, st.x() + w - b, st.y(), b, Stepper.HEIGHT, plus, null);
        }
        int ty = st.y() + (Stepper.HEIGHT - 7) / 2;
        line.centered("−", st.x(), b, ty, down ? WHITE : DISABLED_TEXT, down ? LineBuilder.shadowOf(WHITE) : null);
        line.centered("+", st.x() + w - b, b, ty, up ? WHITE : DISABLED_TEXT, up ? LineBuilder.shadowOf(WHITE) : null);
        line.centered(line.fit(text(st, now), w - 2 * b - 6), st.x() + b, w - 2 * b, ty, WHITE, LineBuilder.shadowOf(WHITE));
    }

    private static String text(Stepper st, double value) {
        return st.text() != null ? String.valueOf(st.text().apply(value)) : de.flyingfinger.glyphwork.dialog.FormValues.format(value);
    }

    /** Header row, a 1 px line, then the rows of this page, every column aligned on its own. */
    private <T> void table(LineBuilder line, Table<T> tb, View view, Binder binder, String name) {
        List<T> items = tb.items().apply(view);
        List<Table.Column<T>> cols = tb.columns();
        int perPage = Math.max(1, tb.rows());
        int page = pageOf(view, tb.id(), items.size(), perPage);
        int rh = Math.max(9, tb.rowHeight());
        int head = tb.header() ? rh : 0;
        Frame bg = frame(tb.frame());
        int frameHeight = head + tb.rows() * rh + 2;
        if (bg != null) {
            frameHeight = tilesUp(frameHeight, bg.tileSize());
            line.frame(bg, tb.x(), tb.y(), tb.width(), frameHeight, null, null, null);
        }
        int width = bg == null ? tb.width() : Math.max(bg.tileSize(), tb.width() / bg.tileSize() * bg.tileSize());
        int[] widths = tb.widths(width - 6);
        int top = tb.y() + 1;
        if (tb.header()) {
            int cx = tb.x() + 3;
            for (int c = 0; c < cols.size(); c++) {
                cell(line, cols.get(c).title(), false, cx, top + (rh - 7) / 2, widths[c], cols.get(c).align(), tb.headerColor());
                cx += widths[c];
            }
            rule(line, tb.x() + 2, top + rh - 1, width - 4, TextColor.color(0x8B8B8B), false);
            top += rh;
        }
        Frame highlight = theme.find("button");
        for (int r = 0; r < tb.rows(); r++) {
            int index = page * perPage + r;
            if (index >= items.size()) {
                break;
            }
            T item = items.get(index);
            int rowTop = top + r * rh;
            if (highlight != null && tb.isSelected(view, item)) {
                line.frame(highlight, tb.x(), rowTop, width, rh, tb.selectedTint(), null, null);
            }
            TextColor color = tb.color().apply(item);
            int cx = tb.x() + 3;
            for (int c = 0; c < cols.size(); c++) {
                String v = cols.get(c).value().apply(item);
                cell(line, v == null ? "" : v, tb.markup(), cx, rowTop + (rh - 7) / 2, widths[c], cols.get(c).align(), color);
                cx += widths[c];
            }
            ClickEvent click = tb.onClick() == null ? null : binder.bind(name + ":row" + index, c -> tb.onClick().accept(c, item));
            hitbox(line, tb.x(), rowTop, width, rh, click, tb.tooltip() == null ? null : tb.tooltip().apply(item));
        }
        pager(line, tb.id(), page, pages(items.size(), perPage), tb.x(), tb.y() + frameHeight + 4, width, binder, name);
    }

    /** One table cell: cut to its column (3 px apart from the next) and aligned in it. */
    private void cell(LineBuilder line, String s, boolean markup, int x, int y, int w, Label.Align align, TextColor color) {
        int room = Math.max(1, w - 3);
        if (markup) {
            List<RichText.Span> spans = RichText.fit(line.font(), RichText.parse(s, new RichText.Look(color, false, false, false, false)), room);
            int vw = RichText.visibleWidth(line.font(), spans);
            rich(line, spans, x + offset(align, room, vw), y, color, true);
            return;
        }
        String t = line.fit(s, room);
        line.text(t, x + offset(align, room, line.visibleWidth(t)), y, color, LineBuilder.shadowOf(color));
    }

    private static int offset(Label.Align align, int room, int width) {
        return switch (align) {
            case LEFT -> 0;
            case CENTER -> (room - width) / 2;
            case RIGHT -> room - width;
        };
    }

    /** A pill: its color with cut corners, the text on it; empty text or "0" draws nothing. */
    private void badge(LineBuilder line, Badge bd, View view) {
        String s = bd.shown(view);
        if (s == null) {
            return;
        }
        s = line.fit(s, 60);
        int tw = line.visibleWidth(s);
        int w = Math.max(Badge.HEIGHT, tw + 5);
        TextColor color = bd.color().apply(view);
        box(line, bd.x() + 1, bd.y(), w - 2, 1, color);
        box(line, bd.x(), bd.y() + 1, w, Badge.HEIGHT - 2, color);
        box(line, bd.x() + 1, bd.y() + Badge.HEIGHT - 1, w - 2, 1, color);
        line.text(s, bd.x() + (w - tw + 1) / 2, bd.y() + 1, bd.textColor());
        hitbox(line, bd.x(), bd.y(), w, Badge.HEIGHT, null, tooltip(bd.tooltip(), view));
    }

    /** Columns from the bottom of the frame, pixel exact; labels below, tooltips per column. */
    private void chart(LineBuilder line, Chart ct, View view) {
        Frame bg = frame(ct.frame());
        int t = bg == null ? 8 : bg.tileSize();
        int w = Math.max(2 * t, ct.width() / t * t);
        int h = Math.max(2 * t, ct.height() / t * t);
        if (bg != null) {
            line.frame(bg, ct.x(), ct.y(), w, h, null, null, null);
        }
        List<Double> values = ct.values().apply(view);
        List<String> labels = ct.labels().apply(view);
        int n = values.size();
        if (n == 0) {
            return;
        }
        double max = ct.maxOf(view, values);
        int innerW = w - 2;
        int innerH = h - 2;
        int gap = n > 1 ? ct.gap() : 0;
        int colW = Math.max(1, (innerW - gap * (n - 1)) / n);
        int x0 = ct.x() + 1 + Math.max(0, (innerW - (colW * n + gap * (n - 1))) / 2);
        for (int i = 0; i < n; i++) {
            double v = values.get(i) == null ? 0 : values.get(i);
            double share = Bar.ratio(v, max);
            int ch = (int) Math.round(share * innerH);
            int cx = x0 + i * (colW + gap);
            if (ch > 0) {
                box(line, cx, ct.y() + 1 + innerH - ch, colW, ch, ct.fill().apply(view, share));
            }
            String label = i < labels.size() ? labels.get(i) : null;
            if (label != null && !label.isBlank()) {
                line.centered(line.fit(label, colW + gap), cx - gap / 2, colW + gap, ct.y() + h + 2, skinText(null));
            }
            Component tip = ct.tooltip() != null ? ct.tooltip().apply(view, i)
                : Component.text((label == null || label.isBlank() ? "" : label + ": ")
                    + de.flyingfinger.glyphwork.dialog.FormValues.format(v));
            hitbox(line, cx, ct.y() + 1, colW + (i < n - 1 ? gap : 0), innerH, null, tip);
        }
    }

    /** A filled rectangle from the fill strips (14, 6 and 1 px high); nothing without them. */
    private void box(LineBuilder line, int x, int y, int w, int h, TextColor color) {
        if (fills == null) {
            warnOnce("fills-off", "No fill strips in the pack: badges and charts are not drawn");
            return;
        }
        int yy = y;
        int rest = h;
        for (int sh : new int[] {14, 6, 1}) {
            de.flyingfinger.glyphwork.font.Sheet strips = fills.forHeight(sh);
            while (strips != null && w > 0 && rest >= sh) {
                strip(line, strips, x, yy, w, color);
                yy += sh;
                rest -= sh;
            }
        }
    }

    /** The skin's frame of this name; null for "none" (draw no frame) or a frame the skin lacks (logged). */
    /**
     * Checks a frame or image name a menu uses ({@code kind} "frame" or "image"); returns what is
     * wrong, or null if the skin or images/ have it.
     */
    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable String unknown(String kind, String name) {
        if (kind.equals("frame")) {
            return "none".equalsIgnoreCase(name) || theme.find(name) != null ? null
                : "skin '" + theme.id() + "' has no frame '" + name + "'";
        }
        if (kind.equals("image")) {
            return images.get(name) != null ? null : "no picture '" + name + "' in images/ (known: "
                + (images.size() == 0 ? "none" : String.join(", ", images.ids())) + ")";
        }
        return null;
    }

    private @Nullable Frame frame(String name) {
        if ("none".equalsIgnoreCase(name)) {
            return null;
        }
        Frame f = theme.find(name);
        if (f == null) {
            warnOnce("frame:" + name, "Theme " + theme.id() + " has no frame '" + name + "'");
        }
        return f;
    }

    private void warnOnce(String key, String message) {
        if (warned.add(key)) {
            log.warning(message);
        }
    }

    private static @Nullable Component tooltip(java.util.function.@Nullable Function<View, @Nullable Component> f, View view) {
        return f == null ? null : f.apply(view);
    }

    /** Rounds a size up to whole tiles. */
    private static int tilesUp(int size, int tile) {
        return Math.max(tile, (size + tile - 1) / tile * tile);
    }

    private void panel(LineBuilder line, Panel p, View view, Binder binder, String name, Scene scene) {
        Frame f = frame(p.frame());
        if (f == null) {
            return;
        }
        ClickEvent click = p.onClick() == null ? null : binder.bind(name, p.onClick());
        Component tip = tooltip(p.tooltip(), view);
        if (p.cells() != null) {
            line.frame(f, p.x(), p.y(), p.cells(), p.tint().apply(view), click, tip);
        } else if (p.x() == 0 && p.y() == 0 && p.width() == scene.width() && p.height() == scene.height()) {
            // the background covers the whole scene, also when its size is no multiple of the tile
            int t = f.tileSize();
            line.frame(f, 0, 0, tilesUp(p.width(), t), tilesUp(p.height(), t), p.tint().apply(view), click, tip);
        } else {
            line.frame(f, p.x(), p.y(), p.width(), p.height(), p.tint().apply(view), click, tip);
        }
    }

    private void label(LineBuilder line, Label l, View view, String name, Scene scene) {
        String s = l.text().apply(view);
        if (s == null || s.isEmpty()) {
            return;
        }
        TextColor color = skinText(l.color().apply(view));
        RichText.Look base = new RichText.Look(color, l.bold(), l.italic(), l.underline(), l.strikethrough());
        List<RichText.Span> spans = l.markup() ? RichText.parse(s, base) : RichText.plain(s, base);
        List<List<RichText.Span>> lines;
        int lineHeight = l.lineHeight() > 0 ? l.lineHeight() : line.font().lineHeight();
        if (l.wrap() && l.width() > 0) {
            lines = RichText.wrap(line.font(), spans, l.width());
        } else {
            lines = RichText.splitLines(spans);
            if (l.width() > 0) {
                lines.replaceAll(part -> RichText.fit(line.font(), part, l.width()));
            } else {
                edgeCut(l, lines, name, scene, line.font());
            }
        }
        for (int i = 0; i < lines.size(); i++) {
            List<RichText.Span> part = lines.get(i);
            int w = RichText.visibleWidth(line.font(), part);
            int lx = l.x() + (l.width() <= 0 ? 0 : switch (l.align()) {
                case LEFT -> 0;
                case CENTER -> (l.width() - w) / 2;
                case RIGHT -> l.width() - w;
            });
            rich(line, part, lx, l.y() + i * lineHeight, color, l.shadow());
        }
        if (l.width() <= 0) {
            checkOverlap(l, lines, view, name, scene, line.font(), lineHeight);
        }
    }

    /** Room kept free at the right edge of the scene (the frame of the background panel). */
    static final int EDGE = 4;

    /**
     * A label without a width ends at the right edge of the scene (since 1.5): longer text is cut
     * with "..." instead of running out of the menu, with a hint once per label.
     */
    private void edgeCut(Label l, List<List<RichText.Span>> lines, String name, Scene scene,
                         de.flyingfinger.glyphwork.font.TextFont font) {
        int room = scene.width() - EDGE - l.x();
        if (room <= 0) {
            return;                                   // starts outside: a deliberate position, left alone
        }
        int widest = 0;
        for (List<RichText.Span> part : lines) {
            widest = Math.max(widest, RichText.visibleWidth(font, part));
        }
        if (widest <= room) {
            return;
        }
        lines.replaceAll(part -> RichText.fit(font, part, room));
        String shown = lines.isEmpty() ? "" : RichText.plainText(lines.getFirst());
        warnOnce("label-edge:" + scene.id() + ":" + name, "Label " + name + " ('" + (shown.length() > 30
            ? shown.substring(0, 30) + "..." : shown) + "' at x=" + l.x() + ", y=" + l.y() + ") is " + widest
            + " px wide but the menu leaves " + room + " px: it is cut. Shorten it, or give it width: "
            + room + " and wrap: true for several lines");
    }

    /**
     * A label without a width that runs into a button next to it is a layout slip that is easy to
     * miss (the button covers the end of the text): logged once per label and button. Only labels
     * at the top level, compared with the buttons there (scroll panes and tabs have their own space).
     */
    private void checkOverlap(Label l, List<List<RichText.Span>> lines, View view, String name, Scene scene,
                              de.flyingfinger.glyphwork.font.TextFont font, int lineHeight) {
        List<Element> top = scene.elements();
        if (top.stream().noneMatch(e -> e == l)) {
            return;
        }
        int w = 0;
        for (List<RichText.Span> part : lines) {
            w = Math.max(w, RichText.visibleWidth(font, part));
        }
        int h = (lines.size() - 1) * lineHeight + font.height();
        for (int i = 0; i < top.size(); i++) {
            if (!(top.get(i) instanceof Button b) || !Boolean.TRUE.equals(b.visible().test(view))) {
                continue;
            }
            boolean overlaps = l.x() < b.x() + b.width() && b.x() < l.x() + w
                && l.y() < b.y() + b.height() && b.y() < l.y() + h;
            if (overlaps && l.x() < b.x()) {         // text that starts left of the button and runs in
                String shown = lines.isEmpty() ? "" : RichText.plainText(lines.getFirst());
                warnOnce("label-over:" + name + ":" + i, "Label " + name + " ('" + (shown.length() > 30
                    ? shown.substring(0, 30) + "..." : shown) + "' at x=" + l.x() + ", y=" + l.y() + ") is " + w
                    + " px wide and runs into button " + scene.id() + "#" + i + " at x=" + b.x() + ", y=" + b.y()
                    + ": give the label a width (" + (b.x() - l.x() - 2) + " fits; longer text is cut) or move one of them");
            }
        }
    }

    /**
     * Formatted pieces from x on: bold and italic by the client, underline and strikethrough as
     * 1 px lines of our own (the client's lines would sit where the text line is, not where our
     * shifted glyphs are). Returns the advance.
     */
    private int rich(LineBuilder line, List<RichText.Span> spans, int x, int y, TextColor base, boolean shadow) {
        int cx = x;
        for (RichText.Span s : spans) {
            RichText.Look k = s.look();
            TextColor c = k.color() == null ? base : skinText(k.color());
            line.text(s.text(), cx, y, c, shadow ? LineBuilder.shadowOf(c) : null, k.bold(), k.italic());
            int w = RichText.width(line.font(), s);
            // like the client: from 1 px before the piece to the end of its advance
            if (k.underline()) {
                rule(line, cx - 1, y + 8, w + 1, c, shadow);
            }
            if (k.strike()) {
                rule(line, cx - 1, y + 4, w + 1, c, shadow);
            }
            cx += w;
        }
        return cx - x;
    }

    /** A 1 px line from the fill strips (and its shadow 1 px right and down). */
    private void rule(LineBuilder line, int x, int y, int w, TextColor color, boolean shadow) {
        de.flyingfinger.glyphwork.font.Sheet strips = fills == null ? null : fills.forHeight(1);
        if (strips == null || w <= 0) {
            return;
        }
        if (shadow) {
            strip(line, strips, x + 1, y + 1, w, TextColor.color((color.value() & 0xFCFCFC) >> 2));
        }
        strip(line, strips, x, y, w, color);
    }

    private static void strip(LineBuilder line, de.flyingfinger.glyphwork.font.Sheet strips, int x, int y, int w, TextColor color) {
        int rest = w;
        for (int i = 0; i < FillSheets.WIDTHS.length; i++) {
            while (rest >= FillSheets.WIDTHS[i]) {
                line.glyph(strips.glyph(i), x, y, color, null, null);
                x += FillSheets.WIDTHS[i];
                rest -= FillSheets.WIDTHS[i];
            }
        }
    }

    private void button(LineBuilder line, Button b, View view, Binder binder, String name) {
        Frame f = frame(b.frame());
        boolean enabled = Boolean.TRUE.equals(b.enabled().test(view));
        ClickEvent click = enabled && b.onClick() != null ? binder.bind(name, b.onClick()) : null;
        String bIcon = b.icon() == null ? null : b.icon().apply(view);
        Component bHead = headOf(bIcon);
        // frames are whole tiles: a 20 px button is drawn 16 px high, so center on what is drawn
        int h = f == null ? b.height() : Math.max(f.tileSize(), b.height() / f.tileSize() * f.tileSize());
        boolean painted = bHead != null && b.headSize() > LineBuilder.HEAD;    // painted heads sit anywhere
        int y = b.y() + (bHead != null && !painted && !keepsPlace(h) ? headShift("Button", name, b.y(), b.y() + (h - LineBuilder.HEAD) / 2) : 0);
        if (f != null) {
            line.frame(f, b.x(), y, b.width(), b.height(), enabled ? b.tint().apply(view) : Button.DISABLED,
                click, tooltip(b.tooltip(), view));
        } else {
            // without a frame (a link, a text button) invisible hit glyphs take the click and the tooltip
            hitbox(line, b.x(), y, b.width(), b.height(), click, tooltip(b.tooltip(), view));
        }
        int textX = b.x();
        // like the height: a 22 px button is drawn 16 px wide, so center on what is drawn
        int textW = f == null ? b.width() : Math.max(f.tileSize(), b.width() / f.tileSize() * f.tileSize());
        int textY = y + (h - 7) / 2;
        String label = b.text().apply(view);
        if (painted) {
            // a face of headSize px (at most what fits): alone in the middle, or at the left before the text
            int hs = Math.min(b.headSize(), Math.min(h, textW) - 4) / 8 * 8;
            boolean alone = label == null || label.isEmpty();
            int hx = alone ? b.x() + (textW - hs) / 2 : b.x() + 4;
            if (hs >= 8) {
                bigHead(line, headName(bIcon), hx, y + (h - hs) / 2, hs);
                textX += hs + 6;
                textW -= hs + 6;
            }
        } else if (bHead != null) {
            line.head(bHead, b.x() + 4, y + (h - LineBuilder.HEAD) / 2);
            textX += LineBuilder.HEAD + 4;
            textW -= LineBuilder.HEAD + 4;
        } else if (bIcon != null && icon(line, bIcon, b.x() + 3, y + (h - IconCatalog.SIZE) / 2, null)) {
            textX += IconCatalog.SIZE + 4;
            textW -= IconCatalog.SIZE + 4;
        }
        String s = label;
        if (s != null && !s.isEmpty()) {
            TextColor color = enabled ? b.color().apply(view) : TextColor.color(0xA0A0A0);
            if (b.markup() && enabled) {
                // formatted: measured and centered as pieces
                List<RichText.Span> spans = RichText.fit(line.font(), RichText.parse(s, new RichText.Look(color, false, false, false, false)), textW - 6);
                rich(line, spans, textX + (textW - RichText.visibleWidth(line.font(), spans)) / 2, textY, color, true);
                s = "";
            } else if (b.markup()) {
                s = RichText.plainText(RichText.parse(s, RichText.Look.PLAIN));
            }
            s = line.fit(s, textW - 6);
            // like vanilla buttons: shadow while enabled, flat when grayed out
            line.centered(s, textX, textW, textY, color, enabled ? LineBuilder.shadowOf(color) : null);
        }
    }

    /** Invisible clickable area, covered with 8 x 8 hit glyphs (the last row/column overlaps). */
    private void hitbox(LineBuilder line, int x, int y, int w, int h, @Nullable ClickEvent click, @Nullable HoverEventSource<?> tip) {
        if (click == null && tip == null) {
            return;
        }
        int size = hit.width();
        for (int yy = 0; yy < h; yy += size) {
            int ty = Math.min(yy, h - size);
            for (int xx = 0; xx < w; xx += size) {
                line.glyph(hit, x + Math.min(xx, w - size), y + ty, null, click, tip);
            }
        }
    }

    private <T> void list(LineBuilder line, ListView<T> l, View view, Binder binder, String name) {
        List<T> items = l.items().apply(view);
        int perPage = Math.max(1, l.rows());
        int page = pageOf(view, l.id(), items.size(), perPage);
        int height = l.rows() * l.rowHeight();
        boolean heads = false;
        boolean itemIcons = false;
        for (int r = 0; r < l.rows() && page * perPage + r < items.size() && l.icon() != null; r++) {
            String ic = l.icon().apply(items.get(page * perPage + r));
            if (headOf(ic) != null && l.headSize() <= LineBuilder.HEAD) {
                heads = true;
            } else if (ic != null && !ic.isBlank()) {
                itemIcons = true;
            }
        }
        // heads and item icons in one list share a 16 px column, so all texts start at the same x
        boolean wideColumn = heads && itemIcons;
        if (heads && l.rowHeight() % ShiftFonts.LINE != 0) {
            warnOnce("headrows:" + name, "List " + name + " shows player heads with row height " + l.rowHeight()
                + "; heads sit on the 9 px text grid, so rows only look even with a row height of 9 or 18");
        }
        int ly = l.y() + (heads && !keepsPlace(l.rowHeight()) ? headShift("List", name, l.y(), l.y() + (l.rowHeight() - LineBuilder.HEAD) / 2) : 0);
        Frame bg = frame(l.frame());
        int frameHeight = height;
        if (bg != null) {
            // rounded up to whole tiles, so that every row lies inside the frame (2 rows of 18 px: 40 px)
            frameHeight = tilesUp(height, bg.tileSize());
            line.frame(bg, l.x(), ly, l.width(), frameHeight, null, null, null);
        }
        Frame highlight = theme.find("button");
        for (int r = 0; r < l.rows(); r++) {
            int index = page * perPage + r;
            if (index >= items.size()) {
                break;
            }
            T item = items.get(index);
            int top = ly + r * l.rowHeight();
            if (highlight != null && l.isSelected(view, item)) {
                line.frame(highlight, l.x(), top, l.width(), l.rowHeight(), l.selectedTint(), null, null);
            }
            int textX = l.x() + 4;
            int textY = top + (l.rowHeight() - 7) / 2;
            String rowIcon = l.icon() == null ? null : l.icon().apply(item);
            Component rowHead = headOf(rowIcon);
            if (rowHead != null && l.headSize() > LineBuilder.HEAD) {
                int hs = Math.min(l.headSize(), l.rowHeight());
                bigHead(line, headName(rowIcon), l.x() + 3, top + (l.rowHeight() - hs) / 2, hs);
                textX += hs + 3;
            } else if (rowHead != null) {
                int hx = wideColumn ? l.x() + 3 + (IconCatalog.SIZE - LineBuilder.HEAD) / 2 : l.x() + 4;
                line.head(rowHead, hx, top + (l.rowHeight() - LineBuilder.HEAD) / 2);
                textX += wideColumn ? IconCatalog.SIZE + 2 : LineBuilder.HEAD + 3;
            } else if (rowIcon != null && icon(line, rowIcon, l.x() + 3, top + (l.rowHeight() - IconCatalog.SIZE) / 2, null)) {
                textX += IconCatalog.SIZE + 2;
                if (l.count() != null) {
                    // rows of 16 px leave no room below the icon: keep the count inside the row
                    count(line, l.count().apply(item), l.x() + 3, top + (l.rowHeight() - IconCatalog.SIZE) / 2,
                        top + l.rowHeight());
                }
            }
            TextColor color = l.color().apply(item);
            String rowText = String.valueOf(l.text().apply(item));
            if (l.markup()) {
                rich(line, RichText.fit(line.font(), RichText.parse(rowText, new RichText.Look(color, false, false, false, false)),
                    l.x() + l.width() - 4 - textX), textX, textY, color, true);
            } else {
                line.text(line.fit(rowText, l.x() + l.width() - 4 - textX), textX, textY, color, LineBuilder.shadowOf(color));
            }
            ClickEvent click = l.onClick() == null ? null
                : binder.bind(name + ":row" + index, c -> l.onClick().accept(c, item));
            HoverEventSource<?> rowItem = l.hoverItem() != null ? safeItem(l.hoverItem().apply(item))
                : l.itemTooltip() ? itemHover(rowIcon) : null;
            hitbox(line, l.x(), top, l.width(), l.rowHeight(), click,
                rowItem != null ? rowItem : l.tooltip() == null ? null : l.tooltip().apply(item));
        }
        pager(line, l.id(), page, pages(items.size(), perPage), l.x(), ly + frameHeight + 4, l.width(), binder, name);
    }

    private <T> void grid(LineBuilder line, Grid<T> g, View view, Binder binder, String name) {
        List<T> items = g.items().apply(view);
        int perPage = Math.max(1, g.cols() * g.rows());
        int page = pageOf(view, g.id(), items.size(), perPage);
        boolean noFrame = "none".equalsIgnoreCase(g.frame());
        Frame cell = noFrame ? null : frame(g.frame());
        boolean heads = false;
        for (int i = page * perPage; i < Math.min(items.size(), (page + 1) * perPage) && g.icon() != null; i++) {
            heads |= headOf(g.icon().apply(items.get(i))) != null;
        }
        heads &= g.headSize() <= LineBuilder.HEAD;     // painted heads sit anywhere
        if (heads && g.rows() > 1 && g.cellPitch() % ShiftFonts.LINE != 0) {
            warnOnce("headcells:" + name, "Grid " + name + " shows player heads with a cell pitch of " + g.cellPitch()
                + "; heads sit on the 9 px text grid, so rows only look even with a pitch of 18 or 27");
        }
        int gy = g.y() + (heads && !keepsPlace(g.cellSize()) ? headShift("Grid", name, g.y(), g.y() + (g.cellSize() - LineBuilder.HEAD) / 2) : 0);
        for (int r = 0; r < g.rows(); r++) {
            for (int c = 0; c < g.cols(); c++) {
                int index = page * perPage + r * g.cols() + c;
                int cx = g.x() + c * g.cellPitch();
                int cy = gy + r * g.cellPitch();
                T item = index < items.size() ? items.get(index) : null;
                ClickEvent click = item == null || g.onClick() == null ? null
                    : binder.bind(name + ":cell" + index, k -> g.onClick().accept(k, item));
                HoverEventSource<?> cellItem = item == null ? null : g.hoverItem() != null ? safeItem(g.hoverItem().apply(item))
                    : g.itemTooltip() && g.icon() != null ? itemHover(g.icon().apply(item)) : null;
                HoverEventSource<?> tip = cellItem != null ? cellItem
                    : item == null || g.tooltip() == null ? null : g.tooltip().apply(item);
                if (cell != null) {
                    TextColor tint = item == null ? null : g.isSelected(view, item) ? g.selectedTint() : g.tint().apply(item);
                    line.frame(cell, cx, cy, g.cellSize(), g.cellSize(), tint, click, tip);
                } else if (noFrame && item != null) {
                    hitbox(line, cx, cy, g.cellSize(), g.cellSize(), click, tip);
                }
                boolean drewIcon = false;
                if (item != null && g.icon() != null) {
                    String cellIcon = g.icon().apply(item);
                    Component cellHead = headOf(cellIcon);
                    if (cellHead != null && g.headSize() > LineBuilder.HEAD) {
                        int hs = Math.min(g.headSize(), g.cellSize());
                        bigHead(line, headName(cellIcon), cx + (g.cellSize() - hs) / 2, cy + (g.cellSize() - hs) / 2, hs);
                        drewIcon = true;
                    } else if (cellHead != null) {
                        int off = (g.cellSize() - LineBuilder.HEAD) / 2;
                        line.head(cellHead, cx + off, cy + off);
                        drewIcon = true;
                    } else {
                        int off = (g.cellSize() - IconCatalog.SIZE) / 2;
                        drewIcon = icon(line, cellIcon, cx + off, cy + off, null);
                    }
                    if (drewIcon && g.count() != null) {
                        int off = (g.cellSize() - IconCatalog.SIZE) / 2;
                        count(line, g.count().apply(item), cx + off, cy + off);
                    }
                }
                if (item != null) {
                    String label = g.text().apply(item);
                    if ((label == null || label.isBlank()) && !drewIcon && g.icon() != null) {
                        label = shortName(g.icon().apply(item));
                    }
                    String s = line.fit(label == null ? "" : label, g.cellSize() - 2);
                    TextColor color = g.color().apply(item);
                    line.centered(s, cx, g.cellSize(), cy + (g.cellSize() - 7) / 2, color, LineBuilder.shadowOf(color));
                }
            }
        }
        pager(line, g.id(), page, pages(items.size(), perPage), g.x(), gy + g.rows() * g.cellPitch() + 2,
            g.cols() * g.cellPitch() - (g.cellPitch() - g.cellSize()), binder, name);
    }

    /**
     * Track ("slot", one tile high) and knob ("button", one tile wide, 16 px high). Every pixel column
     * of the track picks the value whose knob would sit under the cursor; neighbouring columns with
     * the same value share one click zone, with that value as tooltip. Hit glyphs are 8 px wide, and
     * the last one under the cursor wins, so zones are laid out left to right and each one starts
     * exactly where the previous one ends.
     */
    private void slider(LineBuilder line, Slider s, View view, Binder binder, String name) {
        Frame track = frame("slot");
        Frame knob = frame("button");
        int t = track == null ? 8 : track.tileSize();
        int w = Math.max(2 * t, s.width() / t * t);
        int knobW = knob == null ? 8 : knob.tileSize();
        if (track != null) {
            line.frame(track, s.x(), s.y() + (Slider.HEIGHT - t) / 2, w, t, null, null, null);
        }
        int n = s.positions();
        int span = Math.max(1, w - knobW);
        int pos = s.positionOf(s.value().applyAsDouble(view));
        int kx = s.x() + (n <= 1 ? 0 : Math.round(pos * span / (float) (n - 1)));
        if (knob != null) {
            line.frame(knob, kx, s.y(), knobW, Slider.HEIGHT, s.tint().apply(view), null, null);
        }
        if (s.onChange() == null) {
            return;
        }
        int start = 0;
        int startPos = sliderPosition(0, knobW, span, n);
        for (int col = 1; col <= w; col++) {
            int p = col < w ? sliderPosition(col, knobW, span, n) : -1;
            if (p == startPos) {
                continue;
            }
            double v = s.valueAt(startPos);
            ClickEvent click = binder.bind(name + ":v" + startPos, Redraw.after(c -> s.onChange().accept(c, v)));
            Component tip = s.tooltip() != null ? s.tooltip().apply(view, v)
                : Component.text(de.flyingfinger.glyphwork.dialog.FormValues.format(v));
            for (int xx = start; xx < col; xx += hit.width()) {
                for (int yy = 0; yy < Slider.HEIGHT; yy += hit.height()) {
                    line.glyph(hit, s.x() + xx, s.y() + yy, null, click, tip);
                }
            }
            start = col;
            startPos = p;
        }
    }

    /** The slider position whose knob covers pixel column {@code col} of the track best. */
    static int sliderPosition(int col, int knobW, int span, int positions) {
        if (positions <= 1) {
            return 0;
        }
        float f = (col - knobW / 2f + 0.5f) / span;
        return Math.max(0, Math.min(positions - 1, Math.round(f * (positions - 1))));
    }

    /** Box ("slot", 16 x 16) with a check mark, text to the right; box and text toggle. */
    private void checkbox(LineBuilder line, Checkbox cb, View view, Binder binder, String name) {
        boolean checked = Boolean.TRUE.equals(cb.checked().test(view));
        ClickEvent click = cb.onChange() == null ? null
            : binder.bind(name, Redraw.after(c -> cb.onChange().accept(c, !checked)));
        Component tip = tooltip(cb.tooltip(), view);
        Frame box = frame("slot");
        if (box != null) {
            line.frame(box, cb.x(), cb.y(), Checkbox.SIZE, Checkbox.SIZE, null, click, tip);
        } else {
            hitbox(line, cb.x(), cb.y(), Checkbox.SIZE, Checkbox.SIZE, click, tip);
        }
        if (checked) {
            line.centered("\u2714", cb.x(), Checkbox.SIZE, cb.y() + 4, WHITE, LineBuilder.shadowOf(WHITE));
        }
        String s = cb.text().apply(view);
        if (s != null && !s.isEmpty()) {
            TextColor color = skinText(cb.color().apply(view));
            line.text(s, cb.x() + Checkbox.SIZE + 4, cb.y() + 4, color);
            hitbox(line, cb.x() + Checkbox.SIZE, cb.y(), Math.max(hit.width(), 4 + line.textWidth(s)), Checkbox.SIZE, click, tip);
        }
    }

    /** A button "&lt;  option  &gt;": its left half picks the previous option, the right half the next. */
    private void choice(LineBuilder line, Choice ch, View view, Binder binder, String name) {
        Frame f = frame("button");
        int h = f == null ? ch.height() : Math.max(f.tileSize(), ch.height() / f.tileSize() * f.tileSize());
        boolean active = ch.onChange() != null;
        TextColor tint = ch.tint().apply(view);
        if (f != null) {
            line.frame(f, ch.x(), ch.y(), ch.width(), ch.height(), tint, null, null);
        }
        Component tip = tooltip(ch.tooltip(), view);
        if (active) {
            int half = ch.width() / 2;
            hitbox(line, ch.x(), ch.y(), half, h,
                binder.bind(name + ":prev", Redraw.after(c -> ch.onChange().accept(c, ch.step(c, -1)))), tip);
            hitbox(line, ch.x() + half, ch.y(), ch.width() - half, h,
                binder.bind(name + ":next", Redraw.after(c -> ch.onChange().accept(c, ch.step(c, 1)))), tip);
        }
        int textY = ch.y() + (h - 7) / 2;
        ShadowColor shadow = LineBuilder.shadowOf(WHITE);
        if (ch.options().size() > 1) {
            line.centered("<", ch.x(), 12, textY, WHITE, shadow);
            line.centered(">", ch.x() + ch.width() - 12, 12, textY, WHITE, shadow);
        }
        String s = line.fit(String.valueOf(ch.text().apply(ch.options().get(ch.index(view)))), ch.width() - 26);
        line.centered(s, ch.x() + 12, ch.width() - 24, textY, WHITE, shadow);
    }

    /** "diamond" -> "Dia", "gold_ingot" -> "GI": stands in for an icon that is not drawn. */
    static String shortName(@Nullable String item) {
        if (item == null || item.isBlank()) {
            return "";
        }
        String id = item.contains(":") ? item.substring(item.indexOf(':') + 1) : item;
        String[] parts = id.split("_");
        if (parts.length == 1) {
            String w = parts[0];
            return Character.toUpperCase(w.charAt(0)) + w.substring(1, Math.min(3, w.length()));
        }
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty() && sb.length() < 3) {
                sb.append(Character.toUpperCase(part.charAt(0)));
            }
        }
        return sb.toString();
    }

    private static int pages(int count, int perPage) {
        return Math.max(1, (count + perPage - 1) / perPage);
    }

    private static int pageOf(View view, String id, int count, int perPage) {
        return Math.max(0, Math.min(view.page(id), pages(count, perPage) - 1));
    }

    /** "<  2/5  >" below a list or grid; only drawn when there is more than one page. */
    private void pager(LineBuilder line, String id, int page, int pages, int x, int y, int w, Binder binder, String name) {
        if (pages <= 1) {
            return;
        }
        Frame button = frame("button");
        String key = "glyphwork:page:" + id;
        boolean prev = page > 0;
        boolean next = page < pages - 1;
        if (button != null) {
            line.frame(button, x, y, 16, 16, prev ? Button.GRAY : Button.DISABLED,
                prev ? binder.bind(name + ":prev", c -> { c.set(key, page - 1); c.reopen(); }) : null, null);
            line.frame(button, x + w - 16, y, 16, 16, next ? Button.GRAY : Button.DISABLED,
                next ? binder.bind(name + ":next", c -> { c.set(key, page + 1); c.reopen(); }) : null, null);
        }
        line.centered("<", x, 16, y + 4, prev ? WHITE : DISABLED_TEXT, prev ? LineBuilder.shadowOf(WHITE) : null);
        line.centered(">", x + w - 16, 16, y + 4, next ? WHITE : DISABLED_TEXT, next ? LineBuilder.shadowOf(WHITE) : null);
        line.centered((page + 1) + "/" + pages, x, w, y + 4, skinText(null));
    }
}
