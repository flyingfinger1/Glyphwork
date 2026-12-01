# Glyphwork API

Build clickable screens from code. They show up as a vanilla dialog; players only need the
resource pack, which Glyphwork generates and sends itself.

Methods and settings marked *(since 1.1)* need at least that Glyphwork version (compile against
its API jar); everything else works since 1.0.

## Setup

- `plugin.yml`: `depend: [Glyphwork]`
- Compile against the `api` module (`glyphwork-api` jar, classes `de.flyingfinger.glyphwork.api.*`).
  The classes are shipped inside the Glyphwork plugin at runtime, so do not shade them.

## A screen

```java
Scene settings = Scene.builder("myplugin:settings", 176, 96)
    .title(Component.text("Settings"))
    .background()                                   // "panel" frame over the whole scene
    .add(Label.of(8, 7, "Settings"))
    .add(Button.of(8, 24, 80, 16)
        .text(v -> soundOn(v.player()) ? "Sound: ON" : "Sound: OFF")
        .tint(v -> soundOn(v.player()) ? GREEN : RED)
        .tooltip("Click to switch")
        .onClick(c -> { toggleSound(c.player()); c.reopen(); }))
    .build();

Glyphwork.get().open(player, settings);
```

- Coordinates are GUI pixels from the scene's top-left corner; positions are fixed.
- Content can depend on the viewer: every `Function<View, ...>` (and `Predicate<View>` for
  `visible`, `enabled`, `checked`) is evaluated each time the scene is rendered. Build a scene once
  and reuse it.
- Ids of lists, grids, tabs and scroll panes must be unique in a scene (`build()` throws otherwise):
  their page, tab and position are kept under them.
- Elements are drawn in the order they are added; later ones are on top and win clicks.
  **Text is always drawn above frames.** Button, list and grid text has a drop shadow like in
  vanilla (not on grayed-out buttons); labels are flat unless `.shadow(true)`.
- Frame sizes are rounded down to whole tiles of the active skin (8 px for the built-in one).
  Two exceptions round up, so that their content lies inside: the background of a list (2 rows of
  18 px get a 40 px frame) and a panel covering the whole scene (`background()`).
- `.onOpen(c -> ...)` runs when the scene is opened, before it is drawn (set state there);
  `.onClose(c -> ...)` when the player closes the screen while it is shown (messages, sounds).
  `.onClose((c, reason) -> ...)` *(since 1.2)* also says why: `PLAYER` (exit button or ESC),
  `REPLACED` (another screen opened with `Glyphwork.get().open`) or `CLOSED_BY_CODE`. A game, for
  example, counts only `PLAYER` as giving up.
- A binding that knows its value changes at a certain time (a countdown) can call
  `view.redrawAfter(Duration)` (experimental) while rendering; the open scene is then drawn again at that time.
- `.refresh(Duration.ofSeconds(5))` on the builder redraws the open scene every 5 seconds (at least
  half a second), for content that changes by itself: players online, balances, countdowns. Clicks
  on the previous drawing still work; it stops when the player closes the scene (also with ESC),
  opens another one or an inventory. Every redraw sends the whole dialog, so keep it at a few seconds.

## Elements

| Element | Use |
|---|---|
| `Panel.of(x, y, w, h)` / `Panel.shape(x, y, "##.", "###")` | autotiled frame (`panel` by default, `.frame("slot")` etc.), optional `tint`, `tooltip`, `onClick` |
| `Label.of(x, y, text)` | one line of text; `.color` (null = the skin's text color, the default), `.width` (clips with "..."; without it the text is cut at the right edge of the scene, since 1.5), `.align` / `.center(width)`, `.shadow(true)`, `.wrap(true)`, `.bold/.italic/.underline/.strikethrough(true)`, `.markup(true)` (MiniMessage for parts: `<b>`, `<i>`, `<u>`, `<st>`, colors; also on `Button` and `ListView`); the styles and `markup` are experimental |
| `Button.of(x, y, w, h)` | frame + centered text; `.text`, `.tint`, `.color` (text), `.tooltip`, `.enabled`, `.onClick` |
| `Hitbox.of(x, y, w, h)` | invisible clickable area (min. 8 x 8), e.g. over a label |
| `Icon.of(x, y, "diamond")` | 16 x 16 item icon (also `Material`); `.count`, `.tint`, `.tooltip`, `.onClick` |
| `ListView.of(id, x, y, w, rows, items)` | rows of text in a sunken frame; `.onClick`, `.selected` (or `.selectedIf((v, item) -> ...)`), `.tooltip`, `.rowHeight`; page buttons appear below when needed (+20 px) |
| `Grid.of(id, x, y, cols, rows, items)` | cells with a short text; `.text`, `.color`, `.tint`, `.selected` / `.selectedIf`, `.tooltip`, `.onClick`, `.cell(pitch, size)`; page buttons below when needed |
| `Head.of(x, y, "Steve")` | (experimental) a face painted from the skin, `.size(8/16/24/32)`, also `v -> name`; `.tooltip`, `.onClick`. `Grid` / `ListView`, and `Button` *(since 1.2)*: `.headSize(16)` for their `head:` icons. Skins load in the background; until then the small head stands in (see *Preloading heads* below) |
| `Image.of(x, y, "logo")` | a picture from `plugins/Glyphwork/images/` (also `v -> "ranks/" + rank(v)`); `.tint`, `.tooltip`, `.onClick`, `.size(w, h)` / `.scale(s)` (another size, see below) |
| `Scroll.of(id, x, y, w, h, elements...)` | (experimental) a window onto its elements with a scroll bar on the right; `.step(18)`, `.frame("slot")`, `.position(v -> "article-" + id(v))` (own position per content); the elements use scene coordinates as if unscrolled, only what fits completely into the window is drawn |
| `Tabs.of(id, x, y, w, h)` | (experimental) tabs on a panel, the active one joined with it; `.tab(id, title, elements...)` (or with an icon), `.selected(v -> id)` + `.onChange((click, id) -> ...)` to keep the active tab yourself (otherwise Glyphwork keeps it), `.frame`, `.inactiveTint`; the elements of a tab use scene coordinates, the panel starts `Tabs.HEADER` (16) px below `y` |
| `Bar.of(x, y, w)` | progress bar, 8 or 16 px high; `.value(v -> ...)`, `.max(...)`, `.fill` (color, also per viewer: `.fill(v -> hp(v) < 5 ? RED : GREEN)`), `.text`, `.tooltip`, `.font` (since 1.5): fills pixel exact |
| `Slider.of(x, y, w, min, max, step)` | track + knob, 16 px high; `min`, `max`, `step` and the value are `double`; `.value`, `.onChange((click, value) -> ...)`, `.tint`, `.tooltip(value -> ...)`: a click on the track picks the value under the cursor (no dragging) |
| `Checkbox.of(x, y)` | 16 x 16 box with a check mark and text; `.text`, `.color`, `.checked`, `.onChange((click, on) -> ...)` |
| `Choice.of(x, y, w, "a", "b", ...)` | button "&lt; option &gt;"; left half = previous, right half = next; `.selected`, `.text(id -> shown)`, `.onChange((click, id) -> ...)` |
| `Section.of(id, x, y, w, h, elements...)` | (experimental, since 1.6) title bar + area that opens and closes with a click on the title bar; `.title`, `.group("faq")` (accordion: one open at a time), `.startOpen(true)`, `.open(v -> ...)` + `.onToggle((click, open) -> ...)` to keep the state yourself, `.frame`, `.tint`, `.font`. Closed, every later element of the same list with `y` at or below the section's bottom that overlaps it horizontally moves up by `h - Section.HEADER` (other columns stay); the elements use scene coordinates, the area starts `Section.HEADER` (16) px below `y` |
| `Segments.of(x, y, w, "a", "b", ...)` | (experimental, since 1.6) all options side by side, the picked one in `.selectedTint`; `.selected(v -> id)`, `.text(id -> shown)`, `.onChange((click, id) -> ...)`, `.tooltip(id -> ...)`, `.tint`, `.font` |
| `Stepper.of(x, y, w, min, max, step)` | (experimental, since 1.6) "− value +", 16 px high; `.value(v -> ...)`, `.onChange((click, value) -> ...)` (within min and max), `.text(value -> "x" + value)`, `.tint`, `.tooltip`, `.font` |
| `Table.of(id, x, y, w, rows, items)` | (experimental, since 1.6) a header row and one row per item; `.column(title, width, align, item -> text)` (width 0: share the rest), `.rowHeight(12)`, `.header(false)`, `.headerColor`, `.color`, `.markup`, `.tooltip`, `.onClick`, `.selectedIf`, `.frame`, `.font`; page buttons below when needed |
| `Badge.of(x, y, v -> "3")` | (experimental, since 1.6) a 9 px high pill with a short text, drawn on top of what came before; `.color`, `.textColor`, `.hideZero(true)` (default: "0" and empty hide it), `.tooltip` |
| `Chart.of(x, y, w, h)` | (experimental, since 1.6) a column chart, pixel exact; `.values(v -> List.of(3.0, 5.0))`, `.labels(...)` (below the frame), `.max(v -> ...)` (default the largest value), `.fill((v, share) -> color)`, `.gap(1)`, `.tooltip((v, index) -> ...)`, `.frame` |

Slider, checkbox, choice, segments, stepper and section redraw the scene after their handler (unless it opened, closed or
redrew something itself), so the handler only stores the new value.

Item icons: `Grid.icon(item -> "diamond")` (centered in the cell; `cell(26, 24)` keeps the slot
frame visible around it, `frame("none")` draws no frame), `Button.icon("emerald")` (left of the
text, best with height 24) and `ListView.icon(...)`. Icons use the textures the client already
has: flat items look like in the inventory, block items show one face (no 3D), and items drawn by
special renderers (heads, chests, beds, banners, shields, shulker boxes) have no icon. Like text,
icons are drawn above frames. GUI sprites *(since 1.1)* work as icons too, drawn at their own size in the middle of
the icon: `"gui:hud/heart/full"`, `"gui:mob_effect/speed"`, `"gui:statistics/item_crafted"`,
`"gui:icon/checkmark"` (list in [menus.md](menus.md#elements)). Tooltips and titles are drawn by the
client, so `<sprite:items:item/emerald>` and `<head:Steve>` (MiniMessage, or Adventure's
`Component.object(...)`) work inside them.

**Item tooltips** (experimental): `Icon.itemTooltip(true)` (also `Grid` / `ListView`) shows the vanilla tooltip of
the icon's item when hovering. For enchantments, names and lore pass the item itself:
`Icon.itemTooltip(v -> myItemStack)` / `Grid.itemTooltip(offer -> offer.stack())` (Paper's
`ItemStack` is a `HoverEventSource`). Item ids the client does not know are dropped, because the
client would reject the whole screen.

A label without a width that runs into a button next to it is logged once *(since 1.2)*, with the
width that fits: `.width(n)` cuts the text there.

**Text blocks:** `Label.of(x, y, longText).width(160).wrap(true)` breaks at spaces; `.lineHeight(10)`;
`"\n"` starts a new line.

**Own fonts** *(experimental, since 1.4)*: `.font("title")` on `Label`, `Button`, `ListView`,
`Grid`, `Checkbox`, `Choice`, `Tabs`, `Bar` (since 1.5) or for the whole scene on `Scene.Builder` draws the text in a
font the server admin declared in config.yml (`fonts:`, see [menus.md](menus.md#own-fonts)).
Elements in tabs and scroll panes use the font around them unless they set their own
(`.font("minecraft")`: the Minecraft font on purpose); text
tooltips follow the element's font. An unknown name falls back to the Minecraft font; widths,
wrapping and cutting follow the font.

**Counts:** `Icon.count(64)`, `Grid.count(item -> String.valueOf(item.amount()))` and
`ListView.count(...)` write a stack size at the bottom right of the icon, white with a shadow like in
the inventory. Any short text works; null, empty and "1" show nothing. Counts are drawn only with an
icon (not in `NO_ICONS`); the plain dialog writes them after the name ("Diamond ×64").

**Player heads:** `Icon.head(x, y, "Steve")` or `"head:<name or uuid>"` wherever an item id goes
(`Grid.icon(p -> "head:" + p.getUniqueId())`, `Button.icon(...)`, `ListView.icon(...)`). The
client draws heads as 8 x 8 px (no scaling) and only on its 9 px text grid. So that a head still sits
in the middle of its button, row or cell, the element moves with it (by up to 4 px; the log says which
`y` avoids that, see the table in [menus.md](menus.md#elements)). Elements 24 px high or more keep
their place *(since 1.2)*; the head moves instead, at most 4 px from the middle. Use `rowHeight(18)` (or 9) for lists
and a cell pitch of 18 or 27 for grids with heads, so that every row fits the same way. Online players send their skin along,
others are looked up by the client. Heads are not part of the pack: they show in every display mode
and in the plain dialog.

If the server sends its own resource pack (`resource-pack=` in server.properties), Glyphwork reads
it on start (`icons.source-pack: auto`): textures it replaces are measured so icons line up, and the
pack's own items work as icons, e.g. `Icon.of(x, y, "myserver:ruby")` for
`assets/myserver/items/ruby.json`. Players see those only with the server pack loaded; for players
who declined it they are left out (a grid cell shows a short name instead). With
`pack.include-source-pack: true` *(since 1.1)* the server pack is part of the Glyphwork pack, so whoever has the
Glyphwork pack has both. Like in the inventory,
the whole 16×16 texture is drawn at a fixed spot, so art that the pack draws off-center stays
off-center.

**Picture sizes** *(since 1.1)*: `Image.of(x, y, "logo").size(32, 0)` (0 = from the aspect ratio) or
`.scale(0.5)` draws a picture smaller or bigger. Each size is a picture of its own in the pack, so
announce the sizes your plugin draws once, in `onEnable`:

```java
Glyphwork.get().imageSize("logo", 32, 0);
Glyphwork.get().imageSize("ranks/*", 16, 16);   // * = any text: every picture in ranks/
Glyphwork.get().imageScale("banner", 0.5);
```

Glyphwork then builds the pack again one tick later, before players join. A size that is not in the
pack draws nothing (its place still takes clicks) and is logged once with the call that adds it.
YAML menus add their sizes by themselves.

`y` of a label is the top of the glyphs; capitals are 7 px high, so text centered in a 16 px
button starts 4 px below the button's top.

## YAML menus, cooldowns, feeds *(experimental, since 1.6)*

Plugins can use what YAML menus are built from:

```java
Scene rules = Glyphwork.get().menu("rules");          // plugins/Glyphwork/menus/rules.yml, null if missing
if (rules != null) click.open(rules);
Glyphwork.get().giveMenuItem(player, "hub");          // the item of a menu with open-on: item

Duration left = Glyphwork.get().cooldownLeft(player, "daily", Duration.ofHours(24));
if (left.isZero()) { reward(player); Glyphwork.get().startCooldown(player, "daily"); }

ListView.of("news", 8, 20, 160, 5, v -> Glyphwork.get().feed(v, "https://example.org/feed.xml"))
    .text(e -> e.get("title"));                      // title, summary, text, date, link, author, feed
Glyphwork.get().web(view, "stats.top");             // a web source of config.yml (web:), flattened
```

- `menu(id)` returns the menu as loaded now (after `/glyphwork reload` the new one); its
  `permission` is not checked.
- Cooldowns are kept with the player (across restarts) and shared with YAML menus:
  `cooldown-key: daily` is the key `"daily"`, an element with only an `id` uses `"<menu>/<id>"`.
- `feed` and `web` load in the background and cache like `items-from`; call them while rendering
  (the view is drawn again when the first answer arrives).

## Clicks and navigation

Handlers get a `Click` (runs on the main thread):

| Method | Effect |
|---|---|
| `reopen()` | render the current scene again (after changing state) |
| `open(scene)` | show another scene; `back()` returns |
| `back()` | previous scene, or close |
| `close()` | close the screen |
| `prompt(title, initial, text -> ...)` | small native dialog with a text field (dialogs cannot read typing live); afterwards the current scene is shown again |
| `form(form, values -> ...)` | native dialog with several fields (text, checkbox, slider, choice) and OK / Cancel, see below |
| `get(key, fallback)` / `set(key, value)` | per-player state of this scene; survives `reopen` and `back` until the player quits |
| `page(listId)` / `page(listId, n)` | current page of a list or grid / turn to page n |
| `tab(tabsId, tabId)` | switch a `Tabs` element to a tab |
| `scroll(scrollId, offset)` | move a scroll pane (pixels from the top) |
| `openUrl(url)` | see Links below |
| `player()`, `scene()` | who clicked, and the scene shown |

**Click sound** *(since 1.5)*: every click plays `click-sound` of config.yml (off by default) or
the scene's own: `Scene.builder(...).clickSound(Sound.sound(Key.key("ui.button.click"), Sound.Source.UI, 0.4f, 1f))`,
`clickSound(null)` for none. A handler that plays its own sound calls `click.noClickSound()`, so
only that one is heard.

Clicks from a screen that has been replaced in the meantime are ignored. Keys starting with
`glyphwork:` are Glyphwork's own; use your own prefix for `set`.

Every element can be shown per viewer: `.visible(v -> v.player().hasPermission("x"))`. Hidden
elements are not drawn, take no clicks and are left out of the plain dialog; list rows and grid
cells come from the items function, so filter those there.

`get` returns the stored value unchecked, typed after the fallback: `v.get("count", 0)` is an
`Integer`. Read a value with the type you stored (`v.get("number", (Object) "-")` when it may be
missing and you only print it). If a binding throws while rendering, only that element is hidden and
a warning is logged.

**Other players' screens** *(since 1.2)*: when something one player does changes what others
see (a move in a game, a new bid, a lobby list), draw their screens again instead of opening them
anew, which would reset their history:

```java
Glyphwork.get().redraw(opponent);          // false if they have no Glyphwork screen open
Glyphwork.get().redraw("myplugin:lobby");  // everyone who has this scene open; returns how many
if (Glyphwork.get().openScene(opponent) == board) { ... }   // what a player has open, or null
```

A redraw keeps state, pages and history, and clicks on the old drawing still count. It does nothing
while the player is in a text prompt, a form or an inventory; the screen is drawn fresh when they
come back. Call it on the main thread.

**Preloading heads** *(since 1.2, optional)*: big heads need the player's skin, which the server
loads the first time a face is drawn; until then the small client head stands in and the screen is
drawn again when the face is there. When you know the players in advance (the two players of a
match), load their skins first and open the screen when they are there:

```java
Glyphwork.get().preloadHeads(a.getName(), b.getName())
    .completeOnTimeout(null, 3, TimeUnit.SECONDS)   // do not wait long for a slow lookup
    .thenRun(() -> Glyphwork.get().open(a, board)); // runs on the main thread
```

It completes when every lookup has ended (also when a skin was not found) and at once for faces
that are already there. Nothing is loaded ahead by itself.

**Links:** `click.openUrl("https://...")` shows the address in a small dialog with *Open* (the
client asks once more, like for chat links) and *Back* to the current scene. Only `http` and
`https` addresses are allowed (`IllegalArgumentException` otherwise).

## Forms

Native input fields cannot sit inside the pixel GUI, and the client sends their values only with a
native button. `Click.form` therefore opens them as a dialog of their own, with OK and Cancel;
afterwards (also on Cancel or ESC) the current scene is shown again.

```java
.onClick(c -> c.form(Form.builder(Component.text("Settings"))
        .text("name", Component.text("Name"), name(c), 16, 1)          // key, label, initial, max length, lines
        .slider("range", Component.text("Range"), 2, 32, 1, range(c))  // min, max, step, initial
        .checkbox("particles", Component.text("Particles"), particles(c))
        .choice("mode", Component.text("Mode"), mode(c),
            Form.option("easy", Component.text("Easy")), Form.option("hard", Component.text("Hard")))
        .buttons(Component.text("Save"), null)                          // null keeps the default label
        .build(),
    values -> save(c, values.text("name"), (int) Math.round(values.number("range")),
        values.checked("particles"), values.choice("mode"))))
```

Keys use `a-z`, `A-Z`, `0-9` and `_`. The values come from the client and are checked before the
handler sees them: texts are cut to their length, numbers clamped and put on the step, choices are one
of the option ids (otherwise the initial value); `number` returns a `double`. The example trader
picks its amount with a slider. `Form.fields()` lists the fields as `TextField`, `CheckboxField`,
`SliderField` and `ChoiceField`; more types may come, so give a `switch` over them a default branch.

## Display mode per player

Some players use resource packs that move item icons or replace the Minecraft font, which can tear
the pixel GUI. Each player has a display mode, stored with the player:

| `DisplayMode` | |
|---|---|
| `FULL` | pixel GUI with item icons (default) |
| `NO_ICONS` | pixel GUI, grid cells show a short name instead of the icon |
| `PLAIN` | the plain dialog (the same as without the pack) |

More modes may be added later. Players choose it with `/glyphwork display` (German:
`/glyphwork darstellung`). To offer it in your own settings instead, use
`Glyphwork.get().displayMode(player)` / `displayMode(player, mode)` and `sendPack(player)`, and set
`players.commands: false` in `config.yml`: then `/glyphwork` is hidden from players (admins keep it).

## Limits

- Scenes may be up to `pack.min-height` pixels high (`config.yml`, default 256). YAML menus raise
  the pack height by themselves (up to 2048 px); plugins with taller scenes set `pack.min-height`.
- Text uses the Minecraft font; bold, italics, underline and strikethrough work, other fonts and
  sizes do not.
- The server learns of clicks only: not where the mouse is (no hover, apart from the tooltips the
  client shows by itself), not which mouse button, and not which keys are held. While a dialog is
  open the client sends no movement input either (`getCurrentInput()` reads "nothing pressed",
  also with Shift held). So there is no right click or shift click: use a mode button (open / flag
  in a minesweeper) or a first click as preview and a second one to confirm.
- Players without the pack (declined, failed, still loading, or a client that ignores server packs)
  and Bedrock players get the plain dialog built from the same scene, if `plain-dialog: true`
  (default): labels become
  text lines, buttons, hitboxes, list rows, grid cells and page buttons become dialog buttons.
  **Panels are left out** (they are decoration), so put actions that must work without the pack on
  a `Button`, `Hitbox`, `ListView` or `Grid`. Admins can preview it with `/glyphwork test plain`;
  `Glyphwork.get().hasPack(player)` tells you whether the pack loaded. A scene can bring its own
  view for it: `Scene.Builder.plain(elements...)` and `plainColumns(1 or 2)` (experimental).

The demo (`/glyphwork test`) is built with this API only:
[Demo.java](../src/main/java/de/flyingfinger/glyphwork/demo/Demo.java). A separate plugin that uses
the API the way yours would is in [example/](../example/): a trader (`/trader`) with
[Trader.java](../example/src/main/java/de/flyingfinger/glyphwork/example/Trader.java) as the
screens and [ExamplePlugin.java](../example/src/main/java/de/flyingfinger/glyphwork/example/ExamplePlugin.java)
as the command.
