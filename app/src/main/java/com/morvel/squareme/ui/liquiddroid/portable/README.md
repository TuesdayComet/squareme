# LiquidDroid portable glass source

This folder contains the standalone Portable Compose glass implementation copied from LiquidDroid.

- Upstream project: https://github.com/NiladriHazra/LiquidDroid
- Upstream file: `library/portable/src/main/kotlin/dev/liquiddroid/portable/RuneBackdrop.kt`
- Upstream license: Apache License 2.0 (see `LICENSE`).
- Kotlin package is intentionally preserved as `dev.liquiddroid.portable`.

## Integration API

The source exposes:

- `rememberRuneBackdrop()`
- `Modifier.runeSource(backdrop)`
- `Modifier.runeGlass(backdrop, shape, tint, fallback, blur)`

Use one `RuneBackdrop` per Compose screen. Put the content to be sampled in a sibling container with `runeSource(backdrop)` and put the glass foreground surface in a separate sibling with `runeGlass(...)`.

The portable implementation has no native ABI requirement and declares minSdk 26 upstream. Squareme currently targets minSdk 29. Android 8–11 use the opaque fallback surface; live glass sampling is available on supported hardware/API levels (the upstream source uses a graphics layer from API 31 and runtime refraction from API 33).

Squareme uses this vendored source through `ui/liquiddroid/LiquidGlassTheme.kt`. The Liquid Glass theme is gated to Android 15 (API 35) and applies the backdrop to the home Tiles screen and the Tools rail. The original Metro Classic and Metro Modern modes remain separate.
