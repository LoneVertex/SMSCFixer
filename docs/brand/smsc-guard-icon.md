# SMSC Guard Icon: Folded Ribbon SIM-Prism

## Visual Identity

Starting with `v2.2.0`, SMSC Guard uses the **Folded Ribbon SIM-Prism** adaptive icon (replacing the v2.0.0 "The Routed Shield" icon):

- **Top Ribbon (Slot 0 — Vodafone):** Chamfered SIM top corner with an implied upper arrow flank in electric teal (`#14C8D1`) and inner fold shadow (`#0EA5B2`).
- **Bottom Ribbon (Slot 1 — Orange):** Matching SIM base with an implied lower arrow flank in warm amber (`#FFB547`) and inner fold shadow (`#D98A1F`).
- **Background:** Dark canvas (`#07152B`) with a subtle inner disc (`#0B1E38`, radius `40` dp).

## Technical Specifications

- **Adaptive Viewport:** `108 × 108` dp (`android:viewportWidth="108"`, `android:viewportHeight="108"`), centered at `(54, 54)`.
- **Safe Zone:** Both ribbons stay inside `x = 31..75` and `y = 26..82`, fitting within the Android `66` dp adaptive safe zone across circle, squircle, and rounded-square masks.
- **Dynamic Theming:** `ic_launcher_monochrome.xml` provides single-color `#FFFFFF` silhouettes of both ribbons for Android 13+ (API 33+) themed icons.

## Source & Derivatives

| Asset | Path | Purpose |
| :--- | :--- | :--- |
| Master Vector | `assets/brand/smsc-guard-icon.svg` | `1080 × 1080` SVG (`0 0 108 108` viewBox). |
| Master Raster | `assets/brand/smsc-guard-icon-master.png` | `1920 × 1920` RGBA PNG reference. |
| Mipmap Generator | `scripts/generate_launcher_assets.py` | Resizes master PNG into legacy mipmaps with circular masking for round icons. |
| Adaptive Foreground | `app/src/main/res/drawable/ic_launcher_foreground.xml` | API 26+ foreground vector drawables. |
| Adaptive Background | `app/src/main/res/drawable/ic_launcher_background.xml` | API 26+ dark surface and disc background. |
| Monochrome Layer | `app/src/main/res/drawable/ic_launcher_monochrome.xml` | API 33+ themed icon silhouette. |
| Adaptive Descriptors | `app/src/main/res/mipmap-anydpi-v26/` | XML linking background, foreground, and monochrome layers. |
| Legacy Mipmaps | `app/src/main/res/mipmap-*/ic_launcher*.png` | Pre-API 26 launcher PNGs (`mdpi` through `xxxhdpi`). |

## Usage Rules

Keep this mark for SMSC Guard app and LSPosed module branding. Do not embed carrier names or configuration strings in the icon, and preserve the `66` dp adaptive safe zone in future edits.
