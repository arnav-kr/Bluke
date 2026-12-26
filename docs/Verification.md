# Verifying Bluke

Track release readiness, device runs and outstanding GitHub decisions in the [release tracker](Release.md).

Use JDK 17 and the checked-in Gradle wrapper. Install Android platform 37.1, platform tools and the build tools requested by Gradle. The compile SDK, target API 37 and minimum API 28 are independent settings. Check the SDK with `android sdk list` or `sdkmanager --list_installed`. Keep Android Studio and the terminal on the same JDK. Run these commands one at a time from the repository root. Concurrent Gradle invocations can replace each other’s class files and test reports.

```sh
node website/check.mjs
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew :app:verifyRoborazziDebug --tests '*VisualMatrixTest' --tests '*MediaPresentationScreenshotTest'
```

On Windows use `.\gradlew.bat`. Save the full test report under `app/build/reports/tests/testDebugUnitTest` before running a filtered test. For deliberate visual changes, run the same screenshot filters with `:app:recordRoborazziDebug`, inspect each changed image in `app/src/test/screenshots`, then verify again. A recording run alone cannot detect a regression.

## Coverage boundaries

- [Replay](Bluetooth-replay.md) uses virtual milliseconds. Four ordered callbacks over two addresses and four link states give 4,096 bursts before the first poll. Separate tests move callback and proxy times around deadlines. The manager tests hold reports to an epoch and check reconciliation at 499/500 and 1,999/2,000 ms. Android binder threads and the report executor still use actual scheduling.
- `SessionMatrixTest` crosses nine Bluetooth states with 13 lifecycle states, three observed and three requested host values, registration, pending operation, reconciliation and stall flags. It checks the input gate even for contradictory observations. The 16,848 cases cover that finite model. They cannot bound real-world histories.
- `RecoveryMatrixTest` checks 48,384 combinations across nine Bluetooth states, twelve lifecycle samples, six boolean flags and seven system choices. The modifier test checks 256 left/right modifier combinations in each of three modes with overlapping arrow keys. These counts cover the sampled inputs and release order only.
- In `VisualMatrixTest`, verify Live and Draft, unsupported characters, an interrupted send, a successful retry, the six navigation buttons, Ctrl latch states, the layout picker and Help recovery. The emulator settings journey changes both shortcut preferences and checks them after activity recreation.
- Visual profiles cover English portrait and landscape, narrow dark at 160% text, RTL direction, Simplified Chinese tablet and Traditional Chinese phone. Compare startup, permission, unsupported, offline, scanning, connected, stalled and recovery states. Separate images cover seven keyboard geometries, gamepad, media, touchpad and the phone keyboard. Test the dialog before saving, then check the actual key labels and echo on the narrow phone. The system keyboard itself is outside the app screenshot.
- `BlukeJourneyTest` runs on disposable emulators with permissions pre-granted. It covers onboarding through language settings, back navigation and recreation of 15 screens. Run the branch workflow for the emulator matrix. Do not use a generic connected-device Gradle task on a machine with a personal phone attached.

## Physical host checks before claiming compatibility

Use an empty note and synthetic text. Record Android build, host OS, keyboard layout, IME, input mode, elapsed times and the observed state. Use aliases in [replay scripts](Bluetooth-replay.md).

1. Connect A, hold Ctrl and drag, disconnect from the host and reconnect to B. Confirm no stuck keys, buttons or delayed clipboard input. Power off A during a send. If the proxy still reports connected and accepts reports, Bluke cannot observe the loss yet.
2. Toggle Caps, Num and Scroll Lock on the host and on a second physical keyboard. Check LED feedback where the host sends it. Switch hosts and confirm the old host cannot change indicators.
3. Move a physical mouse during a phone drag. Check release order, scroll, pointer acceleration and secondary click. The simulated pointer only checks relative HID deltas and button state.
4. Move the caret, select a word, replace text and paste from the host while the phone is composing. Try autocorrect, emoji, a long send and cancellation. Verify the focused app receives each committed character once. HID does not expose selection, clipboard or document content back to the phone.
5. Repeat on Windows, Linux, Android, ChromeOS, macOS, iOS and iPadOS. Check [Apple setup](USAGE.md#mac-iphone-and-ipad), sleep and wake, pairing after forgetting the device, accessibility focus, large text, dynamic colors, rotation and split screen. Record keyboard, pointer, media and gamepad results separately.

## Local verification on this branch

The local suite covers 394 JVM tests, including rendering tests, and a separate comparison against 202 reference images. Connected rows, switches, checkboxes and radio controls have separate palette comparisons in light, dark and full dark. The mouse tests verify press and release, switching layouts during a press, and swiping across the bottom of the clickpad. The modifier pages cover Spanish, Portuguese and English in light, dark and full dark. The color picker test checks that a second pointer cannot steal a drag and a gray selection preserves the hue. The shortcut editor tests cover key replacement, navigation remapping, long-press dragging across rows, key widths, inactive gaps, outside drops and cancellations, full-row swaps, duplicate protection, undo, 1,024 seeded layout round trips, and selected and locked keys at the edges in both themes. A 320 dp preview at 160% font size checks the last shortcut stays visible. A migration test covers the former six navigation slots, including six full custom rows. The default now has two rows of seven.

The Multimedia regression moves two contacts on both axes, rotates through four directions and returns to landscape. It checks coordinates at the gesture layer. Physical pointer acceleration and system gesture interception still require a host.

The Android controller test compares all 4,096 combinations of twelve buttons with all sixteen direction masks against the button positions used by the Android 16 emulator’s Generic.kl. This covers report encoding. It does not establish how a particular TV, browser or game interprets a composite Bluetooth device.

Phone previews use 393 × 852 dp and 412 × 915 dp. Expanded windows cover 673 × 841 dp and 1280 × 800 dp. Book and tabletop tests inject hinge bounds. The inset tests cover a tall docked keyboard, short landscape viewport, floating keyboard with zero bottom inset and hidden keyboard. The blank region below the controls represents the reserved inset.

For Android decoding tests, put one keyboard pack per ZIP under the emulator app’s `cache/pack-fixtures` folder. Run `BlukeJourneyTest#previewWithoutSelectingSound` with `-e checkPacks true`. The optional check expects complete V2 fixtures with `config.json` at the root, named `definitions` and one or two timing segments per key. It compares press and release counts, checks Android loaded every WAV and requests playback of a press and release where defined. Pass `-e measureSounds true` separately to time SoundPool dispatch on all built-in profiles. This measures submission time, not audible latency. Regenerate the bundled PCM clips with `python tools/keyboard-audio/prepare.py` and FFmpeg. Use a disposable installation with no packs already imported.

Pass `-e inspectSettings true -e palettes true` to the settings recreation journey for a palette gallery. The phone typing journey accepts `-e inspectIme true -e palettes true` with a visible software keyboard. Both use the original preferences again after capture.

The eleven Android journeys cover holding Ctrl+Windows, Backspace cancellation, releasing keys on disconnect and switching to Draft, theme switching, color editing, zooming to a selected key, navigation, recreation, keyboard preferences, shortcut remapping, settings search, in-place language changes, sound preview isolation and switching between Live and Draft during a simulated disconnect and retry. The search journey checks an empty result, Mechvibes, pointer speed, theme colors, OLED, Fidelity, Caps Lock and returning to the query before clearing it. On the disposable Android 16 emulator, pass `-e inspectIme true` to PhoneTypingJourneyTest with Gboard enabled to capture Live, Draft, return and offline screens using synthetic text. This is an optional local check. It does not verify dictation, physical folding hardware or a Bluetooth host.

For local UI review, run the settings recreation test with `-e inspectSettings true` on the disposable emulator. It captures 13 recreated screens plus phone keyboard settings and both editors to app-private files. With the same inspection flag, the theme journey captures all four modes, the Black dropdown and the return to Settings. For full dark, enable system night mode and add `-e fullDark true`. Check both system bar themes, long labels, touch targets, selected states and icon contrast. The Help tests check text against its surface, icon pairs, and the filled action against its surroundings. They do not cover every wallpaper palette.

Android lint reports one version notice for the Compose compiler plugin. Kotlin 2.2.10 stays aligned with the bundled Kotlin Gradle plugin.

Before the shortcut preference journey was added, both instrumentation tests passed on each of these disposable x86-64 emulators. The tests exercise navigation and recreation with Bluetooth permissions granted. They do not pair the emulator with an external host.

| System image | Onboarding and language navigation | Recreation of 14 screens |
| --- | --- | --- |
| Android 9, API 28 | Passed | Passed |
| Android 16, API 36 | Passed | Passed |
| Android 17, API 37 | Passed | Passed |
| Android 18 beta 2, build DP21.261204.009, preview 3802, 16 KB pages | Passed | Passed |

The preview reports API 37 and codename DEV. Record its preview number when comparing failures. The compact phone keyboard spacing was adjusted after the stable emulator runs and verified separately with the screenshot suite.

## Bluetooth host interoperability

Exercise `BluetoothManagerSessionTest` when changing the descriptor or [Android HID callbacks](https://developer.android.com/reference/android/bluetooth/BluetoothHidDevice.Callback). Check that GET_REPORT returns the keyboard state, button state without repeated movement, axes, media usage and LED bits. Verify boot mode disables gamepad and media reports, drops the wheel and preserves the keyboard and basic mouse. Check that reverting to report mode restores wheel support. A virtual cable unplug must stop input before the disconnect callback arrives.

These checks use an Android profile shadow. On each Apple host, record whether pairing completes, which protocol the host requests, whether the pointer works and whether sleep, wake and forgetting the device behave correctly. Do not infer successful pairing from a valid report exchange in the shadow.


The optional `KeyAudioSmokeTest` runs with `-e audition true`. It uses the current sound profile for three taps. A successful SoundPool dispatch cannot verify audible output or speaker latency. The other Android journeys run on a disposable emulator.
