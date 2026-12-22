# Sound Feature — Creator Guide (super simple)

The `sound` feature lets a **weapon** or an **attachment** replace the sounds a gun plays, and lets each replacement
depend on **what is fitted** to the gun (its attachment tag groups). It is the same feature on both sides: a
suppressor that changes the shot, a magazine that changes the reload, a weapon that only swaps its fire sound while a
suppressor is fitted — all of them are `"feature_type": "sound"`.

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

## 4. `when` — the two real conditions

Both compare against the **tag groups of the attachments fitted right now** (the `attachment_tag_groups` array of
each fitted attachment):

| condition | true when |
|---|---|
| `supports_attachment_tag_groups` | at least one of the named groups is fitted |
| `does_not_supports_attachment_tag_groups` | none of the named groups is fitted |

- Each accepts one string or an array of strings.
- `does_not_support_attachment_tag_groups` (without the `s`) is accepted too — same meaning.
- No `when`, or an empty `when: {}` → the rule always matches.
- `"when": "random"` (or `["random"]`, or `"random": true` inside the object) marks a random candidate, see section 5.

---

## 5. `random` — an optional keyword

Put `"random": true` in the `when` object (or write `"when": "random"` / `"when": ["random"]`) and the rule becomes a
**random candidate**:

```jsonc
{ "sounds": ["arg_pack:rifle/rare_1"], "when": { "random": true } }
```

- A rule **without** `random` always wins first.
- Only when no normal rule matches, one of the matching `random` rules is picked at random, once per sound played.
- `random` can be combined with the group conditions; they still have to hold.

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
