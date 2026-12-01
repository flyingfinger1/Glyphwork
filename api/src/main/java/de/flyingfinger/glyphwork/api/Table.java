package de.flyingfinger.glyphwork.api;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * A table in a sunken frame ("slot"): a header row with the column titles, then one row per item,
 * each column aligned on its own (numbers right). Columns have a width, or share what is left.
 * More items than rows get page buttons below, like a {@link ListView} (since 1.6).
 *
 * @param <T> type of the items
 */
@org.jetbrains.annotations.ApiStatus.Experimental
public final class Table<T> implements Element {

    /** Default color of the header row. */
    public static final TextColor HEADER = TextColor.color(0xFFE070);

    /** One column: title, width in px (0 = share the rest), alignment, text per item. */
    public record Column<T>(String title, int width, Label.Align align, Function<T, String> value) {
    }

    private Predicate<View> visible = v -> true;
    private @Nullable String font;

    private final String id;
    private final int x;
    private final int y;
    private final int width;
    private final int rows;
    private final Function<View, List<T>> items;
    private final List<Column<T>> columns = new ArrayList<>();
    private int rowHeight = 12;
    private boolean header = true;
    private TextColor headerColor = HEADER;
    private Function<T, TextColor> color = t -> TextColor.color(0xFFFFFF);
    private boolean markup;
    private @Nullable Function<T, @Nullable Component> tooltip;
    private @Nullable BiConsumer<Click, T> onClick;
    private BiPredicate<View, T> selectedIf = (v, t) -> false;
    private TextColor selectedTint = TextColor.color(0xFFD25A);
    private String frame = "slot";

    private Table(String id, int x, int y, int width, int rows, Function<View, List<T>> items) {
        this.id = id;
        this.x = x;
        this.y = y;
        this.width = width;
        this.rows = rows;
        this.items = items;
    }

    /**
     * @param id   unique within the scene (state key of the page)
     * @param rows rows of items per page (the header comes on top)
     */
    public static <T> Table<T> of(String id, int x, int y, int width, int rows, Function<View, List<T>> items) {
        return new Table<>(id, x, y, width, rows, items);
    }

    public Table<T> column(String title, Function<T, String> value) {
        return column(title, 0, Label.Align.LEFT, value);
    }

    /** @param width in px; 0 shares the width that the other columns leave */
    public Table<T> column(String title, int width, Label.Align align, Function<T, String> value) {
        columns.add(new Column<>(title, width, align, value));
        return this;
    }

    /** Height of a row (default 12). */
    public Table<T> rowHeight(int rowHeight) {
        this.rowHeight = rowHeight;
        return this;
    }

    /** Whether the header row with the titles is shown (default true). */
    public Table<T> header(boolean header) {
        this.header = header;
        return this;
    }

    public Table<T> headerColor(TextColor color) {
        this.headerColor = color;
        return this;
    }

    public Table<T> color(Function<T, TextColor> color) {
        this.color = color;
        return this;
    }

    /** Whether cell texts are MiniMessage (colors, bold ...). */
    public Table<T> markup(boolean markup) {
        this.markup = markup;
        return this;
    }

    public Table<T> tooltip(Function<T, @Nullable Component> tooltip) {
        this.tooltip = tooltip;
        return this;
    }

    public Table<T> onClick(BiConsumer<Click, T> onClick) {
        this.onClick = onClick;
        return this;
    }

    /** Rows drawn highlighted. */
    public Table<T> selectedIf(BiPredicate<View, T> selected) {
        this.selectedIf = selected;
        return this;
    }

    public Table<T> selectedTint(TextColor tint) {
        this.selectedTint = tint;
        return this;
    }

    public Table<T> frame(String frame) {
        this.frame = frame;
        return this;
    }

    public Table<T> font(@Nullable String font) {
        this.font = font;
        return this;
    }

    public Table<T> visible(Predicate<View> visible) {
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
    public int rows() {
        return rows;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public Function<View, List<T>> items() {
        return items;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public List<Column<T>> columns() {
        return List.copyOf(columns);
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public int rowHeight() {
        return rowHeight;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public boolean header() {
        return header;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public TextColor headerColor() {
        return headerColor;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public Function<T, TextColor> color() {
        return color;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public boolean markup() {
        return markup;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable Function<T, @Nullable Component> tooltip() {
        return tooltip;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable BiConsumer<Click, T> onClick() {
        return onClick;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public boolean isSelected(View view, T item) {
        return selectedIf.test(view, item);
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public TextColor selectedTint() {
        return selectedTint;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public String frame() {
        return frame;
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public @Nullable String font() {
        return font;
    }

    /**
     * Width of each column inside {@code inner} px: fixed widths as given, the others share the
     * rest (at least 8 px each).
     */
    @org.jetbrains.annotations.ApiStatus.Internal
    public int[] widths(int inner) {
        int n = columns.size();
        int[] w = new int[n];
        int fixed = 0;
        int open = 0;
        for (int i = 0; i < n; i++) {
            w[i] = Math.max(0, columns.get(i).width());
            fixed += w[i];
            open += w[i] == 0 ? 1 : 0;
        }
        int rest = Math.max(0, inner - fixed);
        for (int i = 0, k = 0; i < n; i++) {
            if (w[i] == 0) {
                w[i] = Math.max(8, rest / open + (k++ < rest % open ? 1 : 0));
            }
        }
        return w;
    }
}
