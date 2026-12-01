package de.flyingfinger.glyphwork;

import de.flyingfinger.glyphwork.api.Badge;
import de.flyingfinger.glyphwork.api.Chart;
import de.flyingfinger.glyphwork.api.Click;
import de.flyingfinger.glyphwork.api.Scene;
import de.flyingfinger.glyphwork.api.Section;
import de.flyingfinger.glyphwork.api.Segments;
import de.flyingfinger.glyphwork.api.Stepper;
import de.flyingfinger.glyphwork.api.View;
import de.flyingfinger.glyphwork.font.GlyphAllocator;
import de.flyingfinger.glyphwork.font.Sheet;
import de.flyingfinger.glyphwork.font.VanillaText;
import de.flyingfinger.glyphwork.menu.MenuException;
import de.flyingfinger.glyphwork.menu.Menus;
import de.flyingfinger.glyphwork.render.FallbackRenderer;
import de.flyingfinger.glyphwork.render.LineBuilder;
import de.flyingfinger.glyphwork.render.SceneRenderer;
import de.flyingfinger.glyphwork.theme.Theme;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Elements of 1.6: sections (and accordions), segments, stepper, table, badge, chart. */
class NewElementsTest {

    private final VanillaText text = VanillaText.load();
    private final GlyphAllocator alloc = new GlyphAllocator();
    private final Theme theme = Theme.builtin(alloc);
    private final Sheet hit = Sheet.invisible(alloc);
    private final SceneRenderer renderer = new SceneRenderer(text, theme, hit.glyph(), 256, Logger.getLogger("test"));

    /** Keeps state like a viewer; player() is null. */
    private static final class TestClick implements Click {
        final Scene scene;
        final Map<String, Object> state = new HashMap<>();

        TestClick(Scene scene) {
            this.scene = scene;
        }

        @Override public Player player() { return null; }
        @Override public Scene scene() { return scene; }
        @Override @SuppressWarnings("unchecked") public <T> T get(String key, T fallback) { return (T) state.getOrDefault(key, fallback); }
        @Override public void set(String key, Object value) { state.put(key, value); }
        @Override public void reopen() { }
        @Override public void open(Scene next) { }
        @Override public void back() { }
        @Override public void close() { }
        @Override public void prompt(Component title, String initial, Consumer<String> onSubmit) { }
    }

    private Layout layout(Scene scene, View view) {
        LineBuilder line = renderer.render(scene, view, (name, action) -> ClickEvent.runCommand(name));
        List<Sheet> sheets = new ArrayList<>(theme.sheets());
        sheets.add(hit);
        return new Layout(line.build(scene.height()), sheets, text);
    }

    private static Scene parse(String... lines) throws MenuException {
        return new Menus().parse("t", String.join("\n", lines) + "\n").scene();
    }

    @SuppressWarnings("unchecked")
    private static <E> E first(Scene s, Class<E> type) {
        return (E) s.elements().stream().filter(type::isInstance).findFirst().orElseThrow();
    }

    @Test
    void closedSectionMovesWhatIsBelowUp() throws Exception {
        Scene s = parse("background: none", "height: 140", "elements:",
            "  - type: section", "    id: info", "    x: 0", "    y: 10", "    width: 160", "    height: 60", "    title: Info",
            "    elements: [{type: button, x: 4, y: 4, width: 64, text: In, actions: [close]}]",
            "  - {type: button, x: 0, y: 80, width: 64, text: Below, actions: [close]}",
            "  - {type: button, x: 100, y: 40, width: 32, text: Beside, actions: [close]}",
            "  - {type: button, x: 170, y: 90, width: 48, text: Right, actions: [close]}");
        TestClick v = new TestClick(s);
        Layout closed = layout(s, v);
        assertEquals("menu:t#0:toggle", closed.hit(20, 14));
        // the folded area (44 px) is gone: the button below sits at y = 36
        assertEquals("menu:t#1", closed.hit(20, 40));
        assertNull(closed.hit(20, 84));
        // elements beside the section (above its bottom edge) stay where they are
        assertEquals("menu:t#2", closed.hit(110, 44));
        // a column to the right of the section stays too, even further down
        assertEquals("menu:t#3", closed.hit(180, 94));
        assertNull(closed.hit(180, 54));

        first(s, Section.class).toggle(v);
        Layout open = layout(s, v);
        assertEquals("menu:t#0/0", open.hit(20, 34));
        assertEquals("menu:t#1", open.hit(20, 84));
    }

    @Test
    void sectionsOfAGroupFormAnAccordion() throws Exception {
        Scene s = parse("background: none", "elements:",
            "  - {type: section, id: a, group: faq, open: true, x: 0, y: 0, width: 128, height: 40, title: A, elements: []}",
            "  - {type: section, id: b, group: faq, x: 0, y: 40, width: 128, height: 40, title: B, elements: []}");
        Section a = (Section) s.elements().get(0);
        Section b = (Section) s.elements().get(1);
        TestClick v = new TestClick(s);
        assertTrue(a.isOpen(v));
        assertFalse(b.isOpen(v));
        b.toggle(v);
        assertFalse(a.isOpen(v));
        assertTrue(b.isOpen(v));
        b.toggle(v);
        assertFalse(a.isOpen(v));
        assertFalse(b.isOpen(v));
        // a open (both titles stacked: b's title bar moves up to y = 16 while a is closed)
        Layout l = layout(s, v);
        assertEquals("menu:t#1:toggle", l.hit(20, 20));
    }

    @Test
    void accordionWithAVariable() throws Exception {
        Scene s = parse("background: none", "variables: {open: b}", "elements:",
            "  - {type: section, id: a, group: faq, var: open, x: 0, y: 0, width: 128, height: 40, title: A, elements: []}",
            "  - {type: section, id: b, group: faq, var: open, x: 0, y: 40, width: 128, height: 40, title: B, elements: []}");
        Section a = (Section) s.elements().get(0);
        Section b = (Section) s.elements().get(1);
        TestClick v = new TestClick(s);
        assertFalse(a.isOpen(v));
        assertTrue(b.isOpen(v));
        a.toggle(v);
        assertTrue(a.isOpen(v));
        assertFalse(b.isOpen(v));
    }

    @Test
    void segmentsPickOneAndStartWithTheFirst() throws Exception {
        Scene s = parse("background: none", "elements:",
            "  - {type: segments, x: 0, y: 0, width: 96, var: mode, options: {easy: Easy, normal: Normal, hard: Hard}}");
        Segments sg = first(s, Segments.class);
        TestClick v = new TestClick(s);
        assertEquals("easy", sg.picked(v));
        Layout l = layout(s, v);
        assertNull(l.hit(10, 8));                     // the picked one takes no click
        assertEquals("menu:t#0:1", l.hit(40, 8));
        assertEquals("menu:t#0:2", l.hit(80, 8));
        sg.onChange().accept(v, "hard");
        assertEquals("hard", sg.picked(v));
    }

    @Test
    void stepperStaysWithinItsLimits() throws Exception {
        Scene s = parse("background: none", "variables: {n: '0'}", "elements:",
            "  - {type: stepper, x: 0, y: 0, width: 64, var: n, min: 0, max: 3, text: '%value% x'}");
        Stepper st = first(s, Stepper.class);
        TestClick v = new TestClick(s);
        Layout l = layout(s, v);
        assertNull(l.hit(6, 8));                      // "−" at the minimum
        assertEquals("menu:t#0:plus", l.hit(58, 8));
        assertEquals(1.0, st.stepped(v, 1));
        assertEquals(0.0, st.stepped(v, -1));
        assertEquals("2 x", st.text().apply(2.0));
        assertThrows(MenuException.class, () -> parse("elements:", "  - {type: stepper, x: 0, y: 0, var: n, min: 5, max: 1}"));
    }

    @Test
    void tableRowsFromCellsAndColumnValues() throws Exception {
        Scene s = parse("background: none", "variables: {pts: '99'}", "elements:",
            "  - type: table", "    x: 0", "    y: 0", "    width: 160", "    rows: 3",
            "    columns:",
            "      - {title: Name, width: 100}",
            "      - {title: Points, align: right, value: '%menu_pts%'}",
            "    items:",
            "      - {cells: [Steve, 120], actions: [close]}",
            "      - {cells: [Alex]}");
        TestClick v = new TestClick(s);
        Layout l = layout(s, v);
        assertEquals("menu:t#0:row0", l.hit(20, 16));
        assertEquals("menu:t#0:row1", l.hit(20, 28)); // one row with actions: all rows are buttons
        FallbackRenderer.Model m = new FallbackRenderer(Logger.getLogger("test")).render(s, v);
        List<String> lines = m.lines().stream().map(c -> PlainTextComponentSerializer.plainText().serialize(c)).toList();
        assertEquals(List.of("Name  ·  Points"), lines);
        assertEquals("Steve  ·  120", PlainTextComponentSerializer.plainText().serialize(m.actions().getFirst().label()));
        // without any actions the rows are text
        Scene plain = parse("background: none", "elements:",
            "  - {type: table, x: 0, y: 0, columns: [{title: A}, {title: B}], items: [{cells: [x, '1']}]}");
        assertNull(layout(plain, new TestClick(plain)).hit(20, 16));
        assertEquals(List.of("A  ·  B", "x  ·  1"), new FallbackRenderer(Logger.getLogger("test"))
            .render(plain, new TestClick(plain)).lines().stream().map(c -> PlainTextComponentSerializer.plainText().serialize(c)).toList());
        assertThrows(MenuException.class, () -> parse("elements:", "  - {type: table, x: 0, y: 0, columns: []}"));
    }

    @Test
    void chartValuesFromPlaceholdersAndBadgeHidesZero() throws Exception {
        Scene s = parse("background: none", "variables: {x: '7', n: '0'}", "elements:",
            "  - {type: chart, x: 0, y: 0, values: '3, 5, %menu_x%', labels: [Mo, Di, Mi]}",
            "  - {type: badge, x: 0, y: 60, text: '%menu_n%'}");
        TestClick v = new TestClick(s);
        Chart ct = first(s, Chart.class);
        assertEquals(List.of(3.0, 5.0, 7.0), ct.values().apply(v));
        assertEquals(7.0, ct.maxOf(v, ct.values().apply(v)));
        assertEquals(List.of("Mo", "Di", "Mi"), ct.labels().apply(v));
        Badge bd = first(s, Badge.class);
        assertNull(bd.shown(v));
        v.set("menu:var:n", "3");
        FallbackRenderer.Model m = new FallbackRenderer(Logger.getLogger("test")).render(s, v);
        assertEquals("Mo 3  ·  Di 5  ·  Mi 7", PlainTextComponentSerializer.plainText().serialize(m.lines().getFirst()));
    }

    @Test
    void sectionInThePlainDialogIsAButton() throws Exception {
        Scene s = parse("elements:",
            "  - {type: section, x: 0, y: 0, width: 128, height: 40, title: Help, elements: [{type: label, x: 0, y: 0, text: Inside}]}");
        TestClick v = new TestClick(s);
        FallbackRenderer fb = new FallbackRenderer(Logger.getLogger("test"));
        FallbackRenderer.Model closed = fb.render(s, v);
        assertEquals("▶ Help", PlainTextComponentSerializer.plainText().serialize(closed.actions().getFirst().label()));
        assertTrue(closed.lines().isEmpty());
        first(s, Section.class).toggle(v);
        FallbackRenderer.Model open = fb.render(s, v);
        assertEquals("▼ Help", PlainTextComponentSerializer.plainText().serialize(open.actions().getFirst().label()));
        assertEquals("Inside", PlainTextComponentSerializer.plainText().serialize(open.lines().getFirst()));
    }
}
