# Attachment interface — artwork, templates and settings

Everything the Attachments screen draws lives in this mod's own namespace
(`assets/arg_weaponry/textures/gui/attachments/`). This folder holds the tools that produce it and the
editable source templates you can open in Illustrator or VectorCraft.

```
docs/gui-textures/
├── generate_attachments_gui.py     runtime PNG generator (the shipped artwork)
├── attachment_templates.py         builds .svg/.ai/.vectorcraft templates and verifies them
├── attachments-source/             editable templates (the same tree also ships in the jar)
│   ├── MANIFEST.md                 per-asset table: runtime sheet, size, layers, silhouette match
│   ├── panels/                     main background, header, footer, sidebar, list, details
│   ├── slots/                      normal, hovered, selected, empty, equipped
│   ├── icons/                      stock, scope, grip, muzzle, barrel, magazine, accessory, empty, preset, check
│   ├── decorations/                wordmark, accent, dividers, slashes, keycaps, indicators, background tile
│   └── badges/                     equipped, selection, category
└── README.md                       this file
```

The same templates also ship inside the mod at `assets/arg_weaponry/textures/gui/templates/`, because the
source documents belong on the mod's own resource location. The script writes both copies in one run, so they
cannot drift apart.

## 1. What each asset is, and where it goes at runtime

| Template | Runtime texture | Size (export resolution) | Used for |
|---|---|---|---|
| `panels/main-background-panel` | `textures/gui/attachments/panels/panel.png` | 256 × 256 | The connected surface behind the header, the cards and the footer. |
| `panels/header-panel` | `panels/header.png` | 256 × 128 | The title band; the wordmark, title and weapon chip are text drawn by the game. |
| `panels/footer-control-bar` | `panels/footer.png` | 256 × 128 | The bar behind the keycaps. |
| `panels/slot-sidebar-panel` | `panels/card.png` | 256 × 256 | The card behind the attachment-slot list. |
| `panels/attachment-list-panel` | `panels/card.png` | 256 × 256 | The card behind the available attachments (same sheet as the sidebar). |
| `panels/information-details-panel` | `panels/card.png` | 256 × 256 | The lower part of the attachment card; a region of the card sheet. |
| `slots/slot-normal` | `slots/slot_normal.png` | 256 × 128 | A row at rest (slot list, attachment list, preset chips). |
| `slots/slot-hovered` | `slots/slot_hover.png` | 256 × 128 | The row under the pointer. |
| `slots/slot-selected` | `slots/slot_selected.png` | 256 × 128 | The selected row: bright frame, violet wash, two clipped corners. |
| `slots/slot-empty` | *(variant)* | 256 × 128 | Empty-state row; the "No Attachment" label is drawn by the game. |
| `slots/slot-equipped` | *(variant)* | 256 × 128 | Occupied row; the installed name and icon are drawn by the game. |
| `icons/icon-*` | `icons/<name>.png` | 256 × 256 | Category icons (stock, scope, grip, muzzle, barrel, magazine, accessory, empty, preset, check) plus the `chevron` used by the rows, the back button and the weapon selector. |
| `decorations/arg-logo` | `decorations/logo.png` | 415 × 160 | The ARG wordmark in the header. |
| `decorations/accent-lines` | `decorations/accent.png` | 256 × 16 | The violet underline below the title. |
| `decorations/dividers` | `decorations/divider.png` | 256 × 8 | The hairline between two sections. |
| `decorations/slash-decorations` | `decorations/slashes.png` | 128 × 128 | The `///` marks beside the branding. |
| `decorations/keycaps` | `decorations/key_chip.png` | 128 × 64 | The keycap of every control and of the weapon chip. |
| `panels/preview-frame` | `decorations/preview_frame.png` | 256 × 256 | The frame around the attachment's 3D preview. |
| `decorations/scrim` | `decorations/scrim.png` | 256 × 8 | The wide horizontal falloff that darkens the world on the interface's side of the screen. Drawn stretched, under every surface, so the first-person weapon stays untouched. |
| `decorations/interface-indicators` | *(variant library)* | 64 × 64 | The slider rail/knob and the stat arrows at a readable size. |
| `decorations/background-texture` | `panels/backdrop.png` | 256 × 256 | The technical tile repeated behind the interface. |
| `badges/badge-equipped` | `attachments/badge.png` | 128 × 64 | The "EQUIPPED" tag. |
| `badges/badge-selection` | *(variant)* | 128 × 64 | An alternative, quieter selection marker. |
| `badges/badge-category` | *(variant)* | 128 × 64 | A neutral category tag. |

## 2. How the sheets are sliced

Every surface is a nine-slice whose frame is authored at four texels and drawn at one pixel, which is what
keeps the borders a hairline at any GUI scale:

| Sheet | Drawn corner (`destCap`) | Authored corner (`sourceCap`) |
|---|---|---|
| `panels/panel`, `panels/card` | 3 px | 12 texels |
| `panels/header`, `panels/footer` | 3 × 3 px | 12 × 12 texels |
| `slots/slot_*` | 4 px | 16 texels (holds the clipped corner) |
| `attachments/badge`, `decorations/key_chip` | 2 px | 8 × 8 texels |

Those numbers live in `AttachmentGuiAssets` (`PANEL_SLICE`, `ROW_SLICE`, …) and are asserted by
`AttachmentGuiAssetTest`, which also fails if a corner pixel of a surface sheet is transparent — the guard
against a radius creeping back in.

## 2a. Who draws which border

Every visible edge in the interface is drawn exactly once, by the surface it belongs to. `AttachmentGuiRenderer`
takes an `Edge` set for each nine-slice: cap patches on an edge that is not named are skipped, while the middle
patches - the fill - are always drawn. `AttachmentScreen#drawSurfaces` is the single place where that policy
lives, and it reads:

| Surface | Edges it owns | Why |
|---|---|---|
| the outer panel | all four | it is the frame of the whole block |
| the header band | bottom only | its other three edges are the panel's |
| the configuration column | left only | the one boundary it shares with the sidebar |
| the details box | none (plus one `divider` hairline above it) | the separator from the option list, nothing more |
| the control bar | all four | it is a separate bar under the block |
| a row / keycap / badge | all four | each one is its own card and owns its own outline |

Two rules follow from this and are worth keeping if you add a surface: an inner surface never outlines the edge
it shares with its parent, and the violet treatment is reserved for the selected row - everything else uses the
neutral frame.

### Border thickness is a property of the sheet, not the code

A nine-slice maps a source cap onto a destination cap. For the frame to land as exactly **one design pixel** at every
gui scale and every element scale, the stroke has to be authored at `sourceCap / destinationCap` texels:

| Sheet | Source cap | Destination cap | Stroke that yields 1 px |
|---|---|---|---|
| `panels/panel`, `panels/header` | 12 | 3 | 4 texels |
| `panels/row*` | 16 | 4 | 4 texels |
| `decorations/key_chip` | 8 | 2 | 4 texels |
| `decorations/badge` | 8 | 2 | 4 texels |

The keycap sheet was drawn at three texels for a long time, which lands on three quarters of a pixel and reads as a
soft, uneven edge next to every other control - the fix was in the artwork, not in the renderer. When you change a
stroke, change it in `generate_attachments_gui.py` and its template together.

### The material is one field, not two

`panels/backdrop.png` is repeated by `AttachmentGuiRenderer.tiled`, and the block and the control bar share **one grid
origin** (`layout.panel()`'s corner). Repeating each rectangle from its own corner restarts the pattern at the gap
between them, which is visible as a discontinuity in an otherwise continuous material; with a shared origin both
rectangles are cut out of the same field. The tile is always drawn at its authored size, so nothing is stretched, and
the tile itself is generated modulo its edge so a boundary samples correctly rather than showing a seam.

## 3. Layers you can edit safely

Every document is layered the same way:

* **Background** - the flat fill. Safe to edit: colour, or replace it with a gradient. Keep the alpha below
  about 0.95 so the world stays visible behind the interface.
* **Inset line** - the thin inner line. Safe to edit: colour and alpha. Keep it 1 px wide and 12 texels in.
* **Frame** - the outer hairline. Safe to edit: colour and alpha. **Keep it at the sheet edge and keep it 1 px
  after downscaling**, or the nine-slice will look thick.
* **Silhouette / Wordmark / Divider / Badge fill / Badge frame** - the artwork itself. Safe to edit freely;
  keep the drawing inside the artboard.
* **Slots**: `slot-selected` is the only sheet with clipped corners (top-left and bottom-right). Keep the cut
  smaller than the 4 px cap or it will straighten out when the slice stretches.
* **Icons**: keep strokes at least 6 texels wide at 256 so they survive being drawn at 9-16 px on screen.

Elements that should stay aligned or share dimensions:

* `panel`, `card`, `header` and `footer` share the same 4-texel frame, and **only** that frame: they carry no
  inner hairline, because a second line a few texels inside the frame reads as a doubled border once a card is
  drawn inside a panel. Which edges each surface actually draws is the screen's decision - see section 2a.
* All three row states share one artboard size (256 x 128) and one frame position, so a row never jumps when
  the selection moves.
* `badge` and `key_chip` share their 8-texel frame and 2 px cap.
* All icons share the 256 x 256 canvas and stay inside a 22-texel margin.

Do **not** change the canvas size of a sheet unless you also update its `Slice` in `AttachmentGuiAssets` (and
its assertion in `AttachmentGuiAssetTest`). Transparency is required everywhere except the fills you
deliberately make opaque.

## 4. Exporting a transparent PNG

1. Open the template in Illustrator (`*.ai`) or VectorCraft (`*.vectorcraft`); the SVGs are the interchange
   copies and open in both.
2. Select the artboard you are exporting (each document has one artboard per state; the empty/equipped and
   selection/category variants are separate artboards inside their documents).
3. Turn off the layers that do not belong to that state, and export one artboard at a time for variants.
4. Export with a **transparent** background at **1x the artboard size** - the artboards are already authored
   at the final resolution in the table above. Do not upscale or downscale.
5. Save as PNG-24 with alpha (no palette, no matte, no interlace).
6. Name the file exactly as the runtime texture: `panel.png`, `slot_selected.png`, and so on.
7. If your export adds a thin white or black matte, crop it: the frame must touch the artboard edge.

## 5. Replacing a runtime asset (no Java, no rebuild)

1. Drop the PNG into the matching folder under
   `common/src/main/resources/assets/arg_weaponry/textures/gui/attachments/`.
2. Keep the file name; it is the texture identifier.
3. Restart the client, or press `F3 + T` to reload resources.
4. If you changed a **size**, edit the matching `Slice` constant in `AttachmentGuiAssets` (and its test) -
   that is the only code change a re-sized sheet needs.

A content pack cannot override these sheets: they live in the mod's own namespace on purpose, so a pack can
never repaint the interface.

## 6. The settings the screen owns

All of them live in `config/arg_weaponry.json` under `attachments_ui`, and all of them are also editable in-game
from the small sliders button in the slot card's title band (`DISPLAY SETTINGS`):

```json
"attachments_ui": {
  "scale": 1.0,
  "element_scale": 1.0,
  "texture_opacity": 0.2,
  "background_opacity": 1.0,
  "element_opacity": 1.0,
  "font": "minecraft",
  "sound_volume": 0.7
}
```

* `scale` - `0.5` to `2.5`, and additionally clamped to what the window can hold (the in-game slider stops at
  "exactly fits"). The interface is laid out **once** on a fixed design canvas (540 design units tall, width
  following the window's aspect) and that whole canvas is drawn through a single pose scale, so every panel,
  border, icon, glyph, gap and keycap changes together and the composition is identical at every scale. The
  pointer is mapped back through the same factor, so a click always lands on what it is drawn on. This is the
  global zoom: how large the finished interface appears on screen.
* `element_scale` - `0.75` to `1.25`, default `1.0`. **How large the components are relative to the design
  canvas.** Unlike `scale` this is an input of `AttachmentPanelLayout`, not a pose multiplier: the margins, the
  header and control bars, the navigation band, the card heights, the paddings, the title bands, the selector and
  the typographic sizes are all computed from it, so a larger value gives genuinely roomier cards, thicker
  borders, bigger icons and larger text inside the same canvas - fewer rows fit, nothing is stretched. `1.0` is
  the reference composition. The panel share grows with it too, capped at `AttachmentPanelLayout.ELEMENT_WIDTH_CAP`
  so the weapon keeps its side of the screen.
* `texture_opacity` - `0` to `1` (the slider stops at `0.8`). How much of `panels/backdrop.png` reaches the
  screen. `0` removes the material entirely. It fades the *material* only.
* `background_opacity` - `0` to `1` (the slider stops at `0.8`), default `1.0`. How much of the interface's own
  dark surfaces reaches the screen: the panel, the header band, the footer bar and the configuration card. It is
  applied to those four blits alone, so labels, icons, borders, the selection glow and the first-person weapon
  keep their own opacity while the world shows through the panels. Independent of `texture_opacity`.
* `element_opacity` - `0.01` to `1.0` (the slider runs the whole range, one percent to one hundred), default `1.0`
  (the elements are as authored).
  How much of the interface's **own elements** reaches the screen: the slot and option cards, the keycaps, the
  icons and the wordmark, the equipped badge, the selection highlights, the sliders and the decorative rules.
  It is applied per element, in the renderer, on top of the transition fade - never to a panel, never to the
  backdrop material, and **never to text**: a player can quieten the furniture and still read every label at full
  strength. Independent of `texture_opacity` and `background_opacity`, and live while the slider is dragged.
* `font` - `minecraft` (default) or `arg_custom`. Which face this screen draws with; see section 8. It is
  screen-local: no other screen, HUD element or tooltip reads it, and the game's own font is never modified.
* `sound_volume` - `0` to `1`, default `0.7`. A share of this screen's authored cue volume. Minecraft's global
  sound slider is never touched.

Every setting is independent: each is clamped on its own, each is written on its own, and a change to one never
rewrites the others. Five separate axes, and none of them borrows from another:

| Setting | What it moves |
| --- | --- |
| `scale` | the whole composition, as one pose multiplier |
| `element_scale` | the components' dimensions, inside the design canvas |
| `texture_opacity` | the material behind the panels |
| `background_opacity` | the large dark surfaces: panel, header, footer, configuration card |
| `element_opacity` | the interface elements: cards, keycaps, icons, badges, highlights, rules |
| `sound_volume` | this screen's cues |
| `font` | the face this screen measures and draws with | Both scales are applied together - `final geometry = layout(element_scale) x scale` - so the
component size and the overall zoom can be dialled in separately. Files written before `element_scale` existed
load with the default, and any out-of-range or wrongly typed value falls back to the bounds instead of breaking
the interface.

### Bundled defaults, player preferences and the file on disk

Three things are easy to confuse, and only one of them ships:

| Concept | Where it lives | Who owns it |
| --- | --- | --- |
| **Bundled defaults** | the `DEFAULT_ATTACHMENTS_*` constants in `ArgConfig` | the project. Changing a constant changes what a *new* installation starts with, and what a missing or unreadable key falls back to |
| **Player preferences** | `config/arg_weaponry.json`, written on every change | the player. Never overwritten by an update: each key is read on its own, so a file written by an older version - or by a player who moved every slider - keeps every value it already has |
| **Generated file** | that same `config/arg_weaponry.json` | nobody, at build time. No development copy is shipped; `fabric/runs/client/config/arg_weaponry.json` is a throwaway created by running the client and is not part of the mod |

So: to change the defaults a player receives, change the constants (`ArgConfig.DEFAULT_ATTACHMENTS_*`) - they are
the single source of truth, asserted by `ArgConfigAttachmentsUiTest.theNewSettingsHaveDocumentedDefaults` and
`theElementOpacityIsItsOwnIndependentShare`. Do **not** edit a run directory's config to "set the defaults"; that
file is a local development artefact and disappears with `gradlew clean`.

### The settings panel's own layout rules

The popover under the ATTACHMENT SLOTS heading is a panel in its own right, and it follows the same discipline as the rest of
this folder:

* **One block per setting, in this order:** `GLOBAL SCALE`, `ELEMENT SCALE`, `TEXTURE OPACITY`, `BACKGROUND OPACITY`,
  `SOUND VOLUME`, `ELEMENT OPACITY`, `FONT`. The font selector is a section of its own at the bottom - a full gap above it, its
  own caption, its own framed control - and it is separated by space rather than by a rule, because the panel already has one
  frame and a second line inside it is decoration.
* **Every block is the same three lines:** the name on the left, the value right-aligned on the same baseline, and a rail
  directly beneath them. Both strings are drawn at caption size (one element scale), so the six blocks read as one column of
  names and one column of values instead of two sizes of text at two heights.
* **The rail is thin and the thumb is compact**, and every slider uses the same numbers: a two-pixel track, the violet part
  showing how much of the range is in use, and a short lavender thumb centred on it. No groove, no glow, no second line.
* **The geometry is computed, not hand-placed.** `settingsContentHeight()` sums the blocks, `settingsPanelHeight()` caps that
  at what the slots card can hold, and `settingsGap()` hands the leftover room to the six gaps - so a small window compresses
  the spacing instead of pushing the font section out of the card. Every block is positioned from that arithmetic, which is
  why nothing can overlap or escape at any element scale.
* **The rhythm is font-independent.** The label bands come from `settingsLineHeight()` - the vanilla line height scaled by the
  element scale - not from the live font's line height. The two faces have different ones, so a popover laid out from the live
  metric would change height the moment the font changed, moving the control the player had just clicked. Text is centred in
  its band with its own metrics instead.
* **A slider's clickable strip is its whole block**, caption included, so the pointer does not have to find a two-pixel rail.
  The value mapping only reads the x, so a taller strip changes nothing about how the value moves.
* The font control's border is four hairlines drawn with `fill`, not a nine-slice: at that width the keycap sheet's rounded
  corner and its stroke land on the same pixel and read as a doubled edge, while a hairline is exactly one pixel at every
  scale. It is drawn through `elementColour(...)` so it dims with `element_opacity` like every other element.

## 7. Rebuilding the artwork and the templates

```bash
python3 docs/gui-textures/generate_attachments_gui.py    # runtime PNGs
python3 docs/gui-textures/attachment_templates.py        # templates + verification + MANIFEST.md
```

The template script parses every document it writes (SVG as XML, `.ai` as a PDF with one page per artboard
and one optional-content group per layer, `.vectorcraft` as a VectorCraft document), then rasterises each
document and compares it with the shipped PNG. The comparison is a *silhouette* match with a 2 px tolerance
plus a palette distance, because the shipped sheets are supersampled rasters with soft edges; the numbers for
every asset are in `MANIFEST.md`.

## 8. The bundled typeface (and why it is not a font JSON)

`arg_custom` draws the interface with a bundled sans-serif face shipped at
`assets/arg_weaponry/fonts/attachments/arg_attachments.ttf` (Noto Sans SemiCondensed Bold, OFL-1.1 - the licence
travels beside the file as `arg_attachments.ttf.txt` and is readable at start-up through
`AttachmentFonts.licence()`).

**It is deliberately not loaded as a `assets/<namespace>/font/*.json` definition.** A font definition is resolved
through the `ResourceManager`, which is the resource-pack stack: however unique the identifier is, any pack loaded
above this mod can shadow the JSON or the `.ttf` and silently change the typeface of this mod's own interface. So
`AttachmentFonts` reads the bytes from the mod's class loader (`getResourceAsStream`, which only ever sees the mod
jar), builds the FreeType face and the glyph atlas in memory, and hands the resulting `Font` to this screen alone.
No resource pack can reach any step of that chain, and the game's global font is never touched.

Two consequences worth knowing:

* The face is rebuilt after every resource reload (both loaders call `AttachmentFonts.invalidate()` from their
  client reload listener), because its glyph atlas lives in a texture and a reload replaces every texture.
* If the face cannot be loaded for any reason the screen falls back to the game's font and logs one warning. A
  typeface is presentation, never a prerequisite for the interface working.

The metrics are chosen against the vanilla font. Two separate numbers are in play and they do different things:

* **Ten pixels is the logical size.** It is what the glyph *metrics* are expressed in, so the cap height, the
  ascent and the line height match the game's own font and the composition keeps its proportions when the mode is
  switched. Changing it would move every baseline in the interface.
* **Eight-times oversampling is the rasterisation resolution.** `AttachmentFonts.OVERSAMPLE` makes the provider
  build the atlas at eighty pixels to the em and then sample each glyph back down by the same factor. Metrics are
  untouched; only the atlas gets finer. This is the difference between drawing crisp edges and resampling a
  ten-pixel bitmap through the design-canvas scale, and it is why the face at four-times looked soft at small
  sizes: the text lands at seven to eleven screen pixels, so the glyph had barely a texel per pixel to sample.
  Do not "fix" softness by enlarging the logical size - that stretches the layout with it.

### Switching modes is one-way-safe

`recomputeLayout()` re-resolves the face **from the game's own font** on every frame:

```java
uiFont = AttachmentFonts.resolve(font);
```

and never from `uiFont` itself. Resolving from the cached value is subtly fatal: in `ARG_CUSTOM` the call returns
`uiFont` itself, and on the way back the mode check passes the argument through - which is already the bundled
face - so the screen never returns to the game's font. Both directions are covered by the capture harness, which
toggles the mode twice and writes `08-font-custom`, `09-font-default` and `10-font-custom-again`.

The settings popover also lays its rows out from `settingsLineHeight()` - the vanilla line height scaled by the
element scale - and not from the live `bodyLineHeight()`. The two faces have different line heights, so a popover
built from the live metric would change height the moment the font changed, moving the font control out from
under the pointer that had just clicked it.

## 9. Verifying the composition in game

The screen has a development-only capture harness, `AttachmentUiCaptureHarness` (in
`common/.../client/dev/`). It is inert unless a system property is set, exactly like the grip harness, so it
never runs for a player:

```bash
./gradlew :fabric:runClient \
    -PargQuickPlay="New World" \
    -PargWindow="1672x941" \
    -PargAttachmentCapture=/tmp/attach-capture
```

* `-PargQuickPlay` joins that save directly (unchanged, see `fabric/build.gradle`).
* `-PargWindow="<width>x<height>"` opens the window at that size, so a capture can be compared pixel for pixel
  with a reference drawn at the same resolution. Inert unless passed.
* `-PargAttachmentCapture=<directory>` arms the harness (`-Darg_weaponry.attachment_capture`). It equips the
  shipped M100 with the shipped suppressor on the muzzle connector and the shipped scope on the scope
  connector, opens the screen through the production entry point, waits for the open sequence, and writes one
  PNG per navigation step (`01-open.png`, then one per arrow-key step) into that directory, followed by
  `07-closing`, `07-empty-slot`, the font walk (`08-font-custom`, `09-font-default`,
  `10-font-custom-again` - the mode is toggled through `AttachmentGuiPreferences.setFontMode`, the same
  entry point the control uses, because the round trip is what proves switching works in both directions)
  and `11-settings-open`, the popover with all six sliders and the font control visible. The font walk and
  the popover are development aids: the first writes no production state, the second sets a private field
  through reflection and reports it if that ever stops working.

The capture is the *shipped* interface - layout, artwork, text and animation all through their real code paths -
which is what makes it a valid check of this folder's artwork. Two things must be true before a capture means
anything: the run's `config/arg_weaponry.json` must hold the reference composition (`scale 1.0`,
`element_scale 1.0`, `texture_opacity 0.2`, `background_opacity 1.0`, `element_opacity 1.0`,
`sound_volume 0.7`, `font "minecraft"`), and the window must be the reference's own size. Element opacity is
a separate axis, so a `1.0` here is what makes a capture comparable with an earlier one: set it to anything
else and the keycaps, cards and icons dim while the labels do not.

The screenshots from the polish pass are kept beside this document in `captures/`: `01-open`,
`02-font-custom` / `03-font-default` / `04-font-custom-again` (the round trip), `05-settings-open`,
`06-empty-slot`, `07-element-opacity-35`, `08-element-1.25-global-0.85` and `09-long-text` - plus the settings
panel at two more element scales: `10-settings-element-1.25` and `11-settings-element-0.75-arg-font`.

## 10. What was not verified

Adobe Illustrator and VectorCraft were not launched - neither application is available in this environment.
The `.ai` files are genuine PDF 1.4 documents with optional-content groups (Illustrator opens each page as an
artboard and each OCG as a layer); the `.vectorcraft` files follow the document layout of VectorCraft's own
published example documents (`format: "vectorcraft"`, `version: 4`). Both were verified structurally by the
script, not by opening them in the applications.

The reference's typeface could not be shipped. Its metrics match Fira Sans Bold closely (measured ink-box
ratios: `ATTACHMENT SLOTS` 12.1, `ATTACHMENTS` 9.1, `Stock` 3.3, `Apply` 2.7 - Fira Sans Bold lands within 1 %
on all four), but Fira Sans ships here as CFF-outlined `.otf`, which Minecraft's TrueType-only font provider
cannot rasterise, and the available TrueType substitutes are 12-19 % wider per glyph. The interface therefore
draws with the game's own font at the reference's *cap heights*, which keeps every block the same size and
makes the strings a little wider than the reference's.
