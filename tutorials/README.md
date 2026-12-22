# Tutorials

Short, follow-along guides for the content pack features, each as Markdown (easy to copy the JSON from) and as a PDF
(easy to read / print).

| guide | what it covers | files |
|---|---|---|
| Sound feature | `"feature_type": "sound"` — per-sound rules, variants, volume, pitch spread, the two attachment-group conditions, `random`, precedence and the suppressed-shot chain; plus animation keyframes (`sound_effects`, `particle_effects`, `timeline`) in any animation | `sound_feature_guide.md`, `sound_feature_guide.pdf` |
| Model part visibility | `"feature_type": "model_part_visibility"` — show/hide bones by attachment, slot, group, category, ammo, fire mode, aiming, reload; plus connectors, slots and special attachments per gun | `model_part_visibility_guide.md`, `model_part_visibility_guide.pdf` |

## Regenerating the PDFs

The PDFs are produced from the Markdown with a tiny dependency-free script (no Python packages needed):

```bash
python3 tutorials/make_guide_pdf.py tutorials/sound_feature_guide.md tutorials/sound_feature_guide.pdf
python3 tutorials/make_guide_pdf.py tutorials/model_part_visibility_guide.md tutorials/model_part_visibility_guide.pdf
```

The root-level `model_part_visibility_guide.md` is a copy of the guide here.
