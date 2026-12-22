# Model Part Visibility — Content Creator Guide

The `model_part_visibility` feature lets you show or hide specific bones/parts on your **weapon**, **attachment**, or **ammunition** models dynamically based on fitted attachments, ammo count, fire mode, reloading, aiming, or whether the gun is held in hand.

> **Related guides:** `conditions_guide.md` (the master reference of every condition key in the mod, and the `when` object
> the animation lists and the reload steps accept), `sound_feature_guide.md` (per-sound rules and animation keyframes,
> which use the same attachment vocabulary).

---

## 1. Where to Put It

Add a `model_part_visibility` block inside `advanced_features` in any weapon, attachment, or ammunition JSON:

```jsonc
{
  "advanced_features": [
    {
      "feature_type": "model_part_visibility",
      "model_parts": [
        // Your rules go here
      ]
    }
  ]
}
```

- Only the **first** `model_part_visibility` entry in `advanced_features` is used (a second one is ignored with a warning).
- Hiding a parent bone automatically hides **all of its child bones and cubes**.
- Any bone without a rule stays **visible by default**.
- If multiple rules target the same bone, the **last rule that applies (speaks) wins**.

---

## 2. How a Rule Works

Each entry inside `model_parts` has three fields — one unified snake_case schema:

```jsonc
{
  "part_name": "iron_sights",   // required: exact bone name, or a wildcard like "sight_*"
  "visible": false,             // optional: true or false (default: true)
  "when": {                     // optional: object or shorthand string
    "has_attachment_group": "arg_scope_default"
  }
}
```

### How `visible` and `when` work together

| `visible` | When `when` is **true** | When `when` is **false** |
|---|---|---|
| `true` (default) | Bone is **shown** | Bone is **hidden** |
| `false` | Bone is **hidden** | Bone is **shown** |

- **No `when`**, an **empty `when: {}`**, or `"when": "*"` / `""` → the rule always applies: the bone is always shown (`visible: true`) or always hidden (`visible: false`).
- **`when` is a shorthand string** → treated as an ammo comparison, e.g. `"when": "ammo_count == 0"`.
- **Multiple keys in one `when` object** → implicit **AND** (all keys must hold).
- **Wildcards**: use `*` in `part_name` to match multiple bones at once (e.g. `"sight_*"` matches `sight_front`, `sight_rear`, `sight_post`; `"*"` matches every bone).
- **Safe previews**: if a condition asks for live info that doesn't exist in a draw (like ammo or aiming inside a preview or on a dropped item), the condition evaluates to **unknown** and the rule stays silent instead of hiding your model.

> Multiple rules for the same bone are evaluated in declaration order; the last rule that speaks wins. A rule whose condition is `unknown` does not speak.

---

## 3. Condition Reference (everything lives inside `when`)

### Combining Conditions (Logic)

You can nest these as deeply as you want. Each child may be an object condition or a shorthand string.

| Key | Value | Meaning |
|---|---|---|
| `all` | Array of conditions | **AND** — every condition in the list must be true |
| `any` | Array of conditions | **OR** — at least one condition in the list must be true |
| `not` | Single condition (object or string) | **NOT** — flips true ↔ false *(wrap arrays inside `any`/`all`)* |

### Attachment Conditions

All attachment list keys accept either a **single string** or an **array of strings**.

| Key | Matches when... |
|---|---|
| `is_attached_to_the_weapon` | `true` when drawn as part of a gun's attachment stack, `false` standalone *(boolean)* |
| `has_attachment` / `missing_attachment` | A specific attachment ID (`namespace:path`) is fitted / not fitted |
| `has_attachment_group` / `missing_attachment_group` | Any fitted attachment declares one of the named `attachment_tag_groups` / none does |
| `has_attachment_in_slot` / `missing_attachment_in_slot` | Any fitted attachment occupies one of the named slots (checks every segment of nested slot paths) / none does |
| `has_attachment_in_category` / `missing_attachment_in_category` | Any fitted attachment has one of the named `attachment_category` values / none does |
| `has_attachment_at_path` / `missing_attachment_at_path` | Any fitted attachment sits at or underneath the named slot path (e.g. `"scope"` matches both `"scope"` and `"scope/accessory"`) / none does |

**Shipped-pack aliases (still accepted inside `when`):**

| Shipped key | Same as |
|---|---|
| `supports_attachment`, `supports_attachments`, `has_attachments` | `has_attachment` |
| `does_not_support_attachment`, `does_not_supports_attachment`, `does_not_support_attachments`, `does_not_supports_attachments`, `missing_attachments` | `missing_attachment` |
| `supports_attachment_tag_groups` | `has_attachment_group` |
| `does_not_support_attachment_tag_groups`, `does_not_supports_attachment_tag_groups` | `missing_attachment_group` |

### Live Gun & Render State Conditions

| Key | Value | Matches when... |
|---|---|---|
| `in_hands` | `true` or `false` | Gun is held in first-person or third-person (`true`) vs. dropped on ground, item frame, shelf, or GUI (`false`) |
| `fire_mode` / `not_fire_mode` | String or array (`"single"`, `"burst"`, `"auto"`) | Current fire mode matches / does not match (case-insensitive) |
| `ammo_count` | Integer (`0`) **or** string (`"ammo_count < 5"`) | Exact ammo count or comparison (`==`, `!=`, `>`, `>=`, `<`, `<=`) |
| `is_reloading` | `true` or `false` | A reload is currently in progress |
| `is_empty_reload` | `true` or `false` | Reloading while the magazine is empty |
| `is_aiming` | `true` or `false` | Player is aiming down sights |

### Shorthand String Conditions

Anywhere a condition is expected (directly as `when`, or inside `all`, `any`, and `not`), you can write an ammo comparison directly as a string:

```jsonc
"when": "ammo_count == 0"
"ammo_count != 0"
"ammo_count < 5"
"ammo_count >= 12"
```

- Format: `ammo_count <operator> <integer>` separated by spaces (`==`, `!=`, `>`, `>=`, `<`, `<=`).
- The shipped spelling `ammoCount <operator> <integer>` is also accepted so existing packs keep working.
- `"*"` or a blank string means “always true”.

> **The same attachment keys work in three more places.** `has_attachment` / `supports_attachments` (and the group keys)
> are also read by the **`sound` feature**, by the **animation lists** (`idle_anims`, `fire_anims`, `inspect_anims`,
> `draw_anims`, `holster_anims`) and by the **reload steps** as their `when` **object** — one vocabulary, one meaning.
> See `conditions_guide.md` §3 (sound), §4.1 (animation lists) and §5 (reload steps).

---

## 4. Practical Examples

### Fold iron sights when any optic is mounted
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    {
      "part_name": "iron_sights_up",
      "visible": true,
      "when": { "has_attachment_group": ["arg_scope_default", "arg_sights_default"] }
    },
    {
      "part_name": "iron_sights_folded",
      "visible": false,
      "when": { "has_attachment_group": ["arg_scope_default", "arg_sights_default"] }
    }
  ]
}
```

### Hide rail covers only when an attachment is placed on that rail
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    {
      "part_name": "rail_cover_*",
      "visible": false,
      "when": { "has_attachment_at_path": "rail" }
    }
  ]
}
```

### Hide bullets inside a transparent magazine as ammo runs out
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    { "part_name": "bullet_1", "visible": true, "when": "ammo_count >= 1" },
    { "part_name": "bullet_2", "visible": true, "when": "ammo_count >= 2" },
    { "part_name": "bullet_3", "visible": true, "when": "ammo_count >= 3" },
    { "part_name": "empty_follower", "visible": true, "when": "ammo_count == 0" }
  ]
}
```

### Hide an illuminated reticle when empty, reloading, or dropped
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    {
      "part_name": "reticle",
      "visible": false,
      "when": {
        "any": [
          "ammo_count == 0",
          { "is_reloading": true },
          { "in_hands": false }
        ]
      }
    }
  ]
}
```

### Fire-mode selector indicator + aiming-only part
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    { "part_name": "selector_auto", "visible": true, "when": { "fire_mode": ["auto", "burst"] } },
    { "part_name": "ads_lens_ring", "visible": true, "when": { "is_aiming": true } }
  ]
}
```

### Nested logic (show backup sight only when loaded AND no scope or piggyback optic is mounted)
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    {
      "part_name": "backup_sight",
      "visible": true,
      "when": {
        "all": [
          "ammo_count > 0",
          {
            "not": {
              "any": [
                { "has_attachment_in_category": "scope" },
                { "has_attachment_at_path": "scope/accessory" }
              ]
            }
          }
        ]
      }
    }
  ]
}
```

### Attachment-only rule (show an overlay only while the gun is held)
```jsonc
{
  "attachment_id": "arg_pack:my_scope",
  "advanced_features": [
    {
      "feature_type": "model_part_visibility",
      "model_parts": [
        { "part_name": "scope_overlay", "visible": true, "when": { "in_hands": true } }
      ]
    }
  ]
}
```

### Standalone-only rule (hidden while mounted on a gun)
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    {
      "part_name": "scope_overlay",
      "visible": true,
      "when": { "is_attached_to_the_weapon": false }
    }
  ]
}
```

---

## 5. Connectors, Slots & Special Attachments per Gun

When your pack has one attachment that should behave or look differently depending on the gun, or an attachment that
mounts on another attachment, three things work together: **connectors** (where it can sit), **tag groups** (what is
compatible) and the **attachment conditions** below (what a rule can ask about what is fitted).

### 5.1 A connector is a bone

| bone name | meaning |
|---|---|
| `ac_<slot>` | official connector; use it on attachments (and hosts if you like) |
| `am_<slot>` | the shipped weapon-side mount spelling; still accepted on a host |

The **slot name** is the part after the prefix, lower-cased: `am_scope` -> `scope`, `am_grip` -> `grip`,
`am_muzzle` -> `muzzle`, `am_stocks` -> `stocks`. A slot is a physical mount point, not a category.

- `has_attachment_in_slot` / `missing_attachment_in_slot` - something is (or is not) fitted in that slot; every segment
  of a nested slot path is checked, so `"scope"` also matches `scope/accessory`.
- `has_attachment_at_path` / `missing_attachment_at_path` - something sits at or under that slot-path prefix
  (`"scope"` matches `scope` and `scope/accessory`, `"scope/accessory"` matches only the nested one).

Both ask about what is **fitted right now**, never about which slots a host offers.

### 5.2 Which gun accepts which attachment

```jsonc
// in the WEAPON json
"supported_attachment_tag_groups": [
  "arg_sights_default", "arg_suppressors_default", "arg_grips_default",
  "arg_stocks_default", "arg_rifle_mags", "arg_short_mags"
]

// in the ATTACHMENT json (attachment_groups is read too)
"attachment_tag_groups": [ "arg_muzzle_default", "arg_suppressors_default" ]
```

These same group names are what the visibility conditions below test, and what the `sound` feature tests with
`supports_attachment_tag_groups` / `does_not_supports_attachment_tag_groups`.

### 5.3 Rules written in an ATTACHMENT json

Attachment rules can see the whole fitted stack (including the attachment itself), so they are the way to make one
attachment look special:

| condition | use it for |
|---|---|
| `is_attached_to_the_weapon` | `true` while mounted on a gun, `false` for inventory / GUI / ground / shelf |
| `has_attachment_in_slot` / `has_attachment_at_path` | react to what sits on its own connector or a sibling slot |
| `has_attachment_group` / `missing_attachment_group` | react to the kinds of attachment that are fitted |
| `has_attachment` / `missing_attachment` | react to one exact attachment id |

> Remember the shipped tip: on a scope, `has_attachment_in_category: "scope"` is already true for the scope itself.
> Use `is_attached_to_the_weapon`, a different group/id, or a nested slot path (`scope/accessory`) instead.

### 5.4 Examples

#### Attachment-only detail while mounted (no promo stand in hand)
```jsonc
{
  "attachment_id": "arg_pack:my_plate",
  "advanced_features": [
    {
      "feature_type": "model_part_visibility",
      "model_parts": [
        { "part_name": "display_stand", "visible": false, "when": { "is_attached_to_the_weapon": true } },
        { "part_name": "display_stand", "visible": true,  "when": { "is_attached_to_the_weapon": false } }
      ]
    }
  ]
}
```

#### Scope shows its piggyback mount only while a red dot sits on its own connector
```jsonc
{
  "attachment_id": "arg_pack:my_scope",
  "advanced_features": [
    {
      "feature_type": "model_part_visibility",
      "model_parts": [
        { "part_name": "piggyback_rail", "visible": true,
          "when": { "has_attachment_at_path": "scope/accessory" } },
        { "part_name": "piggyback_cover", "visible": true,
          "when": { "missing_attachment_at_path": "scope/accessory" } }
      ]
    }
  ]
}
```

#### One attachment, different look per gun family
```jsonc
{
  "attachment_id": "arg_pack:my_adapter",
  "advanced_features": [
    {
      "feature_type": "model_part_visibility",
      "model_parts": [
        // only on guns that can take a grip (the gun lists arg_grips_default), and only while mounted
        { "part_name": "grip_plate", "visible": true,
          "when": { "all": [ { "is_attached_to_the_weapon": true },
                             { "has_attachment_group": "arg_grips_default" } ] } },
        { "part_name": "grip_plate", "visible": false,
          "when": { "is_attached_to_the_weapon": false } },
        // hide the adapter's own rail cover while something is sitting on its connector
        { "part_name": "rail_cover_*", "visible": false,
          "when": { "has_attachment_in_slot": "scope" } }
      ]
    }
  ]
}
```

#### Gun side: ask about the slot instead of a group
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    // hide the folding irons whenever anything is mounted on the scope rail
    { "part_name": "iron_sights", "visible": false, "when": { "has_attachment_in_slot": "scope" } },
    // and show a rail cover only while that rail is empty
    { "part_name": "rail_cover", "visible": true, "when": { "missing_attachment_in_slot": "scope" } }
  ]
}
```

> There is no "which gun am I mounted on" condition: the pack expresses that with **compatibility groups**
> (`supported_attachment_tag_groups` on the gun, `attachment_tag_groups` on the attachment) and then tests those groups
> with `has_attachment_group`. That keeps one attachment usable on several guns while still letting each gun family look
> different.

---

## 6. Shipped Pack Compatibility

All existing shipped rules remain valid as written and parse with zero warnings. The shipped keys are accepted as aliases of the unified snake_case conditions:

```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    {
      "part_name": "sights",
      "visible": false,
      "when": {
        "supports_attachment_tag_groups": ["arg_scope_default", "arg_sights_default"],
        "ammo_count": "ammoCount > 0"
      }
    },
    {
      "part_name": "sights",
      "visible": true,
      "when": { "supports_attachment_tag_groups": ["arg_sights_default"] }
    }
  ]
}
```

- `visible: false` + `when` behaves exactly as before.
- `visible: true` + `when` is now fully active under the unified rule: it shows the bone while the condition holds and hides it otherwise (previously the rule only ever set visible and could not hide the bone on failure).
- `is_attached_to_the_weapon` is still dropped with one warning per **weapon** definition, because a gun is never mounted on another gun; it is valid on attachments and ammunition.
- `ammo_count` accepts `"ammoCount <op> <n>"` as well as `"ammo_count <op> <n>"`.

---

## 7. Preview & Unknown-State Safety

Some draw contexts do not know every live value. The condition evaluates to **unknown**, the rule does not speak, and the bone keeps its natural visibility:

| Context | Attachments | Ammo | Fire mode | In hands | Reload / empty reload / aiming |
|---|---|---|---|---|---|
| First-person held gun | known | known | known | `true` | known |
| Third-person held weapon | known | known | known | `true` | unknown |
| Ground / item frame / shelf / head | known | known | known | `false` | unknown |
| Standalone attachment / ammo | none fitted | unknown | unknown | unknown | unknown |
| Editor / recoil previews | preview configuration | unknown | unknown | unknown | unknown |

Three-valued logic for combinators:
- `all`: any **false** → **false**; otherwise any **unknown** → **unknown**; else **true**.
- `any`: any **true** → **true**; otherwise any **unknown** → **unknown**; else **false**.
- `not`: flips **true** ↔ **false**; **unknown** stays **unknown**.

---

## 8. Common Gotchas & Limits

- **One schema only** — rules use `part_name` + `visible` + `when`. The old Point Blank-style camelCase keys (`condition`, `name`, `allOf`, `anyOf`, `hasAttachment*`, `doesNotHaveAttachment*`, `isGunInHands`, `selectedFireMode`, `unselectedFireMode`, `ammoCount` as a key, `isReloading`, `onEmptyReload`, `isAiming`) are removed; using one logs a warning pointing at the exact key and skips that rule.
- **No arrays directly under `not`** — write `{"not": {"any": [...]}}` instead of `{"not": [...]}`.
- **Wildcards (`*`) only work in `part_name`**, not inside attachment IDs, groups, slots, categories, or fire modes.
- **Don't use `is_attached_to_the_weapon` on gun JSONs** — guns can't be attached to other guns, so that rule is dropped with a warning on weapon definitions.
- **`all` / `any` must be arrays**; `not` must be a single object or string.
- **`ammo_count` strings** need the exact grammar `ammo_count <operator> <integer>` (spaces required); `*` or blank is always true.
- **Bad rules won't crash your pack** — if one rule has a typo, an unknown key, or a wrong value type, the loader logs a warning pointing to the exact pack file and JSON pointer and skips only that rule; the remaining rules and the item still work. Malformed rules never produce an error that rejects the item.
- **Unknown bone names** (or a wildcard that matches nothing) are reported once per item/model and skipped.
- **Last rule that speaks wins** for a bone, but a hidden parent bone always hides its entire descendant subtree regardless of child rules.

---

## 9. Performance Notes

- Rules are parsed and compiled **once per definition at content load**; rendering never parses JSON or splits strings.
- Attachment-only conditions are cached per fitted configuration.
- Live conditions (`ammo_count`, `fire_mode`, `in_hands`, `is_reloading`, `is_empty_reload`, `is_aiming`) are evaluated once per draw with simple comparisons.
- A compiled resolver is reused per item and model until the next content reload clears all render caches.

---

## 10. More Examples — Guns and Attachments

### In a gun JSON (weapon definition)

#### Gun example 1 — hide iron sights while any optic is fitted
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    {
      "part_name": "sights",
      "visible": false,
      "when": { "has_attachment_group": ["arg_scope_default", "arg_sights_default"] }
    }
  ]
}
```

#### Gun example 2 — stock swap: hide the default stock, show the adapter only with a stock
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    {
      "part_name": "default_stock",
      "visible": false,
      "when": { "has_attachment_group": "arg_stocks_default" }
    },
    {
      "part_name": "ar_stock_adapter",
      "visible": true,
      "when": { "has_attachment_group": "arg_stocks_default" }
    }
  ]
}
```

#### Gun example 3 — hide the default muzzle while a suppressor is fitted
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    {
      "part_name": "default_muzzle",
      "visible": false,
      "when": { "has_attachment_group": "arg_suppressors_default" }
    }
  ]
}
```

#### Gun example 4 — fire-mode selector bone per mode
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    {
      "part_name": "selector_auto",
      "visible": true,
      "when": { "fire_mode": ["auto", "burst"] }
    },
    {
      "part_name": "selector_single",
      "visible": true,
      "when": { "fire_mode": "single" }
    }
  ]
}
```

#### Gun example 5 — magazine bullets disappear as ammo runs out
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    { "part_name": "bullet_1", "visible": true, "when": "ammo_count >= 1" },
    { "part_name": "bullet_2", "visible": true, "when": "ammo_count >= 2" },
    { "part_name": "bullet_3", "visible": true, "when": "ammo_count >= 3" },
    { "part_name": "empty_follower", "visible": true, "when": "ammo_count == 0" }
  ]
}
```

#### Gun example 6 — hide a reticle when empty, reloading, or not in hands
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    {
      "part_name": "reticle",
      "visible": false,
      "when": {
        "any": [
          "ammo_count == 0",
          { "is_reloading": true },
          { "in_hands": false }
        ]
      }
    }
  ]
}
```

#### Gun example 7 — hide wildcard rail covers when an attachment sits on that rail
```jsonc
{
  "feature_type": "model_part_visibility",
  "model_parts": [
    {
      "part_name": "rail_cover_*",
      "visible": false,
      "when": { "has_attachment_at_path": "rail" }
    }
  ]
}
```

### In an attachment JSON

Attachment rules control the attachment's **own** model bones. Their conditions read the **parent gun's** fitted attachments and live state (ammo, fire mode, reload, aiming) plus `is_attached_to_the_weapon` for standalone vs mounted drawings.

#### Attachment example 1 — hide the overlay/reticle plate while standalone (shipped scope style)
```jsonc
{
  "attachment_id": "arg_pack:my_scope",
  "advanced_features": [
    {
      "feature_type": "model_part_visibility",
      "model_parts": [
        {
          "part_name": "scope_overlay",
          "visible": false,
          "when": { "is_attached_to_the_weapon": false }
        },
        {
          "part_name": "reticle",
          "visible": false,
          "when": { "is_attached_to_the_weapon": false }
        }
      ]
    }
  ]
}
```

#### Attachment example 2 — show the lens glass only while mounted on a gun
```jsonc
{
  "attachment_id": "arg_pack:my_scope",
  "advanced_features": [
    {
      "feature_type": "model_part_visibility",
      "model_parts": [
        {
          "part_name": "scope_glass",
          "visible": true,
          "when": { "is_attached_to_the_weapon": true }
        }
      ]
    }
  ]
}
```

#### Attachment example 3 — illuminated reticle visible only while aiming
```jsonc
{
  "attachment_id": "arg_pack:my_scope",
  "advanced_features": [
    {
      "feature_type": "model_part_visibility",
      "model_parts": [
        {
          "part_name": "illuminated_reticle",
          "visible": true,
          "when": { "is_aiming": true }
        }
      ]
    }
  ]
}
```

#### Attachment example 4 — hide the top rail cover when a nested accessory is fitted
```jsonc
{
  "attachment_id": "arg_pack:my_scope",
  "advanced_features": [
    {
      "feature_type": "model_part_visibility",
      "model_parts": [
        {
          "part_name": "top_rail_cover",
          "visible": false,
          "when": { "has_attachment_at_path": "scope/accessory" }
        }
      ]
    }
  ]
}
```
> The path is the gun-level slot path: `scope/accessory` means the accessory connector of an attachment installed in the `scope` slot. Adjust it to your own connector slot names.

#### Attachment example 5 — illuminated reticle only while loaded and not reloading
```jsonc
{
  "attachment_id": "arg_pack:my_scope",
  "advanced_features": [
    {
      "feature_type": "model_part_visibility",
      "model_parts": [
        {
          "part_name": "illuminated_reticle",
          "visible": true,
          "when": {
            "all": [
              "ammo_count > 0",
              { "not": { "is_reloading": true } }
            ]
          }
        }
      ]
    }
  ]
}
```

#### Attachment example 6 — backup irons visible only when no primary scope group is fitted
```jsonc
{
  "attachment_id": "arg_pack:my_reflex_sight",
  "advanced_features": [
    {
      "feature_type": "model_part_visibility",
      "model_parts": [
        {
          "part_name": "backup_irons",
          "visible": true,
          "when": { "missing_attachment_group": "arg_scope_default" }
        }
      ]
    }
  ]
}
```

> Tip: attachment rules see every fitted attachment on the gun, including the attachment itself. For example, on a scope attachment `has_attachment_in_category: "scope"` is already true while it is mounted; prefer `is_attached_to_the_weapon`, ammo/live state, other groups/ids, or `missing_attachment_group` when you want conditional detail.

