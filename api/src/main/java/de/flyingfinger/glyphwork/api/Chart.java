package de.flyingfinger.glyphwork.api;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * A column chart: one column per value, growing from the bottom of a frame ("slot" by default),
 * pixel exact. The tallest column is {@link #max} (default: the largest value). Optional labels
 * below the frame, one per column; hovering a column shows its tooltip (default "label: value")
 * (since 1.6).
 */
@org.jetbrains.annotations.ApiStatus.Experimental
public final class Chart implements Element {

    private Predicate<View> visible = v -> true;

    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private Function<View, List<Double>> values = v -> List.of();
    private Function<View, List<String>> labels = v -> List.of();
    private @Nullable Function<View, Double> max;
    private BiFunction<View, Double, TextColor> fill = (v, share) -> Bar.GREEN;
    private String frame = "slot";
    private @Nullable BiFunction<View, Integer, @Nullable Component> tooltip;
    private int gap = 1;

    private Chart(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    /** @param height of the frame (labels go below it) */
    public static Chart of(int x, int y, int width, int height) {
        return new Chart(x, y, width, height);
    }

    public Chart values(Function<View, List<Double>> values) {
        this.values = values;
        return this;
    }

    /** Text below each column (short: the columns are narrow). */
    public Chart labels(Function<View, List<String>> labels) {
        this.labels = labels;
        return this;
    }

    /** The value of a full column (default: the largest value). */
    public Chart max(Function<View, Double> max) {
        this.max = max;
        return this;
    }

    /** Color of a column by its share of max (0..1). */
    public Chart fill(BiFunction<View, Double, TextColor> fill) {
        this.fill = fill;
        return this;
    }

    public Chart fill(TextColor color) {
        this.fill = (v, share) -> color;
        return this;
    }

    public Chart frame(String frame) {
        this.frame = frame;
        return this;
    }

    /** Pixels between columns (default 1). */
    public Chart gap(int gap) {
        this.gap = Math.max(0, gap);
        return this;
    }

    /** Tooltip of the column with this index. */
    public Chart tooltip(BiFunction<View, Integer, @Nullable Component> tooltip) {
        this.tooltip = tooltip;
        return this;
    }

    public Chart visible(Predicate<View> visible) {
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
    public Function<View, List<Double>> values() {
        return values;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public Function<View, List<String>> labels() {
        return labels;
    }

    /** The value of a full column for these values. */
    @org.jetbrains.annotations.ApiStatus.Internal
    public double maxOf(View view, List<Double> vals) {
        if (max != null) {
            Double m = max.apply(view);
            if (m != null && m > 0) {
                return m;
            }
        }
        double m = 0;
        for (Double d : vals) {
            if (d != null && d > m) {
                m = d;
            }
        }
        return m;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public BiFunction<View, Double, TextColor> fill() {
        return fill;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public String frame() {
        return frame;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public int gap() {
        return gap;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable BiFunction<View, Integer, @Nullable Component> tooltip() {
        return tooltip;
    }
}
