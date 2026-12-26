<div align="center">

<img src="Logo.svg" width="128" height="128" alt="Bluke Logo" />

# Bluke

Bluke turns your Android phone into a Bluetooth keyboard, touchpad, gamepad, and multimedia remote without needing any host companion software.

[![Android](https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/kotlin-%237F52FF.svg?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![License: AGPL v3](https://img.shields.io/badge/License-AGPL%20v3-blue.svg?style=for-the-badge)](LICENSE)

<!-- F-Droid and GitHub badges by @flocke (CC BY-SA 3.0): https://f-droid.org/en/docs/Badges/ and https://github.com/Kunzisoft/Github-badge -->
<a href="https://play.google.com/store/apps/details?id=dev.arnv.bluke"><img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get Bluke on Google Play" height="80"></a>
<a href="https://f-droid.org/packages/dev.arnv.bluke/"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get Bluke on F-Droid" height="80"></a>
<a href="https://github.com/arnav-kr/Bluke/releases/latest"><img src="https://raw.githubusercontent.com/Kunzisoft/Github-badge/ac55e316561afb28013dc4e4711011a523828514/get-it-on-github.png" alt="Download Bluke from GitHub Releases" height="80"></a>

</div>

---

[Website source](website/index.html) · [Bluetooth replay guide](docs/Bluetooth-replay.md)

## Features

- Direct Bluetooth HID connection with no companion apps or server software running on the host
- Four input modes: Keyboard, Touchpad, Gamepad, and Multimedia remote
- 12 mechanical switch sound profiles and imported Mechvibes packs. Key sounds use media volume, even in silent mode. [Sound troubleshooting](docs/USAGE.md#no-sound-when-typing)
- Forward a USB keyboard, mouse or controller from **Passthrough** on Home. Wireless relay and custom controller layouts require **Settings → Experimental controls**. [Limitations and setup](docs/Customization.md)
- Multiple typing layouts (QWERTY, AZERTY, QWERTZ, Dvorak, Colemak, Russian ЙЦУКЕН) with optional `Shift + Space` cycling and one-shot or toggle modifiers
- Multiple keyboard geometries (60%, 65%, 75%) and custom themes with case, plate, and keycap styling
- Gamepad controller with live switching between Native, Android, and Web mappings
- Multimedia remote with presentation controls, touchpad, and phone volume button forwarding
- Phone Keyboard supports live shortcuts and editable drafts with suggestions and dictation on compatible keyboards
- Built for peak UX with haptic feedback, OLED black mode, and Material You dynamic theming


[Usage & troubleshooting guide](docs/USAGE.md) · [Changelog](CHANGELOG.md)

## Requirements

- **Android 9 (API level 28) or higher** with firmware supporting the Bluetooth HID Device profile. Profile availability depends on device chipset and OEM ROM.
- A host that accepts Bluetooth HID input. Windows, Linux, Android and ChromeOS are targets. Individual devices, games and controller mappings vary. [Mac, iPhone and iPad shortcuts](docs/USAGE.md#mac-iphone-and-ipad) are experimental. Pairing and individual controls still need hardware verification.

## Build and Installation

### Prerequisites

- Android Studio / JDK compatible with the project's Android Gradle Plugin.
- Android SDK 37.1 and JDK 17. The app targets API 37 and supports API 28 and later. See the [verification guide](docs/Verification.md).
- The included Gradle Wrapper.

### Setup and Compilation

1. **Clone the repository**:
   ```bash
   git clone https://github.com/arnav-kr/Bluke.git
   cd Bluke
   ```

2. **Build with Gradle**:
   ```bash
   ./gradlew assembleDebug      # Linux / macOS
   .\gradlew.bat assembleDebug  # Windows PowerShell
   ```

3. **Install on device**:
   Enable USB Debugging on your Android phone and run:
   ```bash
   ./gradlew installDebug
   ```

The debug APK is output to `app/build/outputs/apk/debug/app-debug.apk`.

## Star History

<a href="https://www.star-history.com/?repos=arnav-kr%2FBluke&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=arnav-kr/Bluke&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=arnav-kr/Bluke&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=arnav-kr/Bluke&type=date&legend=top-left" />
 </picture>
</a>

## License

This project is licensed under the [AGPL-3.0](LICENSE).

## Credits

* **[kbsim](https://github.com/tplai/kbsim)**: Part of mechanical switch audio assets are sourced from [kbs.im](https://kbs.im).

## Translation contributions

Help improve existing translations or add another language using the [translation guide](docs/TRANSLATING.md).

## Contributors

<a href="https://github.com/arnav-kr/Bluke/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=arnav-kr/Bluke" alt="Bluke Contributors" />
</a>

 See the [full contributor graph](https://github.com/arnav-kr/Bluke/graphs/contributors).