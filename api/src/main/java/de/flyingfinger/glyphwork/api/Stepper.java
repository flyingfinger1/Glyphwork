package de.flyingfinger.glyphwork.api;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.jspecify.annotations.Nullable;

import java.util.function.BiConsumer;
import java.util.function.DoubleFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * A number with a "−" button on the left and a "+" button on the right ("− 5 +"). Each click moves
 * the value one step, within min and max; at a limit its button is grayed out. After
 * {@link #onChange} the scene is drawn again (since 1.6).
 */
@org.jetbrains.annotations.ApiStatus.Experimental
public final class Stepper implements Element {

    /** Height of a stepper (its buttons). */
    public static final int HEIGHT = 16;

    private Predicate<View> visible = v -> true;
    private @Nullable String font;

    private final int x;
    private final int y;
    private final int width;
    private final double min;
    private final double max;
    private final double step;
    private ToDoubleFunction<View> value;
    private @Nullable BiConsumer<Click, Double> onChange;
    private @Nullable DoubleFunction<String> text;
    private TextColor tint = Button.GRAY;
    private @Nullable Function<View, @Nullable Component> tooltip;

    private Stepper(int x, int y, int width, double min, double max, double step) {
        if (!(max >= min) || !(step > 0)) {
            throw new IllegalArgumentException("stepper needs min <= max and step > 0");
        }
        this.x = x;
        this.y = y;
        this.width = width;
        this.min = min;
        this.max = max;
        this.step = step;
        this.value = v -> min;
    }

    public static Stepper of(int x, int y, int width, double min, double max, double step) {
        return new Stepper(x, y, width, min, max, step);
    }

    public Stepper value(ToDoubleFunction<View> value) {
        this.value = value;
        return this;
    }

    /** Called with the new value (already within min and max). */
    public Stepper onChange(BiConsumer<Click, Double> onChange) {
        this.onChange = onChange;
        return this;
    }

    /** What is shown for a value (default: the number, like "2.5"). */
    public Stepper text(DoubleFunction<String> text) {
        this.text = text;
        return this;
    }

    /** Color of the buttons. */
    public Stepper tint(TextColor tint) {
        this.tint = tint;
        return this;
    }

    public Stepper tooltip(Function<View, @Nullable Component> tooltip) {
        this.tooltip = tooltip;
        return this;
    }

    public Stepper font(@Nullable String font) {
        this.font = font;
        return this;
    }

    public Stepper visible(Predicate<View> visible) {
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
    public double min() {
        return min;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public double max() {
        return max;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public double step() {
        return step;
    }

    /** The current value, within min and max. */
    @org.jetbrains.annotations.ApiStatus.Internal
    public double current(View view) {
        double v = value.applyAsDouble(view);
        return Double.isNaN(v) ? min : Math.max(min, Math.min(max, v));
    }

    /** One step down or up from the current value, within min and max (rounded to the step grid). */
    @org.jetbrains.annotations.ApiStatus.Internal
    public double stepped(View view, int dir) {
        double v = current(view) + dir * step;
        double snapped = min + Math.round((v - min) / step) * step;
        return Math.max(min, Math.min(max, snapped));
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable BiConsumer<Click, Double> onChange() {
        return onChange;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable DoubleFunction<String> text() {
        return text;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public TextColor tint() {
        return tint;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable Function<View, @Nullable Component> tooltip() {
        return tooltip;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable String font() {
        return font;
    }
}
