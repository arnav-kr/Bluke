# Changelog

All notable user-facing changes and improvements to Bluke are documented in this file.
For detailed usage instructions, see the [Usage Guide](docs/USAGE.md).

## [1.2.0] - Release candidate

### Highlights
- Use your phone keyboard to type live or edit a draft before sending. <!-- type -->
- Use the touchpad over your keyboard and customize extra keys. <!-- pad -->
- Key sounds now use media volume, even in silent mode. <!-- sound -->
- Forward a USB keyboard, mouse or controller from Passthrough on the home screen. <!-- optional -->

### Fixed
- Key previews and typing now use the same volume control. To mute typing, turn off Key sounds in Settings → Keyboard → Key sound packs.
- The touchpad number pad sends keypad digits and operators so apps can distinguish them from the top row of the keyboard.

### Changed
- Find release notes in Settings → About → Changelogs.
- Standard passthrough is available on Home. Wireless relay and custom controller layouts are off by default under Settings → Experimental controls.

### Known issues
- Bluetooth mouse movement can be uneven during passthrough. Some receivers may need to pair again after switching connections.
- Your phone cannot see the cursor on the connected device. Use a draft to review text before sending.

### Added
- Open the keyboard from Android Quick Settings or choose the Nintendo layout for the controller.
- Type with your phone keyboard and send clipboard text. You can stop a long paste.
- Arrange extra keys, including modifiers, arrows and shortcuts, in Settings → Keyboard → Phone Keyboard.
- Match the connected device’s keyboard layout or choose Unicode entry for supported characters on Linux, Windows and macOS.

## [1.1.0] - 2026-10-09

> [!IMPORTANT]
> **One-time re-pairing required:** Bluke 1.1 introduces a unified Bluetooth HID controller descriptor. When upgrading from 1.0.x, please unpair/forget Bluke on **both** devices and pair fresh using **Scan** in Bluke. This ensures your host operating system caches the updated descriptor correctly.

### Added
- **Multimedia Remote Mode:** A dedicated input surface combining media playback, slide presentation controls, an integrated touchpad, and optional hardware volume-button forwarding.
- **Unified Gamepad Profiles:** Seamless, live switching between **Native** (PC/Linux), **Android** (mobile games), and **Web** (browser gamepad tester) mappings without reconnecting or re-pairing.
- **6 New Switch Sound Profiles:** Expanded built-in mechanical switch acoustics to 12 total profiles, adding Turquoise Tealios, Gateron Black Inks, Cherry MX Blues, Cherry MX Blacks, SKCM Blue Alps, and NovelKeys Creams.
- **Custom Sound Pack Import:** Import and manage custom **Mechvibes ZIP audio sprite packs** directly from storage, with automatic audio decoding, duplicate detection, and deletion controls.
- **International Character Layouts:** Added support for AZERTY, QWERTZ, Dvorak, Colemak, and Russian (ЙЦУКЕН) typing layouts with on-screen `Shift + Space` quick-cycling.
- **Keyboard Customization Studio:** Design custom themes with a visual RGB/HSV color picker, case finishes (metallic/matte), plate accents, keycap groups, and individual key styling overrides.
- **Independent Geometries:** Physical layouts (60%, 65%, 75%) are now completely decoupled from visual themes.
- **Touchpad Side-Rail Modifiers:** Optional mechanical modifier key strip (Ctrl, Alt, Shift, Meta) on the left or right of the touchpad gesture surface.
- **Diagnostic Logging:** Opt-in Bluetooth lifecycle and HID throughput logging under Settings > Support for easier troubleshooting and bug reporting.

### Improved & Fixed
- **Reorganized Settings:** Streamlined hierarchy grouped into *Personalization*, *Controls & connection*, and *Support*, complete with customizable toolbar quick-cycles.
- **Reliable Tap-and-Drag:** Restored standard delayed-click tap-and-drag gesture for smooth, dependable window and file dragging across host platforms.
- **Robust Bluetooth Lifecycle:** Serialized connection coordinator, bounded registration timeouts, and proactive pairing recovery advice prevent stuck connection states.
- **Input Performance:** 125 Hz (8 ms) analog stick report sampling with optimized UI recomposition for low-latency input.
- **Adaptive Remote Layouts:** Multimedia controls dynamically adapt to phone orientation (landscape vs. upright/portrait) with intuitive rotation.

---

## [1.0.7] - 2026-06-21
- Build and configuration maintenance.

## [1.0.5] - 2026-06-20
- Gamepad mode enabled by default.
- Optimized dependencies and reduced application package size.

## [1.0.4] - 2026-06-20
- Added experimental Gamepad controller mode.

## [1.0.0] - 2026-06-05
- Initial public release of Bluke.
- Driverless Bluetooth HID keyboard and touchpad emulation.
- 6 mechanical switch sound profiles (Cherry MX Brown, Holy Panda, Alpaca, Kailh Box Navy, Buckling Spring, Topre).
- Keycap themes (Olivia, Dracula, Oblivion, Retro, Cafe, Mizu).
- Material You dynamic theming, OLED high-contrast dark theme, and system haptics.
