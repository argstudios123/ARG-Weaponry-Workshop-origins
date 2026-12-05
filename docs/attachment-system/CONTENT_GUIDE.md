# ARG Attachment System — Content Guide

Everything in this guide is content: JSON files and Blockbench bones. No Java and no registration is needed for a new
attachment, a new category, a new connector or a new group.

* Definitions live in `assets/<namespace>/weapons_registry/attachments/<category>/<name>.json`.
* Geometry lives in `assets/<namespace>/models/...`, atlases in `assets/<namespace>/textures/...`.
* Comments and trailing commas are allowed (the pack reader is a JSONC reader), but every example below is plain valid
  JSON so it can be pasted as-is.

---

## 1. A complete definition (the shipped DMR scope)

```json
{
  "attachment_name": "dmr_scope",
  "attachment_id": "arg_pack:dmr_scope",
  "type": "Attachment",
  "attachment_category": "scope",
  "attachment_groups": ["arg_scope_default"],
  "attachment_model": "arg_pack:attachments/scopes/sassy_dmr_scope",
  "attachment_texture": "arg_pack:attachments/scopes/sassy_dmr_scope",
  "attachment_description": "A magnified optic with an illuminated reticle.",
  "advanced_features": [
    {
      "feature_type": "Aiming",
      "zooming_levels": [1, 4, 8]
    },
    {
      "feature_type": "scope_view",
      "scope_overlay_texture": "textures/gui/dmr_scope_overlay.png",
      "overlay_bone": "scope_overlay",
      "aperture_bone": "scope_aperture",
      "aperture_ring_bone": "scope_aperture_ring",
      "parallax": true
    }
  ]
}
```

## 2. Properties

| Property | Required | Meaning |
| --- | --- | --- |
| `attachment_name` | **yes** | The display name, also used by the screen and the information panel. |
| `attachment_id` | recommended | The authoritative identity, `namespace:path`. `attachment_Id` is accepted as an alias; when both are present the lower-case one wins and the duplicate is reported. Without it the file identity (`<namespace>:attachments/<folder>/<file>`) is used and a warning is produced. |
| `type` | no | `Attachment` (the only type this build knows). Any other value rejects the definition instead of guessing. |
| `attachment_category` | no | A logical category. Defaults to the folder the definition is in (`attachments/muzzle/x.json` → `muzzle`), or `general`. |
| `attachment_groups` | no | Free-form group identifiers. `attachment_tag_groups` is accepted as an alias and the two lists are merged. |
| `attachment_model` | no | The geometry resource. Defaults to the definition's own relative path (`attachments/muzzle/x`). |
| `attachment_texture` | no | The atlas. Same default. |
| `attachment_icon` | no | An optional thumbnail resource for tooling/future GUI artwork. |
| `attachment_description` | no | One line shown in the information panel. |
| `supported_attachments` | no | Ids this attachment accepts **on itself** (nested hosting). |
| `supported_attachment_tag_groups` | no | Groups this attachment accepts on itself. |
| `advanced_features` | no | The feature array; see section 5. |

Every property that is not listed is reported as unknown and ignored, so a typo is visible without breaking the pack.

## 3. Categories

The five default categories are `scope`, `magazine`, `underbarrel`, `barrel` and `muzzle`. They are defaults, not a
whitelist: `laser`, `thermal`, `tactical`, `launcher`, `charm`, `custom_optics` and anything else that matches
`[a-z0-9_.-]{1,64}` work exactly the same way.

```json
{
  "attachment_name": "thermal_camera",
  "attachment_id": "arg_pack:thermal_camera",
  "attachment_category": "thermal"
}
```

## 4. Connectors (Blockbench bones)

A connector is a **bone whose name starts with `ac_`** (the official prefix) or `am_` (the mount spelling the shipped
weapon models use). The rest of the name is the **slot name**:

| Bone | Slot | Where it belongs |
| --- | --- | --- |
| `ac_scope` | `scope` | on an attachment model: where the scope mounts |
| `am_scope` | `scope` | on a weapon model: the rail the scope goes on |
| `ac_scope_accessory` | `scope_accessory` | on an attachment model: an extra mount on that attachment |
| `ac_muzzle` | `muzzle` | the muzzle mount |

Rules:

1. An attachment can be installed on a slot when the **attachment model has a connector with that slot name**. That is
   what aligns the two models: the attachment's `ac_scope` is placed exactly on the weapon's `am_scope`.
2. A slot may also be named after a custom category: a bone `ac_thermal` accepts `"attachment_category": "thermal"`.
3. A host that explicitly lists an attachment (or one of its groups) in `supported_attachments` /
   `supported_attachment_tag_groups` accepts it even when the category and the slot name differ.
4. Nesting is the same rule again: an attachment with `ac_*` bones hosts attachments, at any depth.
5. **One connector carries one attachment.** The connector an attachment is mounted with belongs to that attachment, so
   it can never host another one. A host that should carry a nested attachment declares a *separate* connector for it -
   `ac_scope_accessory` below, not `ac_scope` again. That is what stops a second optic from being stacked on the first
   optic's own mount, and it is enforced on the server, in the list the screen shows, and for preset replays. The rule is
   the *slot name* (the connector's identity), never the category: a weapon with two rails simply declares two names.

```
Weapon
└── am_scope               → DMR Scope (its own ac_scope)
    └── ac_scope_accessory → Miniature Red Dot
        └── ac_thermal     → Thermal module
```

## 5. Advanced features

### 5.1 `Aiming` — magnification levels

```json
{ "feature_type": "Aiming", "zooming_levels": [1, 4, 8] }
```

* `zooming_levels` is required and is a list of **magnification factors** (`1` = no zoom, `4` = four times).
* The **first level is the default**: a weapon that has never been cycled aims at it. The remaining levels are reached
  with the `Cycle Scope Zoom` key (default **Z**, rebindable in Controls > ARG Weaponry), which wraps from the last level
  back to the first and does nothing for an optic with a single level.
* The selection belongs to the weapon stack **and the optic fitted to it**: two scopes on the same weapon keep independent
  selections, a different optic starts at its own first level, and the selection is remembered while the world is loaded.
  It is **not** saved with the item and does not survive leaving the world or restarting the game.
* A level that is not a usable factor (below `1`, above `50`, not a number, a duplicate) is dropped and reported; a
  feature with no usable level is dropped entirely.
* Only the optic **installed on the weapon** supplies the levels, and only the shallowest installed attachment with an
  `Aiming` feature counts. Replacing it with a weaker optic clamps the current selection into the levels the new one
  offers, so a level that no longer exists is never used.
* `scope_zooming` is accepted as a spelling of `Aiming` (same object, same validation), so a pack written with either name
  works; the feature it produces is always the magnification feature above.
* The factor narrows the **camera's** field of view with the exact optical relation
  (`tan(fov / 2) = tan(baseFov / 2) / factor`), eased with the weapon's own zoom curve, so `1x` is pixel-identical to not
  aiming and the aim transition passes through every level smoothly. The weapon itself is drawn at the unscaled hand field
  of view, so the optic keeps its authored size while the world behind it is magnified.

### 5.2 `scope_view` — the texture inside the optic

```json
{
  "feature_type": "scope_view",
  "scope_overlay_texture": "textures/gui/dmr_scope_overlay.png",
  "overlay_bone": "scope_overlay",
  "parallax": true
}
```

* `scope_overlay_texture` is **optional**. It may be a full identifier (`arg_pack:textures/gui/x.png`) or a bare path,
  which is resolved inside the attachment's own namespace. A leading `textures/` and the `.png` suffix are optional. Leave it
  out when the optic needs no artwork at all: the aperture (§5.2.1) and the ring (§5.2.2) are model geometry, so an optic
  with neither a vignette nor a reticle texture needs no texture here.
* `overlay_bone` is optional and defaults to `scope_overlay`, the bone the shipped scope model uses. The quad is drawn in
  that bone's frame, at the cube's own size, just **in front of** the face the player looks through (`maxZ + 0.02` model
  units).
* **That bone's own cube is not drawn.** A bone named by an overlay is a *reference plate*: its transform positions the
  quad and its cube's extent sizes it, but its geometry is skipped, so nothing opaque covers the lens - which is exactly
  what lets the world show through the optic. See §5.6. Do not delete the cube to "hide" it: without geometry the quad
  falls back to the bone pivot and a default square size.
* `aperture_bone` is optional and defaults to `scope_aperture`. Its geometry - and its children's - *is* the optical
  opening. See §5.2.1.
* `aperture_ring_bone` is optional and defaults to `scope_aperture_ring`. It names the visible border around the opening,
  which is fully drawn model geometry. See §5.2.2.
* `foreground_ring` is optional and defaults to `true`. When on, the border is lifted above the optical contents while the
  optic is aimed through (§5.2.2); when off, it always draws as ordinary geometry. An optic without the bone ignores it.
* `overlay_size` (optional) overrides the artwork quad's size, in model units (16 units = one block).
* The mask is drawn **only while aiming**, fading in with the same eased progress that brings the weapon onto the optic.
  A vignette authored for the eye behind the lens would otherwise hang as a dark plate on the optic at the hip. A `reticle`
  overlay follows the aim transition too by default (`reticle_visibility`, §5.3).
* `parallax` is optional and defaults to `false`. **It no longer moves the `scope_view` quad.** Lens artwork is painted on
  the optic, so it is pinned to the lens whatever this flag says - that is what keeps an installed scope's overlay attached
  to its tube while the camera moves. The flag is still parsed, so existing definitions keep loading, and the drifting
  reticle effect now belongs to a `reticle` overlay: declare one with `"parallax": true` and only the reticle moves, inside
  the aperture, while the vignette stays put. See §5.3 and §5.2.3.

### 5.2.1 `scope_aperture` — the shape of the optical opening

The reserved bone `scope_aperture` (or whatever `aperture_bone` names) declares **where the player can see the world**. It
is helper geometry: ARG reads it and never draws it.

Model it in Blockbench like any other group, around the bore:

```
sassy_scope
└── scope_aperture
    └── cylinder        ← any geometry; children are included
```

* **Any geometry works**: one cube, several cubes, one mesh, several meshes, or any mixture. A round bore, a rectangle, a
  hexagon, an octagon, a holographic window, an irregular polygon - the shape you model is the shape you see through.
* The group's **whole hierarchy** counts: every cube and every mesh under `scope_aperture`, including children, through
  their own position, rotation and scale. The mount and the bone chain are applied by the renderer, exactly as they are to
  the rest of the optic.
* All components combine into **one** opening. Overlapping cubes, shared boundaries, duplicate surfaces and internal edges
  are normal and cannot leave a hole, because the punch covers the union of what the group's silhouette encloses.
* A **hollow outline** works too: a bore modelled as a tube, a rim or a shell punches the area it encloses, not only its
  walls. So do concave shapes: the notch of an L stays closed.
* **The boundary is your geometry, exactly.** The opening is computed from the group's own triangles - never from a texture
  or a screen-sized grid - so a 64-segment authored circle is punched as 64 exact segments, at whatever resolution the screen
  happens to be. There is no fixed sample count to run out of: model a smoother curve and you get a smoother aperture, all the
  way down to the precision of your own vertices.
* The punch sits at the eye-side extreme of the optic, so everything inside the opening - the lens plate, the tube's inner
  walls, the eyepiece, the far end cap - is behind it and is not drawn. Nothing outside the opening is affected: the body,
  the rails, the turrets and the barrel beyond the optic draw exactly as authored.
* **Restrictions**: the group must enclose the area it describes - a solid, or an outline that closes. A single stray
  triangle, an open surface seen edge-on, or a group with no geometry at all produces no usable opening: ARG logs a warning
  naming the bone and leaves the optic opaque rather than inventing a shape. Keep the opening's helpers on this bone; a
  *sibling* bone is not part of it (that is what `scope_aperture_ring` is for).
* An **enclosed region counts as part of the opening**. That is what makes a ring-shaped `scope_aperture` open its middle
  instead of showing only its walls; the practical consequence is that a deliberate island inside the opening is punched too.
* Groups above a few thousand triangles fall back to using the projected triangles directly (still exact geometry, but a
  hollow outline will not open its interior); that is logged as a warning and is far beyond any real optic.
* No texture is needed: the group is never rendered.

### 5.2.2 `scope_aperture_ring` — the visible border

The reserved bone `scope_aperture_ring` (or `aperture_ring_bone`) is the physical edge the player sees around the opening.
Unlike the aperture it is **ordinary model geometry**: it is submitted with the rest of the optic, keeps its own texture and
UVs, and follows the full bone chain.

* It may be one cube, several cubes, a mesh, several meshes or a mixture, and it has no required shape. It does not have to
  match the aperture's outline.
* It is never used as the punch geometry, and ARG never generates it from the aperture's boundary: you author it.
* Author it *around* the opening, not across it. Anything it puts inside the aperture's silhouette is behind the punch and
  will not be drawn - which is what you want for a bezel, and not for a lens cover.
* **While aiming, the ring is drawn in the foreground.** Once the optic is being looked through, ARG submits this group (and
  everything below it) at a late submit order, with a depth-test-free pipeline, *instead of* its ordinary submission - so it
  paints over the lens artwork, the reticle and the world seen through the opening instead of behind them. This is a draw-order choice only: the
  meshes, positions, normals, UVs, texture, lighting and bone chain are exactly the ones you authored, and the ring is still
  never used as aperture geometry. At hip fire it draws as ordinary geometry again, so there is never a duplicate.
* Set `"foreground_ring": false` in the `scope_view` feature to keep the ring in the ordinary pass at all times. That is the
  only configuration; the default is on, and an optic without the bone is unaffected.
* A model without the bone simply has no border; nothing is reported and nothing crashes.

### 5.2.3 Which space each piece lives in

| Element | Bone | Space | May the camera move it? |
|---|---|---|---|
| Housing, body, rail | your own bones | optic | no - it is geometry |
| Optical opening | `scope_aperture` | optic | no - it is the punch |
| Visible border (hip fire) | `scope_aperture_ring` | optic | no - it is geometry |
| Visible border (aiming) | `scope_aperture_ring` | optic, foreground layer | no - same pose chain, drawn last |
| Lens artwork / vignette | `overlay_bone` | optic | no - **parallax never moves it** |
| Reticle without parallax | `reticle` | optic | no |
| Reticle with parallax | `reticle` | reticle | only the reticle drifts, clamped inside the lens |

Every one of those quads is built in its bone's own frame and submitted through that bone's pose chain, so they all inherit
the weapon's animation, the attachment mount and the ADS blend. Only the reticle may additionally be displaced, and that
displacement is computed in camera space and clamped to the lens, so it can never leave the aperture (§5.3).

### 5.3 `reticle` — a texture on any bone (the generic overlay)

```json
{
  "feature_type": "reticle",
  "reticle_overlay": "textures/gui/reticle_overlay.png",
  "overlay_bone": "reticle"
}
```

* This is the general overlay feature. It paints one texture on one bone of the model that declares it, and it is **not**
  attachment- or scope-specific: a weapon model, an optic, a grip or a future model feature uses the same shape, and a
  definition may declare several overlays (on different bones, or two on the same bone).
* `reticle_overlay` is required and accepts the same two spellings as `scope_overlay_texture`.
* `overlay_bone` is optional and defaults to `reticle`. **Any bone name works** - `dot`, `lens_glow`, `division` - because
  the renderer only looks the name up in the model.
* A `reticle` overlay is **not** an aperture: it is drawn on its bone and never cuts the model, so a reticle on a solid
  lens stays a reticle on a solid lens. Declare a `scope_view` when the optic should be see-through (§5.2).
* `overlay_size` (optional) sets the quad's edge length in model units; without it the quad takes the extent of the
  reference bone's own cubes, and a bone with no geometry uses a centred square. The bone is a *positioning reference*: its
  cube is never drawn, and neither is anything else on that bone (§5.6).
* `parallax` is optional (`false` by default). With `true` the reticle is centred where the player's **line of sight**
  crosses the lens plane and drifts as the view moves relative to the optic (sway, the aim transition, recoil). The
  displacement is clamped to 92% of the lens' own half extent and to 0.6 model units, so the reticle can never leave the
  glass, and it is zero when the eye is on the optic's axis. It is smoothed across frames and fades with the aim, so it
  returns to the centre when the aim is released. It moves only that quad: the reticle stays in its bone's frame, so it still
  follows the weapon, the animation and the ADS blend. Nothing about it is a second camera. **A `reticle` is the only overlay
  that may parallax**: the `scope_view` vignette is pinned to the lens (§5.2).
* `reticle_visibility` is optional and defaults to `"aiming_only"`. It says whether the quad belongs to the **sight
  picture** or to the optic's appearance:
  * `"aiming_only"` (default) draws it only while the player is aiming down the sight, and scales its alpha by the eased aim
    progress, so the dot **fades in and out with the ADS animation** instead of popping. At the hip nothing is drawn - a red
    dot on the glass while the weapon hangs at the side is a decal, not a sight picture.
  * `"always"` keeps the previous behaviour: full strength at the hip, while aiming, and in every static draw (third person,
    dropped, item frame).
* `glow` is optional (`false` by default). With `true` the quad is drawn as an **illuminated** element instead of painted
  artwork: emissive and full-bright (so a red dot is just as red in a dark room as in daylight), blended so the sprite's
  alpha halo still fades, and drawn **after** the rest of the optic - the glass, the lens artwork and every other overlay -
  so nothing can composite over the dot. It also sits slightly further in front of its reference plate, which is what keeps
  it from z-fighting with the plate and with thin details printed on it. Use it for reflex/red-dot sights; leave it out for
  printed reticles that should be shaded like the metal around them.

  ```json
  {
    "feature_type": "reticle",
    "reticle_overlay": "textures/gui/crosshairs/sight_reticles/red_dot_scope.png",
    "overlay_bone": "reticle",
    "glow": true,
    "reticle_visibility": "aiming_only"
  }
  ```
* A malformed `glow` value warns once and is treated as `false`; an unusable `reticle_visibility` warns once and is treated
  as `"aiming_only"`. Neither costs the creator the rest of the feature.
* The values are matched case-insensitively and without surrounding whitespace (`" ALWAYS "` works); `on_aiming` is accepted
  as an alias of `aiming_only`. An unknown value is never guessed: it warns once and the default applies.

* Missing bone or missing texture: nothing is drawn for that overlay and one diagnostic is logged. The attachment itself
  keeps rendering.

### 5.4 `scope_view` — the optic's aiming anchor

An attachment **model** may contain a bone named `scope_view`. Its transform is used as the first-person aiming placement
while that attachment is installed, instead of the weapon's own `aiming_view`:

* no optic installed: the weapon's `aiming_view` is used, exactly as before;
* an installed attachment whose model has `scope_view`: that bone's frame places the camera, and the iron-sight
  transform is not used;
* an installed attachment without the bone: the weapon's `aiming_view` is the fallback.

The bone needs no feature entry - modelling it is the whole opt-in. Its position and rotation are all that matter, so two
optics can place the eye differently. `scope_view` is the *alignment*; magnification is the `Aiming` feature and the two
are independent.

### 5.5 Unknown features

An unknown `feature_type` is reported as a warning and ignored, so a pack written for a newer build still loads.

### 5.6 How the optic is actually drawn (see-through, no picture-in-picture)

There is no second camera, no render target and no second world pass. The optic is drawn with three ordinary pieces:

1. **The world, once.** The main camera renders the world with the magnification applied to its field of view (§5.1). That
   is the only place magnification exists.
2. **The aperture.** While the player aims, ARG punches the optic's depth buffer with the silhouette of the
   `scope_aperture` group: a depth-only pass (no colour, no shader of its own) that covers exactly the opening the creator
   modelled, at the eye-side extreme of the optic. Every fragment of the optic inside the opening then fails the depth test,
   so the world the main camera already rendered is what the eye sees through it - while the housing, the rings, the frame,
   the visible `scope_aperture_ring` border and every external surface keep drawing. No triangle is removed, hidden or
   rewritten: the pass changes what the GPU paints, not what the model contains, and it is not drawn at all once the aim is
   released.
3. **The overlay.** The `scope_view` mask (and any `reticle`) is a single translucent quad in its bone's frame. On a punched
   optic it is drawn with a depth-less translucent pipeline - the same state Point Blank uses for its see-through overlay - so
   it composites *inside* the aperture instead of being rejected by the punch. Both pipelines use stock vanilla shaders, so a
   shader pack renders them like any other model surface; nothing new is added for it to replace.

Consequences for authoring:

* model the opening as the `scope_aperture` group (§5.2.1) - its outline is what the player sees the world through;
* model the visible bezel as `scope_aperture_ring` (§5.2.2); it draws normally and is never used as the punch;
* the artwork's transparent area *is* the see-through area, so leave the centre of a mask transparent and paint the
  vignette/reticle in it;
* the mask is pinned to the optic; a reticle that should drift gets its own `reticle` overlay with `"parallax": true`;
* nothing in the optic scales with the magnification: the weapon keeps the hand field of view, so a 4x optic is four times
  the world in the same lens.

This is an optical *see-through* approach: the world behind the optic is magnified, and so is the rest of the frame. It is
not an independently magnified image restricted to the lens, and ARG does not implement one.

### 5.7 `muzzles` — what a muzzle device does to the weapon

An attachment that is screwed onto the muzzle declares this feature. **Nothing in the code knows the word `muzzle`:** the
behaviour belongs to the feature, so an attachment whose `attachment_category` is `muzzle`, `custom_barrel` or
`tactical_device` behaves identically as long as it declares `muzzles`.

```json
{
  "attachment_name": "arg_suppressor",
  "attachment_id": "arg_pack:arg_suppressor",
  "type": "attachment",
  "attachment_category": "muzzle",
  "attachment_tag_groups": ["arg_muzzle_default", "arg_suppressors_default"],
  "display": "arg_pack:attachments/muzzles/arg_suppressor",
  "advanced_features": [
    {
      "feature_type": "muzzles",
      "suppressor": true,
      "show_muzzle_flash": false,
      "use_suppressor_sound": true,
      "tracers": { "visible": true },
      "modifiers": {
        "damage_multiplier": 0.92,
        "recoil_multiplier": 0.9,
        "spread_multiplier": 1.2,
        "range_multiplier": 0.95
      }
    }
  ]
}
```

| Property | Default | Effect while the attachment is fitted |
|---|---|---|
| `suppressor` | `false` | The weapon counts as silenced (this is what `use_suppressor_sound` and a `fire_suppressed` sound key react to) |
| `show_muzzle_flash` | `true` | `false` hides the weapon's **own** muzzle flash. The weapon-level `muzzle_flash` block is untouched and applies again the moment the device is removed |
| `use_suppressor_sound` | `false` | With a suppressor fitted, prefer a suppressed firing sound (§5.8) |
| `tracers.visible` | `true` | `false` stops the weapon's tracers being spawned at all while fitted |
| `use_muzzle_flash_bone` | none | A bone of **this attachment's** model that carries the weapon's muzzle flash instead of the weapon's own bone |
| `bones` | none | Up to 10 bones of this attachment's model that may carry the flash; merged with `use_muzzle_flash_bone` |
| `modifiers.damage_multiplier` | `1.0` | Multiplies the weapon's `damage` for every shot (25 × 0.92 = 23) |
| `modifiers.recoil_multiplier` | `1.0` | Multiplies the recoil impulse of every shot |
| `modifiers.spread_multiplier` | `1.0` | Multiplies the shotgun pattern's `spread` |
| `modifiers.range_multiplier` | `1.0` | Multiplies the hitscan `range` (and the shotgun's `pellet_range`) |

* Every property is optional: `{"feature_type": "muzzles"}` is valid and changes nothing.
* Multipliers are applied **exactly once per shot**, from the installed configuration, and the weapon definition is never
  rewritten: remove the device and the very next shot is the weapon's own again. Nothing has to be "reset".
* The category does not grant the feature. An attachment without a `muzzles` feature affects no muzzle behaviour, whatever
  its category, and a device in a custom category that *does* declare `muzzles` gets the whole behaviour.
* Compatibility is the usual rule and needs no muzzle-specific code: the weapon offers a `muzzle` slot (its model contains
  `am_muzzle`), the attachment exposes `ac_muzzle`, its category matches the slot name, and its groups intersect the weapon's
  `supported_attachment_tag_groups`.
* A malformed value warns once and falls back to the documented default, so a typo can never silently remove a weapon's
  flash or silence its tracers.
* **Flash override.** `use_muzzle_flash_bone` / `bones` move the weapon's muzzle flash onto a bone of *this* attachment's
  model. The bone is drawn in the attachment's own frame, so it inherits the connector mount, the alignment and every authored
  bone transform above it - put the bone where the muzzle actually is. The flash keeps the **weapon's** `muzzle_flash`
  configuration (texture, size, duration, sprite grid); only the position changes, and the weapon's own bone is not drawn while
  the device owns the flash. A device that names no bone, or names one its model does not contain, changes nothing and the
  weapon's configuration stays in charge - which is also what happens the moment the device is removed.

### 5.8 `sound` — conditional firing sounds (weapon side)

A weapon may replace its firing sound while a particular kind of attachment is fitted. This is one entry of the **weapon's**
`advanced_features` array:

```json
{
  "feature_type": "sound",
  "fire_sounds": [
    {
      "sound": "arg_pack:dmr_suppressed.fire",
      "volume": 2.2,
      "randomized_pitch": 5.0,
      "when": { "supports_attachment_tag_groups": "arg_muzzle_default" }
    }
  ]
}
```

* `when.supports_attachment_tag_groups` asks about what is **fitted right now**: it matches when at least one installed
  attachment declares that group (`attachment_tag_groups`). It is *not* the weapon's `supported_attachment_tag_groups`,
  which says what the weapon would accept - a weapon accepts a muzzle device before one is fitted, and that must not change
  how its unsuppressed shot sounds. The value may also be an array of groups (any of them matches).
* **A condition is a group, not a category.** If a sample is meant for suppressors, gate it on the group only a suppressor
  declares (`arg_suppressors_default`), never on a group every muzzle device shares (`arg_muzzle_default`): the engine plays
  the first rule whose condition matches, so a shared group would make a plain muzzle brake play the silenced recording. That
  is exactly the defect this rule documents against.
* An entry without `when` always matches, which is how a pack declares an unconditional alternative.
* The first matching entry wins. When nothing matches, the weapon plays its normal firing sound - the documented fallback.
* `sound` is one identifier; `sounds` is an array of identifiers that are rotated (they keep working), and the entry's
  `volume` is clamped to the engine's limit of 2.0. `randomized_pitch` is the per-playback pitch spread: a value above `1`
  is read as a percentage (`5.0` = ±5 %), a value in `0..1` as the relative fraction.
* Exactly **one** firing sound is played per shot: the shooter's client and the server both resolve the same selection, so a
  suppressed and an unsuppressed shot can never be heard together.
* The classic `sounds.fire_suppressed` key still works: with a suppressor fitted and `use_suppressor_sound: true`, a weapon
  that declares both `fire` and `fire_suppressed` plays the suppressed one, and one that declares only `fire` keeps it.

## 6. Weapon side

A weapon definition may declare:

```json
"supported_attachment_tag_groups": ["arg_scope_default"],
"supported_attachments": ["arg_pack:dmr_scope"],
"default_attachments": ["arg_pack:dmr_scope"],
"default_attachment_tag_groups": ["arg_scope_default"]
```

* `supported_*` is the compatibility policy. A weapon that declares **neither** accepts any attachment whose category
  matches the connector's slot. Declaring either makes it selective.
* `default_*` is parsed and exposed but **not applied automatically** in this milestone: seeding a stack belongs to the
  crafting/draw path, which was deliberately left untouched.

## 7. Screen animations (Blockbench)

The attachment screen plays clips from the weapon's own animation document:

| Clip | When |
| --- | --- |
| `anim.model.attachments_screen_position_start` | the screen opens |
| `anim.model.attachments_screen_position_loop` | while the screen stays open (looping) |
| `anim.model.attachments_screen_position_end` | the screen closes |
| `anim.model.attachments_screen_slot_<slot>` | optional: played when that slot is selected, then back to the loop |

`<slot>` is the connector's slot name (`ac_scope` → `…slot_scope`, `ac_scope_accessory` → `…slot_scope_accessory`). This
naming convention is **provisional**: it is a clip name, not a new file format, so changing it later means renaming clips
rather than changing code. A weapon that authors none of these clips simply keeps its ordinary pose.

## 8. Limits

* At most **20 installed attachments per weapon**, counting every nesting level.
* At most **4 levels deep** — a separate guard, not the twenty. `scope` is level 1, `scope/accessory` is level 2.
* Both are centrally configurable (`AttachmentLimits.configure(maxTotal, maxDepth)`).
* A slot that already holds an attachment must be cleared first, and an attachment can never be installed inside itself.

## 9. Controls

| Binding | Default | Effect |
| --- | --- | --- |
| Open Attachment Screen | `G` | opens the screen for the weapon in the main hand |
| Apply | `E` | installs the highlighted attachment (a request to the server) |
| Remove | `R` | removes the selected slot's attachment and everything on it |
| Preview | `F` | draws the highlighted attachment on the weapon as a ghost, without installing it |
| Close | `C` | closes the screen (Escape works too) |
| Back | `Backspace` | selects the connector one level up (a weapon-level connector has no parent) |
| Save preset | `P` | stores the current configuration under the selected name, or the next free `Preset N` |
| Load preset | `L` | applies the selected preset |
| Delete preset | `Delete` | forgets the selected preset |

All nine are ordinary key bindings in the **ARG Weaponry** category, so they can be rebound in the vanilla Controls
screen. Presets are selected by clicking their chips on the strip at the bottom of the information panel; the strip is
empty until the weapon has one, and the chip that matches the configuration currently on the weapon is tinted green.

### 9.1 Presets

A preset is a named snapshot of the weapon's **complete** installation list, nested entries included. Saving and loading
go through the server:

* **Save** sends only the name. The server snapshots its own authoritative tree, so a modified client cannot store a
  configuration the weapon does not have. Saving under an existing name replaces it; a new name needs a free slot. A weapon
  keeps `8` presets, each name is `1-32` printable characters and is unique regardless of case, and a weapon with nothing
  installed refuses to save (`preset_empty`).
* **Load** sends only the name. The server replays every stored entry through the same authority the screen uses - the
  attachment must still exist, still expose the connector of its slot, still fit the compatibility policy and still fit the
  hierarchy limits - and refuses the **whole** preset at the first entry that fails, naming that entry in the log. A preset
  is therefore never half-applied, and a scope replaced by a weaker one can never be asked for a level it does not have.
* **Delete** removes the named preset from the stack and nothing else.

Presets are stored in the `arg_weaponry:attachment_presets` data component of the weapon stack, so they are part of the
item: they survive a save/reload, a reconnect and a server restart, they are synchronized to the owner by vanilla, and two
stacks of the same weapon have separate collections. The save format is:

```json
"arg_weaponry:attachment_presets": {
  "presets": [
    { "name": "Long range",
      "installed": [
        { "attachment": "arg_pack:dmr_scope", "slot": "scope" },
        { "attachment": "arg_pack:mini_red_dot", "slot": "scope/accessory" }
      ] }
  ]
}
```

`schema` is written only when it differs from the oldest version this build reads, exactly like the attachment state
component, and an `installed` entry that is not a valid `namespace:path` id or slot path is a load error rather than a
silently dropped line.

### 9.2 Default attachments

A weapon document may declare the configuration the weapon ships with, using the existing keys:

```json
"default_attachments": [ "arg_pack:dmr_scope" ],
"default_attachment_tag_groups": [ "arg_scope_default" ]
```

* The server applies them the first time it ticks a stack of that weapon (`WeaponItem#inventoryTick`), so nothing is
  applied on a client and nothing is applied twice: the stack carries a one-bit `arg_weaponry:attachment_seeded` marker.
* A default names an **attachment**, not a slot, so it is installed on the first connector that attachment's model exposes
  (`ac_scope` means the weapon's `scope` connector). It is validated by the same authority as a manual install; an id no
  pack provides, a part with no connector and a part the policy refuses are each reported once and skipped, and the rest of
  the defaults still apply.
* **Nested defaults are not expressible** with this schema: there is no place to write a slot path. Write the parent in
  `default_attachments` and let the player fit the nested part, or use the attachment's own defaults - the schema is
  unchanged on purpose, because inventing a parallel field would have split the format.
* A stack that already has attachments is left alone and only marked, so a player's own configuration, a preset or a
  weapon that was customized before the pack declared defaults is never overwritten. Because the marker is persistent, a
  player who later strips the weapon keeps it stripped.

## 10. A nested example: a scope that hosts a red dot

```json
{
  "attachment_name": "dmr_scope",
  "attachment_id": "arg_pack:dmr_scope",
  "type": "Attachment",
  "attachment_category": "scope",
  "attachment_groups": ["arg_scope_default"],
  "supported_attachment_tag_groups": ["arg_scope_accessories"],
  "advanced_features": [
    { "feature_type": "Aiming", "zooming_levels": [1, 4, 8] }
  ]
}
```

```json
{
  "attachment_name": "mini_red_dot",
  "attachment_id": "arg_pack:mini_red_dot",
  "attachment_category": "scope_accessory",
  "attachment_groups": ["arg_scope_accessories"],
  "attachment_model": "arg_pack:attachments/scopes/mini_red_dot",
  "attachment_texture": "arg_pack:attachments/scopes/mini_red_dot"
}
```

The scope's model carries a bone `ac_scope_accessory`; the red dot's model carries `ac_scope_accessory` as well. The
category `scope_accessory` equals the slot name, so no compatibility list is strictly needed — the group makes the intent
explicit and keeps the pair working if either category is renamed.

## 11. Attachment items

Every attachment definition now also becomes a real Minecraft item, with no extra content and no new JSON field: the item id
is the attachment id.

```text
attachment definition  arg_pack:dmr_scope
Minecraft item         arg_pack:dmr_scope          (registered during mod init)
item name              item.arg_pack.dmr_scope, falling back to attachment_name
item icon              arg_weaponry:attachment     (textures/item/attachment.png)
stack size             16
creative tab           the pack's own ARG tab, after its weapons and ammunition
```

* A pack may only register items in the namespaces it provides; an attachment whose id uses another namespace is reported and
  no item is created for it.
* An id that another item already owns is reported and skipped - nothing is overwritten, and a reload cannot register twice.
* A pack that translates `item.<namespace>.<path>` gets that text in the inventory; a pack that does not still shows the
  humanised `attachment_name`, never a raw key.
* The shared icon means a pack needs no item model of its own. A pack that ships a real item model for its id keeps it: the
  shared icon is only used when Minecraft baked nothing for that id.

### Installing an attachment from the item

**Attachment items are not consumed and are not required in the inventory.** Installing happens in the customization screen
through the server-authoritative slot-and-id request, exactly as before; the item exists so an attachment is a real registry
entry (creative menu, commands, `give`, pick-block and future recipes or loot). No item-consumption behaviour was invented, and
the client still cannot install anything the authority refuses.

## 12. Naming an attachment's resources

Two forms are accepted, and an explicit property always wins over the alias:

```json
// 1. one display document, exactly like a weapon
"display": "arg_pack:attachments/scopes/dmr_default_scope"
//   -> display/attachments/scopes/dmr_default_scope.json, whose "model" and "texture" are used

// 2. the two resources named directly
"attachment_model":   "arg_pack:attachments/scopes/sassy_dmr_scope",
"attachment_texture": "arg_pack:attachments/scopes/sassy_dmr_scope"
```

`display` (or `attachment_display`) points at `display/<path>.json`, the same document style weapons use. Only `model` and
`texture` are read from it today; the rest of a display document (`display_views`, `slot`) is preserved for a later milestone
and is not documented as working here. If neither form is given, the definition's own relative path is used, and when nothing
resolves the attachment still loads - it simply has no drawable model, and the screen says so instead of showing an empty list.

## 13. Multiple tag groups

Both sides take a list, and **any single shared group is enough**:

```json
"attachment_tag_groups":           [ "arg_scope_default", "arg_precision_optics", "arg_dmr_attachments" ]
"supported_attachment_tag_groups": [ "arg_scope_default", "arg_precision_optics" ]
```

Compatibility is decided in this order: the host names the attachment in `supported_attachments` (accepted), or shares a group
with it (accepted), or the host declares nothing at all and the attachment's **category equals the connector's slot name**
(accepted). A host that declares either property is selective, so a matching category alone is not enough for it. Whatever the
policy says, the attachment's model must expose the connector (`ac_<slot>`) and the weapon must offer that connector; a shared
group never substitutes for either.

## 14. Do players need the attachment item in their inventory?

**No.** The customization screen builds its list from the loaded attachment **definitions** plus the weapon's compatibility
rules and the selected connector - the item registry plays no part in it, and nothing is read from the player's inventory.
Attachment items exist so an attachment is a real registry entry (creative menu, `give`, future recipes); installing still
happens through the server-authoritative slot-and-id request and consumes nothing. The screen lists only what is compatible
with the selected connector, so a scope appears under **Scope** and never under **Stock**.

## 15. The attachment display document and the GUI preview

An attachment's display document is read for three things today:

| Property | Used for |
| --- | --- |
| `model` | the geometry drawn on the weapon and in the GUI preview (`models/<path>.json`) |
| `texture` | its atlas (`textures/<path>.png`) |
| `slot` | the attachment's **own icon** in the candidate list (`textures/<path>.png`) |

```json
{
  "model": "arg_pack:attachments/scopes/sassy_dmr_scope",
  "texture": "arg_pack:attachments/scopes/sassy_dmr_scope",
  "slot": "arg_pack:gui/attachments/slots/sassy_dmr_scope"
}
```

`slot` is an icon, not the 3D texture: it is drawn at 10x10 pixels next to the attachment's name. A missing slot texture is
harmless - the row falls back to the icon of the attachment's category, and never to the missing-texture checkerboard. (The
shipped example names a slot texture that is not in the pack yet, so today it shows the category icon.)

### The preview in the customization screen

Selecting a candidate draws that attachment's `model` with its `texture` in a 46x46 square on the right of the information
panel: measured from the real geometry, centred on its own bounds, scaled so it fills 74% of the square and shown from a fixed
three-quarter view. A candidate whose model or texture cannot be resolved draws "no preview" and says why in the list.

`display_views` are **not** used by this preview. They describe Minecraft item contexts - `thirdperson_righthand`, `ground`,
`fixed`, `on_shelf`, `gui` - which answer "how is the item held, dropped or shelved", a different question from "how does this
panel present it". They are preserved for a later item-display milestone and are not documented as working here.
