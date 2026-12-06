# Oryn launcher · La reliure

The user-approved silhouette keeps the low round left page and the raised right page of the original reference. An opaque graphite face sits between them and turns inward. Its overlaps are deliberate so no background shows between the pages.

- `oryn-bookfold.svg` is the three-contour master in a 108 × 108 design field.
- The standard icon uses neutral paper and graphite on charcoal. Reader presets and user-selected app accents are independent.
- Both adaptive entries use the same foreground contours. The themed layer requests one system tint, drawing the folded face at 62% alpha. The themed colours in the board are illustrative; launcher rendering still needs a device check.
- Standard and round PNGs use the same contours at the five legacy densities, with the launcher field cropped to 72 units.
- The fennec is a separate in-app mascot, not part of this launcher replacement. Navigation, launcher identity and saved settings are unchanged.

Validation: verify vector path parity, legacy densities and rendered masks at small sizes, then link all launcher layers with AAPT2. Before publishing, verify a signed Android install/upgrade and a real launcher with themed icons enabled. The colour in the design board is illustrative, not an Android screenshot.

[Android adaptive icon guidance](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive)
