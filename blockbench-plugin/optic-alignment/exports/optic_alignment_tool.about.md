# Optic Alignment Tool

Align weapon optics in Blockbench 5.2.x with measured world-space geometry instead of eyeballing.

The plugin reads the actual rendered geometry of the scope camera, overlay, reticle, aperture and
aperture ring, computes each component's real centre, and translates the geometry so that every
centre lies on the camera's optical axis. Parent rotations, nested groups, cube rotation, remote
pivots and polygon meshes are all accounted for.

**Non-destructive by design**

- one undo step per alignment (Ctrl+Z reverts everything at once)
- a Reset / Revert button restores the recorded pre-alignment values
- UVs, cube sizes, mesh topology, materials, textures and the camera are never modified
- only positions and the pivots that belong to them are translated
- missing or ambiguous components stop the operation with a clear explanation instead of guessing

**Panel**

- Analyze Optic: measures and reports every component
- Auto Align: applies the corrections
- Preview: draws the optical axis, the camera anchor and the measured centres in the viewport
- Reset / Revert: restores the previous state
- The report lists component status, measured centre, distance to the axis and whether each
  component is aligned, plus the optical axis and the object that defined it

**Notes**

- Install the file as `optic_alignment_tool.js`; Blockbench identifies local plugins by file name.
- The camera forward axis is configurable and defaults to -Z, matching Minecraft/Bedrock cameras.
- Works with a Cameras-plugin camera element, a bone named `camera`, or the `scope_view` bone alone.
