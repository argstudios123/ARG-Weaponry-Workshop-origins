# Sound Feature — Creator Guide (super simple)

The `sound` feature lets a **weapon** or an **attachment** replace the sounds a gun plays, and lets each replacement
depend on **what is fitted** to the gun (its attachment tag groups, or specific attachment ids). It is the same feature
on both sides: a suppressor that changes the shot, a magazine that changes the reload, a weapon that only swaps its fire
sound while a suppressor is fitted — all of them are `"feature_type": "sound"`.

> **Related guides:** `conditions_guide.md` (every condition key in the mod, including the attachment keys this guide
> uses and the ones the animation lists and reload steps accept), `model_part_visibility_guide.md` (show/hide bones with
> the same vocabulary).

---

## 1. Where it goes

Inside the `advanced_features` array of a **weapon JSON** or of an **attachment JSON**:

```jsonc
{
  "advanced_features": [
    {
      "feature_type": "sound",
      "fire_sounds": [ /* rules */ ]
    }
  ]
}
```

- On a **weapon**: the rules are the weapon's own alternatives, used after every fitted attachment.
- On an **attachment**: the rules only apply while that attachment is fitted, and they outrank the weapon's rules.
- Write it once with several `<key>_sounds` arrays, or write two `sound` entries — they are merged.
- Nothing else changes: the classic `sounds` object of the weapon still works and stays the last fallback.

---

## 2. The sound keys

Every key is written as `<key>_sounds` and holds an **array of rules**.

| key | when it plays |
|---|---|
| `fire` | a normal shot |
| `fire_suppressed` | a shot with a suppressor fitted |
| `reload` | reload with rounds left |
| `reload_empty` | reload started on an empty magazine |
| `inspect` | inspecting a loaded gun |
| `inspect_empty` | inspecting an empty gun |
| `draw` | drawing the gun again in this session |
| `draw_first` | the first draw since joining the world |
| `draw_empty` | drawing an empty gun |
| `holster` | putting the gun away with rounds left |
| `holster_empty` | putting an empty gun away |
| `headshot` | the shot hit a head region |
| `entity_hit` | the shot hit an entity and it survived |
| `entity_wasted` | the shot killed the entity |

So the arrays are named: `fire_sounds`, `fire_suppressed_sounds`, `reload_sounds`, `reload_empty_sounds`,
`inspect_sounds`, `inspect_empty_sounds`, `draw_sounds`, `draw_first_sounds`, `draw_empty_sounds`,
`holster_sounds`, `holster_empty_sounds`, `headshot_sounds`, `entity_hit_sounds`, `entity_wasted_sounds`.

> A key you do not declare (and no rule covers) is **silent** on that gun. Nothing is substituted.

---

## 3. One rule

```jsonc
{
  "sounds": ["arg_pack:weapons/rifle/rifle_fire_1", "arg_pack:weapons/rifle/rifle_fire_2"],
  "volume": 0.6,
  "randomized_pitch": 2.0,
  "when": { "does_not_supports_attachment_tag_groups": "arg_suppressors_default" }
}
```

| field | meaning | default |
|---|---|---|
| `sound` | one sample identifier | none |
| `sounds` | array of sample identifiers (shuffled: every sample plays once per cycle, a sample never repeats within `n-1` shots) | none |
| `volume` | playback volume, `0 .. 2` | `1.0` |
| `randomized_pitch` | pitch spread per play: `2.0` = ±2 % (percent), `0.035` = ±3.5 % (fraction), max ±50 % | `0.0` |
| `when` | condition, see next section | always true |

- Give at least one of `sound` / `sounds`, otherwise the rule is skipped with a warning.
- A sample identifier is `namespace:path` and points to `assets/<namespace>/sounds/<path>.ogg`
  (`arg_pack:weapons/assault_rifles/akr74ru/akr74ru_fire` →
  `assets/arg_pack/sounds/weapons/assault_rifles/akr74ru/akr74ru_fire.ogg`).
- `sounds` gives real variety: several takes plus a small pitch spread is what stops a rifle sounding synthetic.

---

## 4. `when` — which attachments make the rule apply

A rule can ask about **tag groups** or about **attachment ids**, and both compare against what is **fitted right now**.

### 4.1 By attachment tag group

The `attachment_tag_groups` array of each fitted attachment:

| condition | true when |
|---|---|
| `supports_attachment_tag_groups` | at least one of the named groups is fitted |
| `does_not_supports_attachment_tag_groups` | none of the named groups is fitted |

`does_not_support_attachment_tag_groups` (without the `s`) is accepted too — same meaning.

### 4.2 By attachment id — several attachments at once

Name one attachment id, or a list of ids: the rule applies while **at least one** of them is fitted, so one sound can
serve two magazines, three muzzles, and so on.

| condition | true when |
|---|---|
| `supports_attachment` / `supports_attachments` / `has_attachment` / `has_attachments` | at least one of the named attachment ids is fitted |
| `does_not_supports_attachment` / `does_not_support_attachment` / `does_not_supports_attachments` / `does_not_support_attachments` / `missing_attachment` / `missing_attachments` | none of the named attachment ids is fitted |

```jsonc
{
  "feature_type": "sound",
  "reload_empty_sounds": [
    {
      "sounds": ["arg_pack:weapons/assault_rifles/akr74ru/reload_empty_ext"],
      "volume": 1.6,
      "when": {
        "supports_attachments": ["arg_pack:extended_mag_1", "arg_pack:drum_mag"]
      }
    }
  ]
}
```

- Each key takes one id (`"arg_pack:extended_mag_1"`) or an array of ids, written `namespace:path` exactly as the
  attachment's `attachment_id`.
- Several spellings of the same key in one `when` are combined ("any of these").
- Ids and groups are **independent**: writing both `supports_attachments` and `supports_attachment_tag_groups` in one
  `when` means both must hold.
- A value that is not a `namespace:path` (typically a tag group written under an id key) is reported once in the log and
  never matches — use `supports_attachment_tag_groups` for groups.
- No `when`, or an empty `when: {}` → the rule always matches.
- `"when": "random"` (or `["random"]`, or `"random": true` inside the object) marks a random candidate, see section 5.
- The same writes work on a weapon, on an attachment and inside a `magazine_override` entry, and the server broadcast of a
  shot resolves them from the same fitted attachments, so every listener hears the same take.

---

## 5. `random` — an optional keyword

Put `"random": true` in the `when` object (or write `"when": "random"` / `"when": ["random"]`) and the rule becomes a
**random candidate**:

```jsonc
{ "sounds": ["arg_pack:rifle/rare_1"], "when": { "random": true } }
```

- A rule **without** `random` always wins first.
- Only when no normal rule matches, one of the matching `random` rules is picked at random, once per sound played.
- `random` can be combined with the attachment conditions (tag groups **or** attachment ids); they still have to hold.

---

## 6. Which rule wins (priority)

For one action, the first match wins, top to bottom:

```text
1. a rule of a fitted attachment (in installation order)
2. a rule of the weapon's own "sound" feature
3. the classic "sounds" key of the weapon
4. nothing -> silent
```

The gunshot has one extra step for the suppressor:

```text
1. a matching "fire_sounds" rule (attachment first, then weapon)
2. if a suppressor is fitted and asks for a suppressed sound:
      a matching "fire_suppressed_sounds" rule, then the classic "fire_suppressed" key
3. the normal firing sound (classic "fire" key)
```

> That is why the shipped suppressed sample is gated with
> `does_not_supports_attachment_tag_groups: "arg_suppressors_default"` on the normal `fire_sounds` rule: a `fire` rule
> beats the suppressed step, so the two rules must not overlap.

---

## 7. The classic `sounds` object (fallback, unchanged)

```jsonc
"sounds": {
  "fire": "arg_pack:weapons/akr74ru/akr74ru_fire",
  "reload": ["arg_pack:a", "arg_pack:b"],
  "reload_empty": { "variants": ["arg_pack:c"], "volume": 0.8, "pitch_variation": 0.02 }
}
```

One entry can be: a string, an array of variants, or an object with `variants` (or `sound`) plus `volume`, `pitch`,
`pitch_variation`, `volume_variation`. Shots and suppressed shots get a small default pitch/volume spread; other keys
do not. The `sound` feature never removes this fallback; it only adds conditional rules in front of it.

---

## 8. Copy-paste examples

### A. Suppressed and normal shot (what the AKR-74RU does)

```jsonc
{
  "feature_type": "sound",
  "fire_sounds": [
    {
      "sounds": ["arg_pack:weapons/akr74ru/akr74ru_suppressed",
                 "arg_pack:weapons/akr74ru/akr74ru_suppressed_2"],
      "randomized_pitch": 2.0,
      "volume": 0.6,
      "when": { "supports_attachment_tag_groups": "arg_suppressors_default" }
    },
    {
      "sounds": ["arg_pack:weapons/akr74ru/akr74ru_fire",
                 "arg_pack:weapons/akr74ru/akr74ru_fire_2"],
      "randomized_pitch": 2.0,
      "volume": 0.6,
      "when": { "does_not_supports_attachment_tag_groups": "arg_suppressors_default" }
    }
  ]
}
```

### B. An attachment that changes the reload (put this in the attachment JSON)

```jsonc
{
  "feature_type": "sound",
  "reload_sounds": [
    { "sounds": ["arg_pack:attachments/ext_mag/reload_a", "arg_pack:attachments/ext_mag/reload_b"],
      "volume": 1.0 }
  ],
  "reload_empty_sounds": [
    { "sound": "arg_pack:attachments/ext_mag/reload_empty", "randomized_pitch": 2.0 }
  ]
}
```

### C. Only while a specific kind of attachment is fitted

```jsonc
{
  "feature_type": "sound",
  "inspect_sounds": [
    { "sound": "arg_pack:my_scope/tap_glass",
      "when": { "supports_attachment_tag_groups": ["arg_sights_default", "arg_scope_default"] } }
  ]
}
```

### D. A rare extra sample (random pick)

```jsonc
{
  "feature_type": "sound",
  "fire_sounds": [
    { "sounds": ["arg_pack:weapons/rifle/rifle_fire_1", "arg_pack:weapons/rifle/rifle_fire_2"],
      "randomized_pitch": 2.0,
      "when": { "does_not_supports_attachment_tag_groups": "arg_suppressors_default" } },
    { "sound": "arg_pack:weapons/rifle/rifle_fire_rare",
      "when": { "does_not_supports_attachment_tag_groups": "arg_suppressors_default", "random": true } }
  ]
}
```

### E. An empty-magazine variant the weapon never declared

```jsonc
{
  "feature_type": "sound",
  "draw_empty_sounds": [ { "sound": "arg_pack:weapons/rifle/rifle_draw_empty" } ]
}
```

---

## 9. Numbers, limits and defaults

| thing | value |
|---|---|
| `volume` | clamped `0 .. 2` |
| `randomized_pitch` | `<= 1` = fraction, `> 1` = percent (`2.0` = +-2 %), clamped at +-50 % |
| shot default pitch spread | +-3.5 % when the key declares none |
| shot default volume spread | +-6 % when the key declares none |
| `sounds` list | order kept, duplicates dropped |
| rule with no `sound`/`sounds` | skipped, warning names the exact array |
| unknown `<key>_sounds` name | reported and ignored |

---

## 10. Gotchas

- The array must end in `_sounds` and use one of the 14 key names. Anything else is reported and ignored.
- A bad identifier is dropped on its own; the rest of the array still works.
- Group names are case sensitive (lower case letters, digits, `_ . - :`) and must match **exactly** the
  `attachment_tag_groups` of the attachment you want to test. Shipped examples: `arg_suppressors_default`,
  `arg_sights_default`, `arg_grips_default`, `arg_stocks_default`, `arg_rifle_mags`, `arg_short_mags`.
- A gun only accepts attachments whose group it lists in `supported_attachment_tag_groups`.
- A weapon that declares `fire_suppressed` but no `fire` is silenced by declaration (every shot is suppressed).
- Rules are read from the stack's fitted tree on every play, so installing or removing an attachment is heard on the
  next sound with nothing to reload.

---

## 11. Animation keyframes — sounds, particles and instructions

The `sound` feature decides **which** sound a weapon plays. **Animation keyframes** are the other half: a Blockbench
animation can carry its own sound, particle and instruction keyframes, and each one fires at the moment the animation
reaches it.

### They work in any animation

A keyframe belongs to the animation that carries it, **whatever that animation is called**. Idle, fire, reload,
inspect, draw, holster, walk, run, jump, land, aim, the attachment-screen clips, magazine overrides, reusable default
animations, attachment animations, and any animation you add later — the engine never looks at the animation's name, so
a new animation with keyframes works the moment the weapon plays it. Nothing has to be registered or listed anywhere.

### They are optional, and they are additive

- **Optional**: an animation without keyframes is parsed, played and posed exactly as it was before keyframes existed.
- **Additive**: keyframes never replace the classic `sounds` object, the `sound` feature, or the mod's own fire,
  draw, holster, reload and inspect sounds. A weapon keeps every sound it already has, plus whatever its animations
  ask for. Nothing in the existing `sound` feature changes.

### Where they go

Inside any animation of any animation JSON (the file a weapon's `display.animation` points at, or a reusable library
animation, or an attachment's animation):

```jsonc
{
  "format_version": "1.8.0",
  "animations": {
    "anim.model.any_name_you_like": {
      "animation_length": 1.0,
      "loop": true,
      "bones": { /* ... your normal bone channels ... */ },

      "sound_effects": {
        "0.0": { "effect": "arg_pack:item.weapon.bolt_back" },
        "0.5": { "effect": "arg_pack:item.weapon.bolt_forward", "volume": 0.8, "pitch": 1.15 }
      },
      "particle_effects": {
        "0.25": { "effect": "arg_pack:muzzle_wisp", "locator": "muzzle",
                  "pre_effect_script": "variable.count = 2; variable.oz = -0.2;" }
      },
      "timeline": {
        "0.75": "sound arg_pack:item.weapon.click 0.7 1.1",
        "0.9": "noop"
      }
    }
  }
}
```

### Sound keyframes — `sound_effects`

| field | required | what it does |
|---|---|---|
| `effect` | yes | the sound id, `namespace:path`, resolved through the pack's `sounds.json` exactly like every other weapon sound id |
| `volume` | no | `0 .. 2`, default `1.0` (out-of-range values are clamped) |
| `pitch` | no | `0.5 .. 2`, default `1.0` (out-of-range values are clamped) |

Register the id in your pack's `sounds.json` like any other sound — the same file the weapon's `sounds` object uses:

```jsonc
{
  "item.weapon.bolt_back": {
    "sounds": [ { "name": "arg_pack:item/weapon/bolt_back", "stream": false } ],
    "subtitle": "subtitles.arg_pack.bolt_back"
  }
}
```

The keyframe plays as a first-person (`UI`) sound for the player whose animation reached it, and is then relayed to
the players around them, who hear it positionally — the same arrangement the gunshot uses, with the sender excluded so
it is never heard twice.

### Particle keyframes — `particle_effects`

| field | required | what it does |
|---|---|---|
| `effect` | yes | the particle id, `namespace:path` |
| `locator` | no | the place on the weapon model the particle is spawned at (see **Locator** below) |
| `pre_effect_script` (or `script`) | no | Molang that runs **before** the particle spawns and decides how it spawns (see **Script** below) |

Particles are registered the way a resource pack registers them: the pack's `assets/<namespace>/particles/*.json` is
what makes the id exist. If the id is not registered by any loaded resource pack, the keyframe logs a warning and does
nothing — it never crashes and never stops the animation.

#### Locator — where the particle appears

When the keyframe names a `locator`, the particle is spawned **at that locator on the weapon model**: the bone of that
name, at the position it occupies on that frame of the animation, with the bone's animated **rotation and scale**
turning and scaling the script's offset and velocity. It therefore follows the model as the animation plays, in first
person and in third person, in any animation. A keyframe with no `locator` spawns at the player, exactly as before,
and so does one whose locator the model does not have — with one warning in the log.

#### Script — what runs before the spawn

The keyframe's `pre_effect_script` is evaluated **first**, the way Bedrock does it: the variables it sets are what the
spawn then uses. Only Molang arithmetic is evaluated — numbers, `variable.*` / `temp.*`, `+ - * /`, parentheses,
comparisons, `&& ||`, `a ? b : c`, `query.anim_time` (the keyframe's own time) and `math.random / min / max / clamp /
abs / floor / ceil / round / sqrt / sin / cos / mod / lerp / pi`. Anything else (a command, a Molang expression this
engine does not implement) is refused, reported once, and the particle is still spawned with its defaults. No script
text is ever executed as a command.

| variable the script sets | default | what it does |
|---|---|---|
| `variable.count` | `1` | how many particles are spawned (`1 .. 32`) |
| `variable.ox` / `oy` / `oz` | `0` | offset from the locator, in blocks, along the locator's own axes (rotated and scaled by it) |
| `variable.vx` / `vy` / `vz` | `0` | the particle's initial velocity, in blocks per tick, in the locator's frame |

```jsonc
"particle_effects": {
  "0.25": {
    "effect": "arg_pack:muzzle_wisp",
    "locator": "muzzle",
    "pre_effect_script": "variable.count = 3; variable.oz = -0.2; variable.vz = 0.03;"
  }
}
```

A particle keyframe is spawned for the player whose animation reached it, at their weapon's locator.

### Instruction keyframes — `timeline`

A Blockbench timeline keyframe may hold any text. The mod **runs nothing it was not written to run**: the text is read
as a plain instruction line and only these three instructions do anything.

| instruction | what it does |
|---|---|
| `noop` | a marker: reached and nothing else (an empty keyframe is treated the same way) |
| `sound <namespace:path> [volume] [pitch]` | plays a sound, exactly like a `sound_effects` keyframe (defaults `1.0`, `1.0`) |
| `particle <namespace:path> [locator]` | spawns a particle, exactly like a `particle_effects` keyframe |

Anything else — a Molang expression such as `variable.x = 1;`, a Bedrock command such as `/kill @e`, a `summon ...`
line — is reported once in the log as **unsupported** and skipped. Text after a `#` is a comment. No timeline text is
ever evaluated, dispatched or executed, so a pack file can never run anything.

### When a keyframe fires

The same rules apply to all three kinds:

| situation | what happens |
|---|---|
| a keyframe at `0.0` | fires on the clip's first tick |
| a keyframe at `t` | fires on the tick the clip's clock crosses `t` (`from < t <= to`) |
| a looping clip | every keyframe fires once per loop; a keyframe at exactly `animation_length` fires on the wrap |
| a one-shot clip | a keyframe on the last frame fires once, and never again after the clip finishes |
| the clip is stopped, paused, replaced, interrupted or faded out | its remaining keyframes never fire |
| one tick covering a whole loop or more | every keyframe fires exactly once, never twice |
| an outgoing clip during a cross-fade | not reported: the clip being faded out is no longer the animation being played |

### Multiplayer

Sound keyframes are relayed to the other players around you (at most 40 per second per player, volume and pitch
clamped to the same `0 .. 2` / `0.5 .. 2` bounds). Particle and instruction keyframes are spawned and run only for the
player whose animation reached them: they are view-model effects, and instructions are deliberately kept local.

### Numbers, limits and defaults

| thing | value |
|---|---|
| sound `volume` | clamped `0 .. 2`, default `1.0` |
| sound `pitch` | clamped `0.5 .. 2`, default `1.0` |
| keyframe time | seconds, finite, `>= 0`; a duplicate time in the same object is reported and skipped |
| missing `effect` | the keyframe is reported and skipped; the rest of the animation still plays |
| unknown sound / particle id | one warning in the log, then silent |
| unsupported timeline text | one warning in the log, never run |
| relayed sound keyframes | at most 40 per second per player |
| particle `count` | clamped `1 .. 32`, default `1` |
| particle `ox/oy/oz` offset | clamped `-8 .. 8` blocks, default `0` |
| particle `vx/vy/vz` velocity | clamped `-8 .. 8` blocks/tick, default `0` |
| script length / statements / operations | `2048` characters, `256` statements, `20000` operations |
| missing `locator` on the model | one warning in the log, the particle is spawned at the player |
| unsupported script text | one warning in the log, the particle is spawned with its defaults |
| supported instructions | `noop`, `sound`, `particle` |


