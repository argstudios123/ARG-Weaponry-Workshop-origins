# Tutorials

Short, follow-along guides for the content pack features, each as Markdown (easy to copy the JSON from) and as a PDF
(easy to read / print).

| guide | what it covers | files |
|---|---|---|
| Sound feature | `"feature_type": "sound"` — per-sound rules, variants, volume, pitch spread, `when` by attachment tag group **or** attachment id, `random`, precedence and the suppressed-shot chain; plus animation keyframes (`sound_effects`, `particle_effects` with locator + `pre_effect_script`, `timeline` instructions) in any animation | `sound_feature_guide.md`, `sound_feature_guide.pdf` |
| Conditions (all of them) | every condition the mod reads: `model_part_visibility`'s full `when` tree, the `sound` feature's `when`, animation-list `when` (ammo string or attachment object), reload-sequence `when` and attachment gates, the HUD low-ammo `condition`, the shared `random` / `*` / `&&` rules and a master index of every key | `conditions_guide.md`, `conditions_guide.pdf` |
| Model part visibility | `"feature_type": "model_part_visibility"` — show/hide bones by attachment, slot, group, category, ammo, fire mode, aiming, reload; plus connectors, slots and special attachments per gun | `model_part_visibility_guide.md`, `model_part_visibility_guide.pdf` |

## Regenerating the PDFs

The PDFs are produced from the Markdown with a tiny dependency-free script (no Python packages needed):

```bash
python3 tutorials/make_guide_pdf.py tutorials/sound_feature_guide.md tutorials/sound_feature_guide.pdf
python3 tutorials/make_guide_pdf.py tutorials/model_part_visibility_guide.md tutorials/model_part_visibility_guide.pdf
python3 tutorials/make_guide_pdf.py tutorials/conditions_guide.md tutorials/conditions_guide.pdf
```

The root-level `model_part_visibility_guide.md` is a copy of the guide here. The three guides cross-reference each
other: start with `conditions_guide.md` for every condition key, then open the feature guide you are working on.
