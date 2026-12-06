# Oryn launcher · Le pli

A redrawn rendition of the supplied monochrome book mark, not a reconstruction of its source vector. The smaller page grounds the mark; the taller page keeps the curved lift. The transparent spine opens from 4.4 dp near the top of the crease to roughly 7 dp at its widest. The turned page’s inner curve gives the fold depth without a stroke, gradient, or shadow.

- `oryn-bookfold.svg` is the two-contour master in a 108 × 108 design field.
- Paper `#FAFAFA` and charcoal `#131313` are neutral values from the current app theme. User-selected app accents and reader colours are independent of the launcher. Android chooses its own colours for themed icons.
- Adaptive standard and round entries share one opaque background and the exact same foreground/monochrome geometry. The launcher applies the mask. The two paths are also used in the five legacy PNG densities and their round variants.
- The fennec is a separate in-app mascot, not part of this launcher replacement. Navigation, launcher identity and saved settings are unchanged.

Validation: verify vector path parity, legacy densities and rendered masks at small sizes, then link all launcher layers with AAPT2. Before publishing, verify a signed Android install/upgrade and a real launcher with themed icons enabled. The colour in the design board is illustrative, not an Android screenshot.

[Android adaptive icon guidance](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive)
