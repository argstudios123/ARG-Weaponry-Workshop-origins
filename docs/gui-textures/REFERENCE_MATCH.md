# Reference match — measured, not impressionistic

The interface is a recreation of `refrence_mods/Minecraft Attachments Workshop UI.png` (and its nested-view
companion `Refrence Image.png`), both authored at **1672 × 941**. Every number below was measured out of the
reference PNG and out of an in-game capture of the shipped screen (`AttachmentUiCaptureHarness`, window
1672 × 941, `scale 1.0 / element_scale 1.0 / texture_opacity 0.2`). Both images are the same size, so the pixel
coordinates are directly comparable.

| Feature | Reference | Shipped screen |
|---|---|---|
| Panel left / right edge | 22 / 959 px | 24 / 945 px |
| Header band | 17 → 105 px | 24 → 108 px |
| Body bottom | ~814 px | ~814 px |
| Control bar band | 839 → 910 px | 842 → 908 px |
| Slot column rows: top, height, pitch | 164, 89, 92 px | 166, 86, 91 px |
| Selected slot row | 439 → 522 px | 436 → 528 px |
| Option card | 178 → 263 px | 166 → 250 px |
| Details box top | 562 px | 567 px |
| Panel fill | (23, 23, 30) | (22, 22, 30) |
| Configuration card fill | (26, 27, 30) | (25, 24, 32) |
| Row fill | (27, 27, 32) | (28, 28, 34) |
| Keycap interior | (39, 18, 57) | (35, 22, 53) |
| World scrim at the left edge | (56, 63, 82) | (63, 73, 96) |
| `ATTACHMENT SLOTS` ink box | 218 × 18 px | 300 × 19 px |
| `Stock` ink box | 63 × 19 px | 55 × 19 px |
| Details title ink box | 203 × 24 px | 227 × 25 px |
| Footer label ink box | 52 × 20 px | 61 × 19 px |

Structure and colour are within a few percent everywhere. The one systematic difference is **glyph width**:
the reference's typeface is a Fira-Sans-like grotesque whose ink-box aspect ratios (12.1 / 9.1 / 3.3 / 2.7 for
`ATTACHMENT SLOTS` / `ATTACHMENTS` / `Stock` / `Apply`) match Fira Sans Bold within 1 %, while the game's own
font is 12-19 % wider per glyph at the same cap height. Fira Sans is not shippable here (the packaged `.otf`
is CFF-outlined and Minecraft's `ttf` font provider only rasterises TrueType outlines), so the screen matches
the reference's *heights* and lets the strings run wider. Swapping in a TrueType Fira Sans later would land the
widths as well; the texture-metrics test and every draw call already read their sizes from one place
(`AttachmentScreenTheme`).

## Known deviations, in order of visibility

1. **Typeface** — as above.
2. **Nested mode** — the reference replaces the option list with the installed attachment's child slots
   (`ATTACHMENT SLOTS (HWS EXPS3)`, `2 SLOTS`). This screen keeps its own nested navigation (the child slots
   appear as indented rows in the left column, and the breadcrumb plus "Back to Weapon" appear on the
   configuration line) and only adopts the reference's heading and count wording. Restructuring navigation was
   out of scope for a visual pass and would remove a working input path.
3. **Content** — the shipped pack has one muzzle (the suppressor) and one optic (the DMR scope), so the rows
   read `arg_suppressor` / `dmr_default_scope` instead of the reference's marketing names.
4. **Scrim strength** — the shipped gradient is about 12 % lighter at the left edge than the reference's, which
   keeps the world readable while still framing the composition.

## Polish pass measurements (in game, 1672 x 941)

All of the following were measured out of real captures of the shipped screen, not out of a mock-up.

| What | Setting | Measured |
|---|---|---|
| Typeface switch | `font = minecraft` | `Stock` ink box 63 x 19 px, title 261 x 24 px |
| | `font = arg_custom` | `Stock` ink box 60 x 21 px, title 283 x 24 px, same baseline |
| Surface opacity | `background_opacity = 1.0` | configuration card mean luminance 51.3 |
| | `background_opacity = 0.45` | card mean 76.5, while the glyph pixels are **identical** (1638 px, mean 236.0) |
| Opening transition | first frame after the screen opens | interface still effectively transparent (card region mean 124.6, i.e. the world shows through) |
| | after the transition | card mean 51.3, panels in their final position |
| Closing transition | 2 ticks into the close | card mean 86.9 and rising (fading out), screen gone 4 ticks later |
| Slot card alignment | four cards, one selected | name and status line share a baseline across cards; the text block sits within ~2 design units of the card's centre on every card |

The custom face is Noto Sans SemiCondensed Bold (OFL-1.1), rasterised at 10 px with 4x oversampling, which is the size at
which its cap height matches the vanilla font's: switching modes changes the letterforms, not the composition.
