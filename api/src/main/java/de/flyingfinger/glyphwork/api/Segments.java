package de.flyingfinger.glyphwork.api;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * A row of buttons of which one is picked, all options in view ("Easy | Normal | Hard"); the picked
 * one is drawn in {@link #selectedTint}. A click on another option calls {@link #onChange}, then
 * the scene is drawn again (since 1.6).
 */
@org.jetbrains.annotations.ApiStatus.Experimental
public final class Segments implements Element {

    /** Default color of the picked option. */
    public static final TextColor SELECTED = TextColor.color(0x6CC34A);

    private Predicate<View> visible = v -> true;
    private @Nullable String font;

    private final int x;
    private final int y;
    private final int width;
    private int height = 16;
    private final List<String> options;
    private Function<String, String> text = s -> s;
    private Function<View, @Nullable String> selected;
    private @Nullable BiConsumer<Click, String> onChange;
    private Function<View, TextColor> tint = v -> Button.GRAY;
    private TextColor selectedTint = SELECTED;
    private @Nullable Function<String, @Nullable Component> tooltip;

    private Segments(int x, int y, int width, List<String> options) {
        if (options.isEmpty()) {
            throw new IllegalArgumentException("segments need at least one option");
        }
        this.x = x;
        this.y = y;
        this.width = width;
        this.options = List.copyOf(options);
        this.selected = v -> this.options.getFirst();
    }

    /** @param options ids of the options, left to right; {@link #text} turns them into what is shown */
    public static Segments of(int x, int y, int width, List<String> options) {
        return new Segments(x, y, width, options);
    }

    public static Segments of(int x, int y, int width, String... options) {
        return of(x, y, width, List.of(options));
    }

    public Segments height(int height) {
        this.height = height;
        return this;
    }

    public Segments text(Function<String, String> text) {
        this.text = text;
        return this;
    }

    /** The picked option (an unknown id picks the first). */
    public Segments selected(Function<View, @Nullable String> selected) {
        this.selected = selected;
        return this;
    }

    public Segments onChange(BiConsumer<Click, String> onChange) {
        this.onChange = onChange;
        return this;
    }

    /** Color of the options that are not picked. */
    public Segments tint(Function<View, TextColor> tint) {
        this.tint = tint;
        return this;
    }

    public Segments selectedTint(TextColor tint) {
        this.selectedTint = tint;
        return this;
    }

    /** A tooltip per option. */
    public Segments tooltip(Function<String, @Nullable Component> tooltip) {
        this.tooltip = tooltip;
        return this;
    }

    public Segments font(@Nullable String font) {
        this.font = font;
        return this;
    }

    public Segments visible(Predicate<View> visible) {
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

    @org.jetbrains.annotations.ApiStatus.Internal
    public int width() {
        return width;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public int height() {
        return height;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public List<String> options() {
        return options;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public Function<String, String> text() {
        return text;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public Function<View, @Nullable String> selected() {
        return selected;
    }

    /** The picked option for this viewer (the first one if none or an unknown id is set). */
    @org.jetbrains.annotations.ApiStatus.Internal
    public String picked(View view) {
        String s = selected.apply(view);
        return s != null && options.contains(s) ? s : options.getFirst();
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable BiConsumer<Click, String> onChange() {
        return onChange;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public Function<View, TextColor> tint() {
        return tint;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public TextColor selectedTint() {
        return selectedTint;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable Function<String, @Nullable Component> tooltip() {
        return tooltip;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable String font() {
        return font;
    }
}
