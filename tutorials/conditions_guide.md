# Conditions — every condition in the mod (creator guide)

A **condition** is the small piece of JSON that says *when* something applies: when a bone is shown, when a sound
plays, which clip is chosen, which reload step runs, when the ammo counter warns you. This mod has six places that
accept a condition, and each one has its own small, exact vocabulary. **Nothing is guessed**: an unknown condition, a
value of the wrong type or an expression outside the grammar is reported once in the log and the entry is skipped —
never silently treated as true or false.

This guide lists **every condition key and word that exists in the mod**, what it accepts, where it works, and what it
means. Two companion guides go deeper on one feature each (`model_part_visibility_guide.md`,
`sound_feature_guide.md`).

---

## 0. Where a condition can be written

| # | Where | Property | Language | Section |
|---|---|---|---|---|
| 1 | `model_part_visibility` (gun, attachment, ammo) | `when` | **full condition tree** (nesting, 22 keys + 6 aliases) | §2 |
| 2 | `sound` feature rules (`<key>_sounds` arrays) | `when` | attachment tag groups, attachment ids + `random` | §3 |
| 3 | Animation lists (`idle_anims`, `fire_anims`, `inspect_anims`, `draw_anims`, `holster_anims`) | `when` | ammo comparison + `random`, **and attachment ids/groups as an object** | §4 |
| 4 | `reload_sequences` / reload steps | `when`, `using_attachment`, `using_extended_mag_attachment` | reload comparison + `random`, attachment gate, **attachment ids/groups as an object** | §5 |
| 5 | HUD low-ammo notification | `condition` (legacy `when`) | HUD ammo condition + `low_ammo` + `random` (no attachment condition) | §6 |
| 6 | `magazine_override` reload steps | `using_attachment` | attachment gate | §5 |

There is also a **master index** of every key at §7.

> **Attachment conditions work everywhere the fitted attachments are known.** `supports_attachments` (and every spelling
> in §2.2) can be written in `model_part_visibility`, in the `sound` feature, in the **animation lists** (`idle_anims`,
> `fire_anims`, `inspect_anims`, `draw_anims`, `holster_anims`) and in the **reload steps** (`reload_sequences`, including a
> `magazine_override` entry's own steps) - in those four places as the `when` **object** form, next to the ammo/reload
> words that place already had. Everywhere else, each row keeps its own small language: the `using_attachment` gate reads
> the magazine override state, and the HUD reads the ammunition and its `threshold`. Writing a key from one row in another
> row is reported as an unknown condition and the entry is skipped.

---

## 1. The rules every condition shares

These hold in every one of the six places, so they are written once here.

| rule | meaning |
|---|---|
| **absent / `""` / `"*"`** | means "no condition": the entry always applies (in the HUD: the configured `threshold`, §6) |
| **`random`** | a **marker**, never a comparison: it marks the entry as a random candidate (§1.1) |
| **`&&`** | conjunction: every part must hold (the array spelling of `when` is joined with `&&`) |
| **unknown condition** | a key/expression the grammar does not understand is **reported once and the entry is skipped** (in the HUD: the notification never shows) — it is never read as true |
| **case** | identifiers compare case-insensitively where the table says so (fire modes), everything else compares exactly |
| **`random` priority** | an entry **without** `random` always wins over one with it (§1.1) |

### 1.1 `random` — the one word that means the same everywhere

`random` may be written as:

```jsonc
"when": "random"                                  // the whole condition
"when": ["ammoCount > 0", "random"]               // one item of an array
"when": { "random": true }                        // the key of a condition object
"when": { "all": [ { "is_aiming": true }, "random" ] }
```

It never rejects an entry by itself. It only puts the entry into the **random pool** of its list, and every selector
then applies the same priority rule:

1. an entry **without** `random` that matches is picked first (first in file order wins — for a staged reload, the
   last matching entry, exactly as before);
2. only when **no** such entry matches is **one** of the eligible `random` entries picked, uniformly at random.

So an empty-magazine clip (`"when": "ammoCount == 0"`) can never be replaced by a random one, and two `"random"` clips
simply take turns. In the HUD (which has no list to pick from) `random` gates the notification with a fair coin flip, rolled
once per magazine state so the HUD never flickers.

---

## 2. `model_part_visibility` — the full condition tree

Written inside a `model_part_visibility` feature's `model_parts` rules:

```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    {
      "part_name": "iron_sights",     // bone name, or a wildcard like "sight_*"
      "visible": false,               // what happens when `when` is TRUE (default true)
      "when": { "any": [ { "has_attachment_group": "arg_scope_default" },
                         { "has_attachment_group": "arg_sights_default" } ] }
    }
  ]
}
```

`visible` + `when`: `when` **true** → the bone is shown when `visible` is `true`, hidden when `visible` is `false`;
`when` **false** → the opposite. `when` is omitted / `{}` / `""` / `"*"` → the rule always applies.

**Ways to write `when`:**

| spelling | example | meaning |
|---|---|---|
| object | `"when": { "is_aiming": true, "ammo_count": 5 }` | **implicit AND** of every key in the object |
| array | `"when": [ "ammo_count > 0", { "in_hands": true } ]` | implicit AND of the items |
| string | `"when": "ammo_count > 0 && ammo_count < 5"`, `"when": "ammo_count == 0"` | one or more **ammo comparisons** and/or `random`, joined with `&&` (§2.4) |
| `"*"`, `""`, `{}` | `"when": "*"` | always |

### 2.1 Logic combinators

| key | value | meaning |
|---|---|---|
| `all` | array of conditions | AND — every child must be true |
| `any` | array of conditions | OR — at least one child must be true |
| `not` | one condition (object **or** string) | NOT — flips true and false |

Children may be objects, strings, or arrays, nested as deep as you like. `not` does **not** take an array: wrap
several conditions in `all`/`any` first (`{ "not": { "any": [ ... ] } }`).

### 2.2 Attachment conditions

Every list key accepts a **single string** or an **array of strings**.

| key | type | true when |
|---|---|---|
| `is_attached_to_the_weapon` | boolean | `true` while the item is drawn as part of a gun's attachment stack, `false` standalone (dropped on the ground, in the GUI, in a preview). **Not allowed on a gun's own model** — such a rule is dropped with one warning |
| `has_attachment` | attachment id(s) `namespace:path` | at least one named attachment is fitted |
| `missing_attachment` | attachment id(s) | none of the named attachments is fitted |
| `has_attachment_group` | `attachment_tag_groups` name(s) | at least one fitted attachment declares one of the named groups |
| `missing_attachment_group` | group name(s) | no fitted attachment declares any of the named groups |
| `has_attachment_in_slot` | slot name(s) | a fitted attachment's slot path contains one of the named slot names (any segment, so `"accessory"` matches `scope/accessory`) |
| `missing_attachment_in_slot` | slot name(s) | no fitted attachment's slot path contains any of them |
| `has_attachment_in_category` | `attachment_category` value(s) | a fitted attachment has one of the named categories |
| `missing_attachment_in_category` | category value(s) | no fitted attachment has any of them |
| `has_attachment_at_path` | slot-path prefix | a fitted attachment sits at or below the named path — `"scope"` matches `scope` and `scope/accessory` |
| `missing_attachment_at_path` | slot-path prefix | no fitted attachment sits at or below any named path |

**Aliases (the shipped pack spellings, identical meaning):**

| alias | same as |
|---|---|
| `supports_attachment`, `supports_attachments`, `has_attachments` | `has_attachment` |
| `does_not_support_attachment`, `does_not_supports_attachment`, `does_not_support_attachments`, `does_not_supports_attachments`, `missing_attachments` | `missing_attachment` |
| `supports_attachment_tag_groups` | `has_attachment_group` |
| `does_not_support_attachment_tag_groups`, `does_not_supports_attachment_tag_groups` | `missing_attachment_group` |

Attachment lists are normalized when the file is read (ids as canonical `namespace:path`, groups through the group
rules, categories and paths trimmed); an unusable value is dropped, and a condition whose every value was dropped
matches nothing.

### 2.3 Live gun conditions

These read the gun as it is held right now.

| key | value | true when |
|---|---|---|
| `in_hands` | `true` / `false` | the gun is held in a hand (`true`) or not (`false`: ground item, frame, GUI, preview) |
| `fire_mode` | `"single"`, `"burst"`, `"auto"` (or an array) | the selected fire mode matches one of them (case-insensitive) |
| `not_fire_mode` | same | the selected fire mode matches none of them |
| `ammo_count` | integer (`5`) or string (`"ammo_count < 5"`) | the rounds in the magazine satisfy it (`==`, `!=`, `>`, `>=`, `<`, `<=`) |
| `is_reloading` | `true` / `false` | a reload is in progress |
| `is_empty_reload` | `true` / `false` | the reload in progress started on an empty magazine |
| `is_aiming` | `true` / `false` | the player is aiming down sights |

> **Fire mode names:** the *weapon definition* writes `"firing_mode": ["semi", "auto", "burst"]`, but the selected
> mode reports itself as `single`, `burst` or `auto` — so a condition compares against **`single`**, never `semi`.

### 2.4 Shorthand string conditions (inside `model_part_visibility`)

Anywhere a condition is expected — `when` itself, an item of `when`'s array, an item of `all`/`any`, inside `not` —
you may write an ammo comparison as text instead of an object:

```jsonc
"when": "ammo_count == 0"
"when": "ammo_count >= 5 && ammo_count <= 10"
"when": [ "ammo_count > 0", { "is_aiming": true } ]
"when": "random"
```

- Grammar: `ammo_count <op> <integer>`, separated by spaces, `op` = `==`, `!=`, `>`, `>=`, `<`, `<=`.
- The idle/fire spelling `ammoCount <op> <integer>` is accepted too (same value, same comparison).
- Several comparisons may be joined with `&&`; `random` may be one of the parts.
- The object key may also carry the expression: `{ "ammo_count": "ammo_count < 5" }`, or an exact count as a number:
  `{ "ammo_count": 0 }`.
- Anything else in the string (a fraction, a `||`, a function call, a variable the grammar does not know) makes the
  whole rule skipped with a warning.

### 2.5 Unknown values never hide your model

A `model_part_visibility` draw may not know a live value: a preview screen, a dropped item, the display editor. Then
the condition answers **unknown** instead of false, and a rule whose condition is unknown **does not speak** — the bone
keeps whatever the rules around it decided, and geometry is never hidden by information that does not exist. The
combinators follow the same three-valued logic: `all` is false if any child is false, unknown if none is false but one
is unknown; `any` is true if any child is true, unknown if none is true but one is unknown; `not` flips true/false and
leaves unknown unknown.

---

## 3. Sound feature — `when`

Inside a `sound` feature rule (`<key>_sounds` arrays of a weapon, an attachment or a `magazine_override` entry):

```jsonc
{
  "fire_suppressed_sounds": [
    {
      "sound": "arg_pack:item.weapon.m100_suppressed",
      "volume": 0.8,
      "when": { "supports_attachment_tag_groups": "arg_suppressors_default" }
    }
  ],
  "reload_empty_sounds": [
    {
      "sounds": ["arg_pack:weapons/assault_rifles/akr74ru/reload_empty_ext"],
      "volume": 1.6,
      "when": { "supports_attachments": ["arg_pack:extended_mag_1", "arg_pack:drum_mag"] }
    }
  ]
}
```

| key | value | matches when |
|---|---|---|
| `supports_attachment_tag_groups` | group name(s) | at least one **fitted** attachment declares one of the groups |
| `does_not_supports_attachment_tag_groups` | group name(s) | no fitted attachment declares any of the groups |
| `does_not_support_attachment_tag_groups` | group name(s) | same as above (second accepted spelling) |
| `supports_attachment` / `supports_attachments` / `has_attachment` / `has_attachments` | attachment id(s) `namespace:path` | at least one of the named attachments is fitted — "this magazine **or** that one" |
| `does_not_supports_attachment` / `does_not_support_attachment` / `does_not_supports_attachments` / `does_not_support_attachments` / `missing_attachment` / `missing_attachments` | attachment id(s) | none of the named attachments is fitted |
| `random` | `true` / `"random"` / array item | marks the rule as a random candidate (the node above, if any, must still hold) |

- Values: a single string or an array of strings; an entry with no `when` always matches.
- **Ids and groups are independent** and combine as AND: `supports_attachments` names `attachment_id`s, the `…tag_groups` keys name `attachment_tag_groups`. Several spellings of the same key in one `when` are combined ("any of these"). A value under an id key that is not a `namespace:path` is reported once and never matches.
- "Supports" means **fitted**: the groups the installed attachments declare — not the groups the gun would accept.
- `random` is a marker (§1.1): the rule only plays when no non-random rule matches that sound.
- The same two group keys and the same helper are used by `model_part_visibility` (§2.2), so the two features can never
  disagree about what "fitted" means.

---

## 4. Animation lists — `when`

The animation lists of a weapon (or of a `magazine_override` entry) choose one clip by its `when`:

`idle_anims`, `fire_anims`, `inspect_anims`, `draw_anims`, `holster_anims`

```jsonc
"fire_anims": [
  { "name": "anim.model.fire_last",  "duration": 0.5, "when": "ammoCount == 1" },
  { "name": "anim.model.fire_empty", "duration": 0.4, "when": "ammoCount == 0" },
  { "name": "anim.model.fire",       "duration": 0.5, "when": "ammoCount > 1" }
]
```

| part | accepted |
|---|---|
| variable | **`ammoCount`** — the rounds in the magazine when the clip is chosen |
| operator | `==`, `!=`, `>`, `>=`, `<`, `<=` |
| number | an integer |
| joining | `&&` between comparisons (all must hold); an array `when` is the same conjunction |
| `random` | a marker part (§1.1): `"when": "random"` or `"when": ["ammoCount > 0", "random"]` |
| always | absent, `""`, `"*"` |

- The grammar is **exactly three space-separated tokens**: `ammoCount <op> <integer>`. `ammo_count` is **not** read
  here — it is the reload spelling (§5); an entry written with it is skipped as unsupported.
- `random` in an idle list is stable: the idle clip is re-evaluated only when the chosen clip stops being eligible (for
  example when the ammo count changes), so the idle animation does not flicker between frames.
- An entry whose `when` is unsupported is skipped; the other entries keep working.

### 4.1 Attachment conditions in an animation list (the `when` object)

An entry may also be chosen by the **fitted attachments**, using the same keys as `model_part_visibility` and the
`sound` feature - as a `when` **object**:

```jsonc
"idle_anims": [
  { "name": "anim.model.idle_drum", "duration": 2.0,
    "when": { "supports_attachments": ["arg_pack:drum_mag", "arg_pack:extended_mag_1"] } },
  { "name": "anim.model.idle", "duration": 2.0 }
]
```

| key | matches when |
|---|---|
| `supports_attachment`, `supports_attachments`, `has_attachment`, `has_attachments` | at least one of the named attachment ids is fitted |
| `does_not_support_attachment(s)`, `does_not_supports_attachment(s)`, `missing_attachment(s)` | none of the named ids is fitted |
| `supports_attachment_tag_groups`, `has_attachment_group` | a fitted attachment declares one of the named groups |
| `does_not_support(s)_attachment_tag_groups`, `missing_attachment_group` | no fitted attachment declares any of them |

- An object `when` carries **attachment keys only**: a string `when` is the ammo form above. There is no mixed spelling -
  use one or the other per entry (an entry with an object cannot also test `ammoCount`).
- A key inside the object that is not an attachment key (for example `ammoCount`) is reported once and ignored.
- Priority is unchanged: the first matching entry in file order wins, a `random` entry only plays when no plain entry
  matches, and an attachment condition this selection cannot answer (no fitted attachments known) skips the entry rather
  than guessing.

---

## 5. Reload sequences — `when` and the attachment gates

Every step of `reload_sequences` (phase/stage, animation, duration, when, repeat, insert_at, transition_duration,
`using_attachment`, `using_extended_mag_attachment`) may carry a `when`, and two attachment **gates**:

```jsonc
"reload_sequences": [
  { "phase": "start",     "animation": "anim.model.reload_empty_start", "duration": 0.6,
    "when": "reload_count == 0" },
  { "phase": "start",     "animation": "anim.model.reload_start",       "duration": 0.5,
    "when": "reload_count > 0" },
  { "phase": "reloading", "animation": "anim.model.reload_loop",        "duration": 0.5, "repeat": 1,
    "when": "ammo_count >= 0" },
  { "phase": "reloading", "animation": "anim.model.reload_empty_loop",  "duration": 0.7, "repeat": 1,
    "when": "ammo_count == -1" }
]
```

### 5.1 Variables a reload `when` can read

| variable | value |
|---|---|
| `reload_count` | the magazine count **when the reload started**, plain (0 = empty) |
| `ammoCount` | the same plain count (the idle/fire spelling) |
| `ammo_count` | the same count **in the staged spelling**: `-1` when the magazine was empty, otherwise the count |
| `reload_inserted_count` | the reload iteration counter: seeded with `magazineAmmo - 1`, incremented before each load iteration, `0` for the closing stages |

- Operators: `==`, `!=`, `>`, `>=`, `<`, `<=` against an integer; several joined with `&&`; `random` as a marker part.
- Never mix `ammo_count == 0` with `reload_count == 0` in one pack: in the staged spelling empty is `-1`.
- A reload step may also be chosen by the **fitted attachments**, with a `when` **object** using the same keys as §4.1 -
  the vocabulary `model_part_visibility`, the `sound` feature and the animation lists share:

  ```jsonc
  { "phase": "prepare", "animation": "anim.model.reload_drum", "duration": 0.7,
    "when": { "supports_attachments": "arg_pack:drum_mag" } }
  ```

  An object `when` carries attachment keys only; the reload counter words (`reload_count`, `ammo_count`, ...) live in the
  string form. The step still has to pass its `using_attachment` gate, and a step whose attachment condition cannot be
  answered is skipped, exactly like an unsupported expression.
- `reload_inserted_count` only exists on staged (per-shell/per-round) reloads; on a single-clip reload the expression
  is unsupported and skipped.

### 5.2 The attachment gates (conditions in flag form)

| key | value | step is kept when |
|---|---|---|
| `using_attachment` | `true` | a `magazine_override` entry is active for the fitted magazine |
| | `false` | no override is active |
| | absent | always |
| `using_extended_mag_attachment` | same | deprecated spelling of `using_attachment`, same meaning |

Both are applied **before** `when`: a step must pass its gate *and* its `when`. A gun that declares no
`magazine_override` ignores the flags entirely.

---

## 6. HUD low-ammo condition

Inside the HUD document's `low_ammo_text_on_crosshair` block:

```jsonc
"low_ammo_text_on_crosshair": {
  "enabled": true,
  "text": "LOW AMMO",
  "threshold": 0.25,            // up to 1 = fraction of the magazine, above 1 = rounds
  "condition": "ammoCount < 5"  // legacy spelling: "when"
}
```

| form | matches when |
|---|---|
| `ammoCount <op> <integer>` | the rounds **in the magazine** satisfy the comparison |
| `low_ammo` | at or below the configured `threshold` |
| `random` | a fair coin flip, rolled once per magazine state (so it does not flicker) |
| `ammoCount <op> <n> && random` | the comparison holds **and** the coin says so |
| absent, `""`, `"*"` | the notification uses the configured `threshold` (the `low_ammo` meaning) |

- The condition always reads the magazine, never the reserve.
- The HUD condition has **no attachment half**: the HUD document has no access to the fitted attachments, so
  `supports_attachments` (and the other attachment keys) do not exist here - an unsupported condition never shows the
  notification and is reported once.
- A weapon with an **unlimited** magazine never matches (`low_ammo` cannot be true for an infinite magazine).
- An unsupported condition is reported once and the notification never shows until it is fixed.

---

## 7. Master index — every condition key in the mod

| key / word | where it works | value | meaning |
|---|---|---|---|
| `all` | `model_part_visibility` | array | AND |
| `any` | `model_part_visibility` | array | OR |
| `not` | `model_part_visibility` | object or string | NOT |
| `random` | **everywhere** | `true`, `"random"`, array item | random-candidate marker (§1.1); in the HUD a coin flip |
| `is_attached_to_the_weapon` | `model_part_visibility` (attachments/ammo only) | boolean | drawn on a gun vs standalone |
| `has_attachment` / `supports_attachment` | `model_part_visibility` | id(s) | an attachment id is fitted |
| `has_attachment` / `has_attachments` / `supports_attachment` / `supports_attachments` | `model_part_visibility`, **`sound`**, animation lists, reload steps | id(s) | at least one of the named attachment ids is fitted |
| `missing_attachment` / `missing_attachments` / `does_not_support_attachment(s)` / `does_not_supports_attachment(s)` | `model_part_visibility`, **`sound`**, animation lists, reload steps | id(s) | none of those attachment ids is fitted |
| `has_attachment_group` / `supports_attachment_tag_groups` | `model_part_visibility`, **`sound`**, animation lists, reload steps | group(s) | a fitted attachment declares one of the groups |
| `missing_attachment_group` / `does_not_support_attachment_tag_groups` / `does_not_supports_attachment_tag_groups` | `model_part_visibility`, **`sound`**, animation lists, reload steps | group(s) | no fitted attachment declares any of the groups |
| `has_attachment_in_slot` | `model_part_visibility` | slot name(s) | a fitted attachment occupies that slot name |
| `missing_attachment_in_slot` | `model_part_visibility` | slot name(s) | none does |
| `has_attachment_in_category` | `model_part_visibility` | category(ies) | a fitted attachment has that `attachment_category` |
| `missing_attachment_in_category` | `model_part_visibility` | category(ies) | none does |
| `has_attachment_at_path` | `model_part_visibility` | slot-path prefix | an attachment sits at/below the path |
| `missing_attachment_at_path` | `model_part_visibility` | slot-path prefix | none does |
| `in_hands` | `model_part_visibility` | boolean | gun held vs standalone |
| `fire_mode` | `model_part_visibility` | `"single"`, `"burst"`, `"auto"` | selected fire mode matches |
| `not_fire_mode` | `model_part_visibility` | same | selected fire mode does not match |
| `ammo_count` | `model_part_visibility` | integer, or `"ammo_count <op> <n>"` | magazine count comparison |
| `is_reloading` | `model_part_visibility` | boolean | a reload is running |
| `is_empty_reload` | `model_part_visibility` | boolean | the running reload started empty |
| `is_aiming` | `model_part_visibility` | boolean | aiming down sights |
| `ammoCount <op> <n>` | **animation lists**, HUD `condition`, `model_part_visibility` shorthand | string | magazine count comparison |
| `ammo_count <op> <n>` | **reload steps**, `model_part_visibility` shorthand | string | staged count (`-1` = empty) in reloads; plain count in visibility |
| `reload_count <op> <n>` | reload steps | string | magazine count at reload start |
| `ammoCount <op> <n>` (in a reload step) | reload steps | string | same as `reload_count` |
| `reload_inserted_count <op> <n>` | reload steps (staged) | string | reload iteration counter |
| `low_ammo` | HUD `condition` | word | at/below the configured `threshold` |
| `using_attachment` | reload steps, `magazine_override` steps | boolean | a magazine override is active |
| `using_extended_mag_attachment` | reload steps | boolean | deprecated spelling of `using_attachment` |
| `*`, `""`, absent | everywhere | — | no condition (always applies) |

---

## 8. Gotchas & limits

- **One language per place.** `fire_mode` exists only as an object key in `model_part_visibility`; an animation list
  only reads `ammoCount <op> <integer>`; a reload step reads the reload variables; the sound feature reads tag groups.
- **`single` vs `semi`.** Author `"firing_mode": ["semi", ...]` in the weapon, but write `"fire_mode": "single"` in a
  condition.
- **`ammo_count` vs `ammoCount` in reloads.** `ammo_count == -1` means empty in the staged spelling; `ammoCount == 0`
  and `reload_count == 0` mean empty in the plain spelling. Do not mix them in one reload list.
- **`not` takes one condition**, never an array: `{ "not": { "any": [ ... ] } }`.
- **An unsupported condition skips its entry** (and logs one warning naming the exact file and pointer). It is never
  guessed as true or false, so a typo can never make a bone hide or a clip play by accident.
- **`random` never overrides a deterministic match** — in every list the non-random entry wins.
- **Unknown live values keep the model safe**: in a preview, a dropped item or the editor, `model_part_visibility`
  rules that need live state simply do not speak.
- **`is_attached_to_the_weapon` on a gun** is meaningless and dropped with one warning.
- **Fire modes are case-insensitive**, everything else (ids, groups, slots, categories, paths) compares exactly.
- **`*` means "no condition"**, not "everything matches" — a rule with `when: "*"` applies unconditionally.

---

## 9. Worked examples (one per place)

**Visibility — fold the iron sights when any optic is fitted**

```jsonc
{ "part_name": "iron_sights", "visible": false,
  "when": { "any": [ { "has_attachment_group": "arg_scope_default" },
                     { "has_attachment_group": "arg_sights_default" } ] } }
```

**Sound — a quieter, different shot while a suppressor is fitted**

```jsonc
{ "fire_suppressed_sounds": [ { "sound": "arg_pack:item.weapon.suppressed",
                                "when": { "supports_attachment_tag_groups": "arg_suppressors_default" } } ] }
```

**Sound — one reload sound for two different magazines**

```jsonc
{ "reload_empty_sounds": [ { "sounds": ["arg_pack:weapons/assault_rifles/akr74ru/reload_empty_ext"],
                             "volume": 1.6,
                             "when": { "supports_attachments": ["arg_pack:extended_mag_1", "arg_pack:drum_mag"] } } ] }
```

**Animation list — a clip for the drum or extended magazine**

```jsonc
"idle_anims": [
  { "name": "anim.model.idle_drum", "duration": 2.0,
    "when": { "supports_attachments": ["arg_pack:drum_mag", "arg_pack:extended_mag_1"] } },
  { "name": "anim.model.idle", "duration": 2.0 }
]
```

**Animation list — last-round and empty fire clips, plus a random flourish**

```jsonc
"fire_anims": [
  { "name": "anim.model.fire_last",  "duration": 0.5, "when": "ammoCount == 1" },
  { "name": "anim.model.fire_empty", "duration": 0.4, "when": "ammoCount == 0" },
  { "name": "anim.model.fire_b",     "duration": 0.5, "when": ["ammoCount > 1", "random"] },
  { "name": "anim.model.fire",       "duration": 0.5, "when": "ammoCount > 1" }
]
```

The last line is the deterministic default, so the random `fire_b` only plays for the counts the plain `fire` does not
already claim — see §1.1.

**Reload step — the empty-magazine opening clip, only with an extended magazine fitted**

```jsonc
{ "phase": "start", "animation": "anim.model.reload_ext_empty", "duration": 0.7,
  "using_attachment": true, "when": "reload_count == 0" }
```

**HUD — a coin-flipped warning only while the magazine is nearly out**

```jsonc
"low_ammo_text_on_crosshair": { "enabled": true, "threshold": 0.25,
                                "condition": "ammoCount < 5 && random" }
```




