# Menu designer

**Open it:** https://flyingfinger1.github.io/Glyphwork/designer.html (runs in the browser, nothing
to install; the menu is saved in that browser only, so download it regularly). The skin editor
links to it and back.

The designer edits the YAML menus of [menus.md](menus.md) visually: place elements with the mouse,
set their options in a side panel, try the menu out, and download the `.yml` file for
`plugins/Glyphwork/menus/`.

## Real icons and font

Without help the designer shows item icons as placeholders and uses a stand-in font: Minecraft's
textures may not be published on a web page. Load your own copy instead: *Load jar / resource pack*
under *Minecraft textures* reads a client jar in the browser (nothing is uploaded) and keeps only
what the designer needs, about 1,200 item textures and the font sheets, in the browser's storage.
After that icons, tints and text look like in game, including the text widths that decide where
"..." cuts a label.

- Minecraft launcher: `.minecraft/versions/<version>/<version>.jar`
- Prism Launcher / MultiMC: `libraries/com/mojang/minecraft/<version>/minecraft-<version>-client.jar`

Your own pictures (`plugins/Glyphwork/images/`) show as a box with their name until you load them
under *Own pictures*: single PNGs, or the whole `images` folder (sub folders keep their path,
`ranks/gold`). They also stay in the browser only. With `width`, `height` or `scale` the preview
resizes them the way the plugin does.

Resource packs (ZIP) loaded afterwards replace textures of the jar, like in game, and items of their
own (`myserver:ruby` from `assets/myserver/textures/item/ruby.png`) work as icons. Player heads stay
placeholders (skins come from Mojang's servers). *Remove* deletes the stored textures.

The jar also tells the designer the Minecraft version. Load the jar of the version your players use
(e.g. 1.21.11 for the `-mc1.21.11` builds): icons whose textures it lacks are framed in red, and the
element and the list below the preview say that they stay empty in the game. Another client jar
replaces everything loaded before, so switching versions does not mix textures.

## Own fonts

For every font of `config.yml` (`fonts:`, see [menus.md](menus.md#own-fonts)) the plugin writes
`plugins/Glyphwork/fonts/<name>.glyphwork-font` at start and `/glyphwork reload`: the drawn sheet,
its widths and its placement. *Load fonts* under *Own fonts* reads these files (they stay in the
browser, like pictures). Then the preview draws and measures text in the font exactly like the
plugin (wrapping, cutting, centering), and *Font* of labels, buttons, lists and the menu offers
the loaded fonts in a list. For an element, *As around it* takes the font of the menu or tab and
*Minecraft font* sets it on purpose (`font: minecraft`). A name that is in the menu but not loaded
shows with "(?)" and is drawn in the Minecraft font. Loading a newer file of the same font replaces the old one.

## Glyphwork version

*For Glyphwork version* (left, below the skin) sets the version your server runs. Settings that
need a newer one are hidden in the forms; ones the menu already has stay, marked "from 1.1", and the
list below the preview names every place that needs a newer version (also values like
`icon: "gui:..."`). The preview also draws like the chosen version where the behavior changed.
The choice stays in the browser; it starts at the newest released version. A version marked
"not released yet" shows what is already done for the next release: menus that use it need a
server with that version.

## Workflow

1. **Start or open.** *New* starts a small menu, *Open* loads a `.yml` file, *Paste YAML* takes a
   menu from the clipboard (YAML tab, then *Apply*). The *Menu* tab holds title, size, command,
   permission, refresh and the file name used for the download.
2. **Add elements** from the palette: text, button, panel, click area, icon, list, grid, slider,
   checkbox, choice, bar, picture, head, tabs, scroll pane, and since 1.6 section, segments, stepper,
   table, badge and chart. A new element goes below the others,
   and the menu grows if needed. The elements of a tab or scroll pane are edited as YAML in that
   element; *Try it* switches tabs and scrolls with a click. The preview cuts a scroll pane by
   pixel, the game leaves out what does not fit completely. Below lists and grids a dashed area
   (with *Outlines*) marks the room their page buttons need once there are more entries than rows;
   the element panel says when another element is in the way.
3. **Arrange them.** Drag an element to move it, drag the yellow corner to resize it (buttons,
   panels, lists, grids, sliders ...). Arrow keys move by the snap size (Shift: 8 px), Delete
   removes, Ctrl+D duplicates, Ctrl+Z / Ctrl+Y undo and redo. *Layers* lists the elements in
   drawing order (later ones are on top); ↑ ↓ change it. *9 px grid* shows the text lines that
   player heads sit on; the element panel says when a head moves an element and which `y` avoids it.
4. **Set the options** in the *Element* tab: texts, colors, tooltips, actions (one per line, with a
   list of examples), conditions (`show-if`, `enabled-if`), entries of lists and grids, dynamic
   lists (`items-from` with sample players, worlds and feed entries; `rss:` feeds are not loaded,
   five sample news stand in; `web:` sources and `%web_...%` placeholders are not loaded either and
   stay empty or as they are). *YAML of the element* edits everything else
   directly.
5. **Variables, forms, templates.** The *Variables* tab lists the menu variables with their
   defaults; *Preview* sets a value only in the designer, to check `show-if` and `%menu_…%` texts.
   The *Forms* tab edits forms and their fields. The *Templates* tab holds the menu's `templates:`;
   templates shared from `menus/_*.yml` can be loaded for the preview.
6. **Try it.** In *Try it* mode clicks do what they would in game, as far as the browser can:
   `set`, `toggle`, sliders, checkboxes, choices, page buttons, `require`, `input` (asks with a
   browser prompt) and `form` (shows the form) change the preview; messages, commands, sounds and
   navigation are written to the log.
7. **Download** the file and put it into `plugins/Glyphwork/menus/`, then `/glyphwork reload`.

**As Java code:** the *Java* tab (read-only) shows the same menu built with the
[Java API](api.md): a class with `scene()` that returns the `Scene`, ready to copy into a plugin
(`Glyphwork.get().open(player, MyMenu.scene())`). Placeholders become code (`%player%`,
`%menu_x%` as variables kept per player, `%online%`; others go through a `placeholder(...)` method
to hook PlaceholderAPI into), conditions and actions too. `open:` other YAML menus, `give-item`,
cooldowns (shared with the YAML menu) and `rss:` / `web:` lists use the API methods of 1.6, forms
become `Form.builder(...)` code, `command:` a `registerCommand(plugin)` method (Paper's command
API) and `open-on:` a `registerTriggers(plugin)` method with a listener (open on join once the
resource pack is there, the menu item: given, opens the menu, kept on drop and death). `persist:`
variables are kept in the player's data (key `myplugin:<menu>/<name>`, rename it to your plugin),
`plain:` becomes `Scene.Builder.plain(...)`. Anything the generator does not know is a `// TODO`.

## Limits

- Minecraft's textures and font cannot be shipped: without a loaded jar, item icons are
  placeholders and text uses a stand-in font. Player heads are always placeholders. Items of
  resource packs are found by their texture `assets/<ns>/textures/item/<name>.png`; items whose
  model points elsewhere show a placeholder. The skins are the plugin's own (*From the skin editor*
  uses the skin last edited there).
- Comments in a `.yml` file are lost when it is opened in the designer.
- PlaceholderAPI placeholders are shown as they are; `%player%` is "Steve", `%online%` is 1.
- Permissions are not checked in the preview (everything is shown as allowed).

## For developers

`editor/designer.html` with `editor/js/designer/` (no build step, js-yaml 4.1.0 from jsDelivr).
`assets.js` reads jars and packs (only the wanted entries) into IndexedDB; the icon and font tables
are copies of the plugin's `item_icons.json` and `vanilla_text.json` in `editor/data/`, and
`tools/editor-parity.mjs` checks that they match.
`menu-render.js` draws a menu like the plugin's `SceneRenderer` (templates, conditions,
variables, heads on the 9 px grid, rounded frames) and has no DOM, so it also runs in Node.
`java-export.js` writes the Java tab, mirroring `Menus.java` (YAML -> API calls); also without DOM.
