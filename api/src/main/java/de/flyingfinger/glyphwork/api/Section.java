package de.flyingfinger.glyphwork.api;

import net.kyori.adventure.text.format.TextColor;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * A section that folds: a title bar ("▼ Title") and below it an area with elements. A click on the
 * title bar opens or closes it; closed, only the title bar is left and every element further down
 * in its column (same list of elements, y at or below the section's bottom edge, overlapping it
 * horizontally) moves up by the height of the area, so sections can be stacked; other columns stay. Sections of one {@link #group} form an accordion: opening
 * one closes the others. The elements use scene coordinates; the area starts {@link #HEADER} px
 * below {@code y}. Without {@link #open(Predicate)} the state is kept per viewer in the scene state.
 *
 * @since 1.6
 */
@org.jetbrains.annotations.ApiStatus.Experimental
public final class Section implements Element {

    /** Height of the title bar. */
    public static final int HEADER = 16;

    private Predicate<View> visible = v -> true;
    private @Nullable String font;

    private final String id;
    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private final List<Element> elements;
    private Function<View, String> title = v -> "";
    private @Nullable String group;
    private boolean startOpen;
    private @Nullable Predicate<View> open;
    private @Nullable BiConsumer<Click, Boolean> onToggle;
    private String frame = "panel";
    private TextColor tint = Button.GRAY;

    private Section(String id, int x, int y, int width, int height, List<Element> elements) {
        this.id = id;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.elements = List.copyOf(elements);
    }

    /**
     * @param id     unique within the scene (state key)
     * @param height open, title bar included
     */
    public static Section of(String id, int x, int y, int width, int height, List<Element> elements) {
        return new Section(id, x, y, width, height, elements);
    }

    public static Section of(String id, int x, int y, int width, int height, Element... elements) {
        return of(id, x, y, width, height, List.of(elements));
    }

    public Section title(String title) {
        this.title = v -> title;
        return this;
    }

    public Section title(Function<View, String> title) {
        this.title = title;
        return this;
    }

    /** Sections with the same group: at most one of them is open (an accordion). */
    public Section group(@Nullable String group) {
        this.group = group;
        return this;
    }

    /** Open before the viewer clicked it (default closed). */
    public Section startOpen(boolean open) {
        this.startOpen = open;
        return this;
    }

    /** Whether it is open, from your own state (then {@link #onToggle} keeps that state). */
    public Section open(Predicate<View> open) {
        this.open = open;
        return this;
    }

    /** Called with the new state after a click on the title bar (the scene is drawn again). */
    public Section onToggle(BiConsumer<Click, Boolean> onToggle) {
        this.onToggle = onToggle;
        return this;
    }

    /** Frame of the area below the title bar (default "panel", "none" for none). */
    public Section frame(String frame) {
        this.frame = frame;
        return this;
    }

    /** Color of the title bar (multiplies the button frame; default {@link Button#GRAY}). */
    public Section tint(TextColor tint) {
        this.tint = tint;
        return this;
    }

    /** Draws the title; elements in the section use it too unless they set their own. */
    public Section font(@Nullable String font) {
        this.font = font;
        return this;
    }

    public Section visible(Predicate<View> visible) {
        this.visible = visible;
        return this;
    }

    @Override
    public Predicate<View> visible() {
        return visible;
    }

    @Override
    public int x() {
        return x;
    }

    @Override
    public int y() {
        return y;
    }

    public String id() {
        return id;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public int width() {
        return width;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public int height() {
        return height;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public List<Element> elements() {
        return elements;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public Function<View, String> title() {
        return title;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable String group() {
        return group;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public String frame() {
        return frame;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public TextColor tint() {
        return tint;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable String font() {
        return font;
    }

    /** Height of the area that folds away. */
    @org.jetbrains.annotations.ApiStatus.Internal
    public int body() {
        return Math.max(0, height - HEADER);
    }

    /** Whether the section is open for this viewer. */
    @org.jetbrains.annotations.ApiStatus.Internal
    public boolean isOpen(View view) {
        if (open != null) {
            return Boolean.TRUE.equals(open.test(view));
        }
        if (group != null) {
            String g = view.get("glyphwork:group:" + group, (String) null);
            return g == null ? startOpen : g.equals(id);
        }
        return Boolean.TRUE.equals(view.get("glyphwork:section:" + id, startOpen));
    }

    /** Opens a closed section and closes an open one (in a group: closes the others). */
    @org.jetbrains.annotations.ApiStatus.Internal
    public void toggle(Click c) {
        boolean now = !isOpen(c);
        if (onToggle != null) {
            onToggle.accept(c, now);
        }
        if (open == null) {
            if (group != null) {
                c.set("glyphwork:group:" + group, now ? id : "");
            } else {
                c.set("glyphwork:section:" + id, now);
            }
        }
    }
}
