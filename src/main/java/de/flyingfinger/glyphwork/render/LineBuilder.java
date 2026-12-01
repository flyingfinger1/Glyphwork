package de.flyingfinger.glyphwork.render;

import de.flyingfinger.glyphwork.font.Glyph;
import de.flyingfinger.glyphwork.font.IconCatalog;
import de.flyingfinger.glyphwork.font.ShiftFonts;
import de.flyingfinger.glyphwork.font.SpaceFont;
import de.flyingfinger.glyphwork.font.TextFont;
import de.flyingfinger.glyphwork.font.VanillaText;
import de.flyingfinger.glyphwork.theme.Autotile;
import de.flyingfinger.glyphwork.theme.Frame;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEventSource;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Builds the GUI as text lines. Glyphs from sheets (frames) go on the first line in paint order
 * (later = on top), positioned with space glyphs (x) and the {@code y<N>} fonts. Text goes on the
 * text line it falls into, with the {@code t<S>} fonts for the remainder, so it is always drawn
 * after (on top of) all frames. Every non-empty line ends at the same x, so the client's
 * per-line centering keeps them aligned. Consecutive glyphs with the same style are merged.
 *
 * <p>Clicks: in 26.3 the client hit-tests every glyph against its drawn box (bitmap) or its
 * line box (space), and the LAST glyph under the cursor that has a click event wins. So a
 * clickable glyph is clickable exactly where it is drawn, and glyphs without events never
 * block clicks on glyphs below them.
 */
public final class LineBuilder {

    private TextFont text;
    private final int maxHeight;
    private final TreeMap<Integer, Line> lines = new TreeMap<>();

    /** @param maxHeight number of {@code y<N>} fonts in the pack; frames below are clipped */
    public LineBuilder(TextFont text, int maxHeight) {
        this.text = text;
        this.maxHeight = maxHeight;
        lines.put(0, new Line());
    }

    /** From now on text is drawn and measured in {@code font}; returns the one used before. */
    public TextFont font(TextFont font) {
        TextFont before = text;
        text = font;
        return before;
    }

    public TextFont font() {
        return text;
    }

    /** Marker of {@link #place}: not drawn. */
    private static final int SKIP = Integer.MIN_VALUE;
    // a window (scroll pane): things are moved by shift and drawn only when completely inside
    private int clipTop = Integer.MIN_VALUE;
    private int clipBottom = Integer.MAX_VALUE;
    private int shift;
    private int extent = Integer.MIN_VALUE;
    // moves everything below a folded section up; windows (scroll panes) move along with it
    private int moved;

    /** Moves everything drawn from now on by {@code dy} px more (folded sections); returns this. */
    public LineBuilder move(int dy) {
        moved += dy;
        return this;
    }

    /**
     * From now on moves everything by {@code shift} px and draws only what lies completely in
     * [top, bottom); {@code top == bottom} draws nothing and only measures. Ends with {@link #endWindow}.
     */
    public void window(int top, int bottom, int shift) {
        clipTop = top;
        clipBottom = bottom;
        this.shift = shift;
        extent = Integer.MIN_VALUE;
    }

    /** Ends the window; returns the lowest bottom edge placed in it (unmoved), or MIN_VALUE if nothing. */
    public int endWindow() {
        int e = extent;
        clipTop = Integer.MIN_VALUE;
        clipBottom = Integer.MAX_VALUE;
        shift = 0;
        extent = Integer.MIN_VALUE;
        return e;
    }

    /** y moved by the window, or SKIP when the h px high thing is not completely inside it. */
    private int place(int y, int h) {
        extent = Math.max(extent, y + h);
        int yy = y + shift;
        return yy >= clipTop && yy + h <= clipBottom ? yy + moved : SKIP;
    }

    private Line line(int index) {
        return lines.computeIfAbsent(index, i -> new Line());
    }

    /** Draws one sheet glyph with its top-left pixel at (x, y) on the first line. */
    public LineBuilder glyph(Glyph g, int x, int y, @Nullable TextColor tint, @Nullable ClickEvent click, @Nullable HoverEventSource<?> hover) {
        y = place(y, g.height());
        if (y == SKIP || y < 0 || y >= maxHeight) {
            return this; // no font for this row
        }
        // a text tooltip follows the element's font (frames and hitboxes are drawn in it)
        net.kyori.adventure.key.Key tipFont = text.tooltipFont();
        if (tipFont != null && hover instanceof net.kyori.adventure.text.Component tip && tip.font() == null) {
            hover = tip.font(tipFont);
        }
        line(0).draw(String.valueOf(g.codepoint()), g.advance(), x, ShiftFonts.sprite(y),
            tint == null ? NamedTextColor.WHITE : tint, click, hover);
        return this;
    }

    /**
     * Draws an autotiled frame. {@code cells[row][col]} marks the occupied tiles (any shape);
     * neighbours pick the right corner/edge/fill tile. The tint multiplies the texture colors.
     */
    public LineBuilder frame(Frame frame, int x, int y, boolean[][] cells, @Nullable TextColor tint,
                             @Nullable ClickEvent click, @Nullable HoverEventSource<?> hover) {
        int t = frame.tileSize();
        for (int r = 0; r < cells.length; r++) {
            for (int c = 0; c < cells[r].length; c++) {
                if (cells[r][c]) {
                    glyph(frame.tile(Autotile.mask(cells, c, r)), x + c * t, y + r * t, tint, click, hover);
                }
            }
        }
        return this;
    }

    /** Rectangular frame of {@code w x h} pixels (rounded down to whole tiles, at least one). */
    public LineBuilder frame(Frame frame, int x, int y, int w, int h, @Nullable TextColor tint,
                             @Nullable ClickEvent click, @Nullable HoverEventSource<?> hover) {
        int t = frame.tileSize();
        return frame(frame, x, y, cells(Math.max(1, w / t), Math.max(1, h / t)), tint, click, hover);
    }

    /** Cell mask from rows like {@code "##.."} ('#' = tile). */
    public static boolean[][] cells(String... rows) {
        boolean[][] c = new boolean[rows.length][];
        for (int r = 0; r < rows.length; r++) {
            c[r] = new boolean[rows[r].length()];
            for (int i = 0; i < rows[r].length(); i++) {
                c[r][i] = rows[r].charAt(i) == '#';
            }
        }
        return c;
    }

    public static boolean[][] cells(int cols, int rows) {
        boolean[][] c = new boolean[rows][cols];
        for (boolean[] row : c) {
            java.util.Arrays.fill(row, true);
        }
        return c;
    }

    /** Text with its top-left glyph pixel at (x, y). */
    public LineBuilder text(String s, int x, int y, TextColor color) {
        return text(s, x, y, color, null);
    }

    /** Text with a drop shadow (1 px right and down, drawn by the client with the glyphs). */
    public LineBuilder text(String s, int x, int y, TextColor color, @Nullable ShadowColor shadow) {
        if (s.isEmpty()) {
            return this;
        }
        y = place(y, text.height());
        if (y == SKIP || y < 0) {
            return this;
        }
        int index = y / ShiftFonts.LINE;
        String one = oneLine(s);
        line(index).draw(one.replace(' ', VanillaText.NB_SPACE), text.width(one), x,
            text.key(y - index * ShiftFonts.LINE), color, null, null, shadow);
        return this;
    }

    /**
     * One piece of formatted text: bold and italic are drawn by the client (bold is 1 px wider per
     * character, see {@link RichText#width}). Underline and strikethrough are not drawn here.
     */
    public LineBuilder text(String s, int x, int y, TextColor color, @Nullable ShadowColor shadow, boolean bold, boolean italic) {
        if (s.isEmpty()) {
            return this;
        }
        y = place(y, text.height());
        if (y == SKIP || y < 0) {
            return this;
        }
        int index = y / ShiftFonts.LINE;
        String one = oneLine(s);
        int w = text.width(one) + (bold ? one.codePointCount(0, one.length()) : 0);
        line(index).draw(one.replace(' ', VanillaText.NB_SPACE), w, x,
            text.key(y - index * ShiftFonts.LINE), color, null, null, shadow, bold, italic);
        return this;
    }

    /**
     * A line break inside the message would start a real new text line and move everything after
     * it (web data, chat messages): control characters become spaces.
     */
    static String oneLine(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isISOControl(s.charAt(i))) {
                StringBuilder b = new StringBuilder(s.length());
                for (int j = 0; j < s.length(); j++) {
                    char c = s.charAt(j);
                    b.append(Character.isISOControl(c) ? ' ' : c);
                }
                return b.toString();
            }
        }
        return s;
    }

    /**
     * A 16 x 16 item icon with its top-left pixel at (x, y), drawn on the text line it falls into
     * (above all frames). Layers are drawn on top of each other; {@code tint} replaces the tint of
     * tinted layers (e.g. a dyed leather color).
     */
    public LineBuilder icon(List<IconCatalog.Layer> layers, int x, int y, @Nullable TextColor tint) {
        y = place(y, IconCatalog.SIZE);
        if (y == SKIP || y < 0) {
            return this;
        }
        int index = y / ShiftFonts.LINE;
        Line line = line(index);
        for (IconCatalog.Layer l : layers) {
            TextColor c = l.tint() == null ? NamedTextColor.WHITE : tint != null ? tint : l.tint();
            line.draw(String.valueOf(l.texture().codepoint()), l.texture().advance(), x + l.texture().dx(),
                ShiftFonts.icon(y - index * ShiftFonts.LINE, l.texture().group()), c, null, null);
        }
        return this;
    }

    /**
     * One of the server's pictures with its top-left pixel at (x, y): every tile goes on the text
     * line it falls into (above all frames), in the picture font for its offset.
     */
    public LineBuilder image(de.flyingfinger.glyphwork.font.ImageCatalog.Picture picture, int x, int y, @Nullable TextColor tint) {
        for (de.flyingfinger.glyphwork.font.ImageCatalog.Tile t : picture.tiles()) {
            int ty = place(y + t.dy(), t.cellHeight());
            if (ty == SKIP || ty < 0) {
                continue;
            }
            int index = ty / ShiftFonts.LINE;
            line(index).draw(String.valueOf(t.codepoint()), t.advance(), x + t.dx(),
                de.flyingfinger.glyphwork.font.ImageCatalog.font(ty - index * ShiftFonts.LINE),
                tint == null ? NamedTextColor.WHITE : tint, null, null);
        }
        return this;
    }

    /** Size of a player head glyph: the client draws it as 8 x 8 px, it cannot be scaled. */
    public static final int HEAD = 8;

    /**
     * A player's head (8 x 8 px, face and hat) with its left edge at {@code x}, as close as possible
     * to {@code top}. The client draws it in its own font, so the Glyphwork fonts cannot move it up
     * or down: it can only sit on a text line, with its top at 9 * line - 1. Returns the top it got
     * (at most 4 px from the one asked for).
     */
    public int head(Component head, int x, int top) {
        int index = Math.max(1, Math.round((top + shift + moved + 1) / (float) ShiftFonts.LINE));
        int got = index * ShiftFonts.LINE - 1;
        extent = Math.max(extent, got - shift - moved + HEAD);
        if (got - moved >= clipTop && got - moved + HEAD <= clipBottom) {
            line(index).drawComponent(head, HEAD, x);
        }
        return got - shift - moved;
    }

    /** Text horizontally centered in [x, x + w). */
    public LineBuilder centered(String s, int x, int w, int y, TextColor color) {
        return centered(s, x, w, y, color, null);
    }

    public LineBuilder centered(String s, int x, int w, int y, TextColor color, @Nullable ShadowColor shadow) {
        return text(s, x + (w - visibleWidth(s)) / 2, y, color, shadow);
    }

    /** The vanilla text shadow of a color: a quarter of its brightness, opaque. */
    public static ShadowColor shadowOf(TextColor color) {
        int rgb = (color.value() & 0xFCFCFC) >> 2;
        return ShadowColor.shadowColor(0xFF000000 | rgb);
    }

    /** Width of the drawn pixels (the advance minus the trailing 1 px gap). */
    public int visibleWidth(String s) {
        return Math.max(0, text.width(s) - 1);
    }

    public int textWidth(String s) {
        return text.width(s);
    }

    /** Cuts {@code s} to fit into {@code maxWidth} pixels, adding "..." when shortened. */
    public String fit(String s, int maxWidth) {
        s = oneLine(s);
        if (text.width(s) - 1 <= maxWidth) {
            return s;
        }
        String dots = "...";
        int budget = maxWidth - text.width(dots);
        StringBuilder out = new StringBuilder();
        int w = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            int cw = text.width(new String(Character.toChars(cp)));
            if (w + cw > budget) {
                break;
            }
            out.appendCodePoint(cp);
            w += cw;
            i += Character.charCount(cp);
        }
        return out.toString().stripTrailing() + dots;
    }

    /** Widest line in pixels. */
    public int width() {
        return lines.values().stream().mapToInt(l -> l.maxCursor).max().orElse(0);
    }

    /**
     * The finished message: all lines, each ending at the same x, plus enough empty lines that the
     * text widget (and thus its click area) covers {@code height} pixels.
     */
    public Component build(int height) {
        int w = width();
        int last = Math.max(lines.lastKey(), Math.max(1, (height + 8) / ShiftFonts.LINE) - 1);
        TextComponent.Builder root = Component.text()
            .color(NamedTextColor.WHITE)
            .shadowColor(ShadowColor.none())
            .decoration(TextDecoration.ITALIC, false)
            .decoration(TextDecoration.BOLD, false);
        for (int i = 0; i <= last; i++) {
            if (i > 0) {
                root.append(Component.newline());
            }
            Line line = lines.get(i);
            if (line != null && line.used) {
                line.moveTo(w);
                root.append(line.build());
            }
        }
        return root.build();
    }

    /** One text line: cursor, merged segments. */
    private static final class Line {
        private final TextComponent.Builder out = Component.text();
        private final StringBuilder seg = new StringBuilder();
        private @Nullable Key segFont;
        private @Nullable TextColor segColor;
        private @Nullable ClickEvent segClick;
        private @Nullable HoverEventSource<?> segHover;
        private @Nullable ShadowColor segShadow;
        private boolean segBold;
        private boolean segItalic;
        private int cursor;
        private int maxCursor;
        private boolean used;

        void draw(String chars, int advance, int x, Key font, @Nullable TextColor color,
                  @Nullable ClickEvent click, @Nullable HoverEventSource<?> hover) {
            draw(chars, advance, x, font, color, click, hover, null);
        }

        void draw(String chars, int advance, int x, Key font, @Nullable TextColor color,
                  @Nullable ClickEvent click, @Nullable HoverEventSource<?> hover, @Nullable ShadowColor shadow) {
            draw(chars, advance, x, font, color, click, hover, shadow, false, false);
        }

        void draw(String chars, int advance, int x, Key font, @Nullable TextColor color,
                  @Nullable ClickEvent click, @Nullable HoverEventSource<?> hover, @Nullable ShadowColor shadow,
                  boolean bold, boolean italic) {
            used = true;
            moveTo(x);
            if (seg.isEmpty() || !font.equals(segFont) || !Objects.equals(color, segColor)
                || !Objects.equals(click, segClick) || !Objects.equals(hover, segHover)
                || !Objects.equals(shadow, segShadow) || bold != segBold || italic != segItalic) {
                flush();
                segFont = font;
                segColor = color;
                segClick = click;
                segHover = hover;
                segShadow = shadow;
                segBold = bold;
                segItalic = italic;
            }
            seg.append(chars);
            cursor += advance;
            maxCursor = Math.max(maxCursor, cursor);
        }

        /** A finished component (e.g. a player head) that brings its own font. */
        void drawComponent(Component c, int advance, int x) {
            used = true;
            moveTo(x);
            flush();
            out.append(c);
            cursor += advance;
            maxCursor = Math.max(maxCursor, cursor);
        }

        void moveTo(int x) {
            int dx = x - cursor;
            if (dx == 0) {
                return;
            }
            // Spaces exist in every shifted font. A positive space inherits the segment's events
            // and would be clickable on its line, so only negative moves join an interactive segment.
            // a shadowed segment would draw the shadow of a space too (nothing), but keep it simple
            // never inside bold text: the client would make the moving space 1 px wider too
            if (!seg.isEmpty() && ShiftFonts.isShiftFont(segFont) && segShadow == null && !segBold && !segItalic
                && (dx < 0 || (segClick == null && segHover == null))) {
                seg.append(SpaceFont.of(dx));
            } else {
                flush();
                out.append(Component.text(SpaceFont.of(dx)).font(SpaceFont.KEY));
            }
            cursor = x;
        }

        void flush() {
            if (seg.isEmpty()) {
                return;
            }
            Component c = Component.text(seg.toString()).font(segFont).color(segColor).clickEvent(segClick).hoverEvent(segHover);
            if (segBold) {
                c = c.decoration(TextDecoration.BOLD, true);
            }
            if (segItalic) {
                c = c.decoration(TextDecoration.ITALIC, true);
            }
            out.append(segShadow == null ? c : c.shadowColor(segShadow));
            seg.setLength(0);
            segFont = null;
            segShadow = null;
            segBold = false;
            segItalic = false;
        }

        Component build() {
            flush();
            return out.build();
        }
    }
}
