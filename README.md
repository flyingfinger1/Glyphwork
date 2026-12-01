# Glyphwork

Clickable, pixel-positioned GUIs inside the vanilla **dialog** screen (Paper 26.1 to 26.3; a separate
build for 1.21.11), no client mod.
The whole GUI is one `plain_message`; the plugin generates a resource pack with bitmap fonts,
serves it from an embedded HTTP server and sends it on join. See
[How it works](#how-it-works-as-verified-against-the-263-client).

> **Branch `mc/1.21.11`:** this branch builds Glyphwork for **Paper 1.21.11** (Java 21, resource
> pack format 75); its releases end in `-mc1.21.11` (GitHub and Modrinth). `main` targets Paper 26.1
> to 26.3 (Java 25); fixes from `main` are merged into this branch, so both have the same features.
> Clickable dialog text needs a 1.21.11 client: 1.21.8 has none, and 1.21.9/1.21.10 miss clicks
> after a negative shift. Icons of the 66 textures newer than 1.21.11 stay empty; all other icons
> work. The rest of this README describes the 26.x build but applies here too.

**Status:** stable since 1.0 (see [Compatibility](#use-it-from-your-plugin)): autotiled skins with
an editor, a public scene API, YAML menus with a designer, item icons and an example plugin. Other
plugins build screens with panels, labels, buttons, lists, grids, tables, tabs, scroll panes, folding sections, sliders, checkboxes, choice buttons, steppers, charts, navigation, text input and forms:
[docs/api.md](docs/api.md). `/glyphwork test` opens the demo, built with that API.

**Item icons:** 16 x 16 icons for 1595 items (in grids, buttons, lists, menus), drawn from the
textures every client already has. They follow your server's resource pack: replaced textures
are measured, and the pack's own items (`myserver:ruby`) work as icons. Player heads
(`head:Steve`) show as small 8 x 8 icons, e.g. in a list of online players. Icons can carry a
stack count at the bottom right, like in the inventory. GUI sprites work the same way
(`gui:hud/heart/full`, `gui:mob_effect/speed`, statistics and small icons), drawn at their own size. Your own pictures (PNG files in
`plugins/Glyphwork/images/`, any size) can be placed like any element, also smaller or bigger
(`width`, `height`, `scale`).

**Menus without code:** server admins describe menus in YAML files (`plugins/Glyphwork/menus/`)
with buttons that run commands, open other menus, ask for input or show forms, PlaceholderAPI support, a
command per menu, conditions (show, gray out or check before an action), reusable templates,
variables (tabs, search, switches), lists that fill themselves (online players, worlds, RSS/Atom feeds, JSON APIs), values from web APIs, menus
that redraw themselves every few seconds and own fonts (TrueType/OpenType, drawn into the pack):
[docs/menus.md](docs/menus.md).

Players without the pack get a plain native dialog built from the same scene; Bedrock players
(Geyser/Floodgate) always get it, as a Bedrock form. The pack is served by
a built-in HTTP server or written to `plugins/Glyphwork/pack/<sha1>.zip` for your own web server
(`pack.hosting: external`, `pack.url` with `{sha1}`), or merged into the pack your server or proxy
sends (`pack.hosting: provided`). The other way round, `pack.include-source-pack: true` (since 1.1) puts your
server's pack into the Glyphwork pack, so players get a single pack. `/glyphwork reload` rebuilds theme and pack and
sends it to everyone online; `/glyphwork status` shows who has it. See `config.yml`.

**Skin editor:** https://flyingfinger1.github.io/Glyphwork/ ([guide](docs/skin-editor.md))

**Menu designer:** https://flyingfinger1.github.io/Glyphwork/designer.html ([guide](docs/menu-designer.md)):
build YAML menus with the mouse, with forms, variables and templates, try them out in the browser
and download the `.yml` file.

## Install

1. Download `Glyphwork-<version>.jar` from the [releases](https://github.com/flyingfinger1/Glyphwork/releases)
   (or [Modrinth](https://modrinth.com/plugin/glyphwork)) into `plugins/` of a Paper 26.1 to 26.3
   server (Java 25) and start it. On this branch: a `-mc1.21.11` version (e.g.
   `Glyphwork-1.5.0-mc1.21.11.jar`) on a Paper 1.21.11 server (Java 21).
2. In `plugins/Glyphwork/config.yml` set `pack.url` to an address the players can reach: either the
   built-in server (open `pack-server.port`, e.g. `http://your.host:8765/{sha1}.zip`) or your own
   web server with `pack.hosting: external`. Then `/glyphwork reload`.
3. `/glyphwork test` opens the demo, `/glyphwork menu example` the example YAML menu (`beispiel` on German servers)
   ([docs/menus.md](docs/menus.md)).

**Languages:** Glyphwork's own messages, dialogs and command words come in English and German
(`/glyphwork display` = `/glyphwork darstellung`). With `language: auto` (default) every player gets
their game language, others `fallback-language` (en). Texts live in `plugins/Glyphwork/lang/*.yml`
(MiniMessage); change any of them, or add a language as `lang/<code>.yml`, then `/glyphwork reload`.
Menus, the demo and the example plugin are content and stay as written.

## Use it from your plugin

`plugin.yml`: `depend: [Glyphwork]`. Compile against `glyphwork-api-<version>.jar` from the same
release (do not shade it; the classes come with the Glyphwork plugin), e.g. with Gradle:

```groovy
dependencies {
    compileOnly files('libs/glyphwork-api-1.5.0.jar')
}
```

Then build scenes as shown in [docs/api.md](docs/api.md). Changes: [CHANGELOG.md](CHANGELOG.md).

**Compatibility:** from 1.0 on the API keeps working across minor versions (1.x); breaking changes
come only with 2.0. Two exceptions are marked in the code: `@ApiStatus.Experimental` (may still
change in a minor version: tabs, scroll panes, sections, segments, steppers, tables, badges, charts, big heads, text styles, item tooltips, the own plain
view, `redrawAfter`, picture sizes, `redraw`, `openScene`, close reasons, `preloadHeads`) and `@ApiStatus.Internal` (getters Glyphwork's renderer reads; do not call
them). New element types, form fields and display modes may be added, so give a `switch` over
them a default branch. The same promise holds for the YAML menu format and `config.yml`; renamed
keys keep working with a hint in the log. Features added after 1.0 are marked *since 1.x* in the
docs, and the menu designer can be set to the version your server runs.

A complete example plugin is in [example/](example/): `/trader` opens a small trader with item
icons, amount buttons, a text prompt, a buy button that is only active when the player can pay, and
an options screen for the display mode. It builds as `glyphwork-example-<version>.jar` (also
attached to each release from 0.5.0 on); put it next to Glyphwork to try it.

## How it works (as verified against the 26.3 client)

- **x (P1):** font `glyphwork:space` maps private-use chars to advances of +-2^k px; any offset is a
  combination of them. All frames are layered on the **first text line** in paint order.
- **y (P2):** frames are drawn on the first text line; one font per pixel row (`glyphwork:y<N>`,
  N below the tallest menu, at least `pack.min-height`) registers every glyph sheet with `ascent = 7 - N`, so their paint order is exact.
  Text goes on the text line it falls into, with 9 fonts (`glyphwork:t0..8`) that re-register the
  vanilla text textures (`ascii.png` etc., not shipped) shifted by the remainder. Those textures are
  large and every font loads them again, so text gets only 9 fonts; text lines come after the first
  line, so text is always on top of frames. The pack depends only on the skin, not on the scenes.
  Empty lines make the text widget tall enough to receive clicks.
- **Clicks (P3):** the 26.3 client (`ActiveTextCollector.ClickableStyleFinder`) hit-tests each glyph
  against its *drawn* box (space glyphs: their line box) and the **last** glyph under the cursor that
  has a click event wins. So a sprite with a click event is clickable exactly where it is drawn, and
  glyphs without events (text labels, decorations) never block clicks. Invisible hitboxes are 8 x 8
  glyphs of alpha-1 pixels: the client does not draw them (alpha < 0.1) but they count for clicks. The line-binding problem from
  the original recipe does not apply to 26.3 (26.1.2, 26.2 and 1.21.11 behave the same in tests; 26.1 and 26.1.1 have the same client code as 26.1.2). `src/test/java/de/flyingfinger/glyphwork/M0HitTest.java` replays this logic.
- Text clicks in a dialog body run with the dialog's `afterAction`; we use `NONE`, so the screen
  stays open and the server answers with a re-rendered dialog.
- Bitmap advance = rightmost non-transparent column + 1 (same rule as the client).

## Skins

Frames (panel, button, slot ...) are autotiled from tiny A2 sheets, so any shape of cells joins
seamlessly. Three skins are built in and exported to `plugins/Glyphwork/themes/` on start:
`vanilla` (default), `dark` (light text) and `parchment`; pick one with `theme:`
in `config.yml`. Own skins go next to them. Format: [docs/skin-format.md](docs/skin-format.md), which
also shows how to give the warning button next to dialog titles your own picture and text.

![Built-in skins](docs/img/skins.png)

## Skin editor

`editor/` is a standalone browser tool (plain HTML/JS, no build step), online at
https://flyingfinger1.github.io/Glyphwork/ ([guide](docs/skin-editor.md)), for drawing skins in the A2
format:

- **Paint in the window:** draw directly on a sample window of any shape; every pixel maps to its
  A2 quarter, so one stroke changes all places that use it (hover highlights them).
- **Generator:** outline, round corners, light/shadow width and color, fill, with presets for
  window, button and slot, as a starting point for hand painting.
- Pixel tools on the A2 sheet with a quarter overlay that names each part, optional mirroring.
- Live preview of any cell shape (with tint), all 47 generated tiles.
- **Demo scene:** the plugin's `/glyphwork test` screen rendered with the skin, clickable
  (own pixel font; the Minecraft font is not shipped).
- **Seams:** the 40 quarter transitions that are not neighbours in the A2 sheet, magnified, plus
  a test shape that contains all 68 possible transitions.
- Palettes: vanilla GUI colors, Minecraft text colors, own palette.
- ZIP import/export in exactly the folder layout the plugin loads; autosave in the browser;
  German and English UI.

```bash
py -m http.server 5280 --directory editor
```

Then open http://localhost:5280. `node tools/editor-parity.mjs` (after `./gradlew test`) checks that
the editor's JavaScript builds the same tiles as the plugin.

## Build & test

```bash
JAVA_HOME="/c/Program Files/Java/jdk-25.0.3" ./gradlew build
```

The tests replay the client's layout and hit test and write previews of the demo and the example
trader to `build/preview/` (text shown as bars).

`tools/extract_vanilla_text.py <client.jar> src/main/resources/vanilla_text.json` regenerates the
vanilla char grids and advances when Minecraft changes its fonts.


## Credits & licensing

- The technique (one `plain_message`, negative-space glyphs, one font per vertical shift, served
  resource pack) goes back to a public description by a developer in the
  PaperMC Discord. Glyphwork is an independent implementation; no code or assets were taken from it.
- Glyphwork's own code is MIT-licensed (see [LICENSE](LICENSE)).
- `src/main/resources/vanilla_text.json` holds character grids and glyph widths read from
  Minecraft's font data. It is not covered by the MIT license; it is Mojang's data and only
  references the client's own textures (no Minecraft textures are shipped).
- `src/test/resources/fonts/PixelifySans.ttf` (Pixelify Sans, for the font tests only, not in
  the plugin jar) is under the SIL Open Font License 1.1, see the license file next to it.
