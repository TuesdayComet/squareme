# Squareme

**A Metro-inspired Android launcher with a customizable, tile-based home screen.**

Squareme is an independent, open-source Android launcher inspired by the visual language of Windows Phone and Metro UI. It brings colorful tiles, flexible layouts, live information, and extensive appearance customization to Android.

> [!NOTE]
> **Work in progress**
>
> Squareme is actively developed. Features and behavior may change between versions, and some devices or Android versions may behave differently. Bug reports and constructive feedback are welcome.

## Features

### Home screen and tiles
- Customizable tile-based home screen
- Resizable tiles and flexible layouts
- Square, rounded, and circular tile shapes
- App shortcuts and folders
- Live notification tiles
- Clock, date, and weather tiles

### Appearance and personalization
- Classic, Modern, and Liquid Glass appearance styles
- Custom wallpapers and accent colors
- Adjustable tile transparency
- Themed icon support, including Lawnicons
- Customizable tile layouts and appearance settings

### Music and controls
- Music playback controls on the home screen
- Compact 2×2 music tile with album artwork and playback controls
- Larger 4×2 music tile with track information and controls

### Languages
- English
- Arabic
- German
- Spanish
- Japanese
- Russian
- Turkish

The available features and translations may evolve as development continues.

## Screenshots

The screenshots below show Squareme's home screen and customization experience.

<table>
  <tr>
    <td align="center"><img src="screenshots/screenshot1.jpeg" alt="Squareme screenshot 1" width="100%"></td>
    <td align="center"><img src="screenshots/screenshot2.jpeg" alt="Squareme screenshot 2" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots/screenshot3.jpeg" alt="Squareme screenshot 3" width="100%"></td>
    <td align="center"><img src="screenshots/screenshot4.jpeg" alt="Squareme screenshot 4" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots/screenshot5.jpeg" alt="Squareme screenshot 5" width="100%"></td>
    <td align="center"><img src="screenshots/screenshot6.jpeg" alt="Squareme screenshot 6" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots/screenshot7.jpeg" alt="Squareme screenshot 7" width="100%"></td>
    <td align="center"><img src="screenshots/screenshot8.jpeg" alt="Squareme screenshot 8" width="100%"></td>
  </tr>
</table>

## Installation

If an installable build is available, download the APK from the [GitHub Releases](https://github.com/TuesdayComet/squareme/releases) page.

Squareme requires **Android 10 (API 29) or newer**. Availability of individual features may depend on the Android version and device.

Only install APKs that you trust and that come from a source you can verify.

## Build from source

### Requirements

- Android Studio with support for the project's Android Gradle Plugin
- Android SDK, including the platform and build tools required by the project
- A compatible JDK for the project's Gradle version and Gradle configuration
- An Android 10 (API 29) or newer device, or a compatible emulator

**JDK note:** Use the JDK version configured or required by the Gradle project. Gradle 9 requires JDK 17 or newer to run; if the project configures a newer Gradle daemon JVM, use that configured version. The JDK used to run Gradle is separate from the Java/Kotlin bytecode target.

### Build steps

1. Clone the repository:

   ```bash
   git clone https://github.com/TuesdayComet/squareme.git
   cd squareme
   ```

2. Open the project in Android Studio.
3. Allow Gradle to sync and download the required dependencies.
4. Select a device or emulator running Android 10 (API 29) or newer.
5. Build and run the app from Android Studio.

You can also build a debug APK from the project root using the Gradle wrapper:

```bash
./gradlew assembleDebug
```

If the wrapper script does not have execute permission, run:

```bash
bash gradlew assembleDebug
```

If you encounter a build issue, open an [Issue](https://github.com/TuesdayComet/squareme/issues) and include the relevant error message, Android Studio version, and JDK version. Do not include private keys, passwords, signing credentials, or personal machine configuration files.

## Contributing

Contributions, bug reports, and feature suggestions are welcome.

You can help by:
- Reporting reproducible bugs
- Suggesting improvements or new features
- Improving existing functionality
- Submitting pull requests
- Improving documentation and translations

For code changes, please keep pull requests focused and include a clear description of the change and how it was tested.

## Third-party credits

Squareme uses or builds upon open-source projects and libraries, including:

- [Lawnicons](https://github.com/LawnchairLauncher/lawnicons) — Lawnchair team and contributors (Apache License 2.0)
- [AndroidSVG](https://github.com/BigBadaboom/androidsvg) — Paul LeBeau / Cave Rock Software (Apache License 2.0)
- [Jetpack Compose and AndroidX](https://github.com/androidx/androidx) — Android Open Source Project contributors (Apache License 2.0)
- [LiquidDroid](https://github.com/NiladriHazra/LiquidDroid) — Niladri Hazra (Apache License 2.0)

Third-party components, libraries, and assets remain subject to their respective licenses and attribution requirements.

Please also refer to the in-app **Settings → Licenses** section and the relevant third-party license files for details.

## Disclaimer

Squareme is an independent project inspired by the Windows Phone and Metro UI design language.

It is **not affiliated with, endorsed by, sponsored by, or associated with Microsoft Corporation**.

All third-party names, trademarks, and logos belong to their respective owners.

## License

Original Squareme source code and materials that the developer has the right to release are dedicated to the public domain under **[The Unlicense](https://unlicense.org/)**.

See the `LICENSE` file for the full license text.

Third-party components, libraries, and assets are excluded from this dedication and remain subject to their own licenses.

---

Made for everyone who still loves the tile-based home screen experience. 💙
