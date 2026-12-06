# Oryn launcher · Le pli

A redrawn rendition of the supplied monochrome book mark, not a reconstruction of its source vector. The smaller page grounds the mark; the taller page keeps the curved lift. The left page curls inward into the spine, while the near-vertical right face opens above its swept lower return. Negative space separates the return so its direction is legible in a single tint.

- `oryn-bookfold.svg` is the three-contour master in a 108 × 108 design field.
- Paper `#FAFAFA` and charcoal `#131313` are neutral values from the current app theme. User-selected app accents and reader colours are independent of the launcher. Android chooses its own colours for themed icons.
- Adaptive standard and round entries share one opaque background and the exact same foreground/monochrome geometry. The launcher applies the mask. The same three paths are also used in the five legacy PNG densities and their round variants.
- The fennec is a separate in-app mascot, not part of this launcher replacement. Navigation, launcher identity and saved settings are unchanged.

Validation: verify vector path parity, legacy densities and rendered masks at small sizes, then link all launcher layers with AAPT2. Before publishing, verify a signed Android install/upgrade and a real launcher with themed icons enabled. The colour in the design board is illustrative, not an Android screenshot.

[Android adaptive icon guidance](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive)
