package de.flyingfinger.glyphwork.api;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.jspecify.annotations.Nullable;

import java.util.function.Function;
import java.util.function.Predicate;

/**
 * A small colored pill with a short text, e.g. a number on the corner of a button ("3"). It is
 * drawn on top of what was drawn before; empty text or "0" hides it. 9 px high, as wide as its text
 * plus 2 px on each side, with {@code x, y} its top-left corner (since 1.6).
 */
@org.jetbrains.annotations.ApiStatus.Experimental
public final class Badge implements Element {

    /** Height of a badge. */
    public static final int HEIGHT = 9;
    /** Default background (red). */
    public static final TextColor RED = TextColor.color(0xD83A3A);

    private Predicate<View> visible = v -> true;

    private final int x;
    private final int y;
    private final Function<View, String> text;
    private Function<View, TextColor> color = v -> RED;
    private TextColor textColor = TextColor.color(0xFFFFFF);
    private boolean hideZero = true;
    private @Nullable Function<View, @Nullable Component> tooltip;

    private Badge(int x, int y, Function<View, String> text) {
        this.x = x;
        this.y = y;
        this.text = text;
    }

    public static Badge of(int x, int y, Function<View, String> text) {
        return new Badge(x, y, text);
    }

    public static Badge of(int x, int y, String text) {
        return of(x, y, v -> text);
    }

    /** Background color (default {@link #RED}). */
    public Badge color(Function<View, TextColor> color) {
        this.color = color;
        return this;
    }

    public Badge textColor(TextColor color) {
        this.textColor = color;
        return this;
    }

    /** Whether "0" hides the badge (default true). */
    public Badge hideZero(boolean hide) {
        this.hideZero = hide;
        return this;
    }

    public Badge tooltip(Function<View, @Nullable Component> tooltip) {
        this.tooltip = tooltip;
        return this;
    }

    public Badge visible(Predicate<View> visible) {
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
    public Function<View, String> text() {
        return text;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public Function<View, TextColor> color() {
        return color;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public TextColor textColor() {
        return textColor;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public boolean hideZero() {
        return hideZero;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable Function<View, @Nullable Component> tooltip() {
        return tooltip;
    }

    /** The text to show, or null if the badge is hidden for this viewer. */
    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable String shown(View view) {
        String s = text.apply(view);
        if (s == null || s.isBlank()) {
            return null;
        }
        s = s.trim();
        return hideZero && s.equals("0") ? null : s;
    }
}
