# Bluke 1.2.0 · acceptance run

Record phone model, Android and app versions, receiver OS, time and result. Use disposable text and a blank editor. Do not put private typing, names, addresses or unredacted logs in bug reports. Mark each row pass, fail or untested. A missing device is untested.

## First pass on Lab · about 20 minutes

Leave Experimental controls off for steps 1–6. Use the paired PC first. Avoid resetting Bluetooth or forgetting the phone until you have recorded any failure.

| Step | What to do | Pass condition |
| --- | --- | --- |
| 1 · Reconnect, 3 min | Connect the saved PC. Type abc. Close controls, reopen, wait 60 seconds, then type x. Disconnect from the PC and reconnect. Cancel one connection attempt. | No missing first key, queued burst, false Connected status or connect after Cancel. No repair prompt merely because the PC was paired. |
| 2 · Keyboard, 4 min | Try both landscape edges, a held letter and Ctrl+Shift+Right. Toggle modifiers and repeat. Open the temporary pad and return. In Phone keyboard use live typing, a correction, dictation and a draft. Cancel a long paste. | No extra keys, stuck modifiers, shifted pointer, repeated draft or resumed paste. Voice depends on the installed keyboard. |
| 3 · Touchpad, 3 min | Move in small circles, double-tap drag, scroll on the edge, pinch and click with Ctrl held. Repeat with number pad visible and test 7, + and Enter in a calculator with Num Lock on. | Pointer stays smooth, drag releases and a swipe sends no digit. Pinch uses stepped Ctrl+wheel. Record direct pad and relay separately. |
| 4 · Media and audio, 4 min | Play local media on the receiver. Rotate portrait and both landscape directions. Test previous, next, volume, slides, side-key routing and vibration. On the phone try typing and a sound preview in normal, vibrate and silent with media volume audible. Toggle mute. Restore prior settings. | Correct direction, no repeated skips. Muted keys remain quiet. With sound enabled, confirm which speaker plays. Test a built-in and an imported pack. |
| 5 · Gamepad, 3 min | Use the receiver’s controller tester. Sweep both sticks, release, check the four directions and diagonals, every face button, L3/R3 and both triggers. Switch Native, Android and Web with the matching receiver or app. | Center returns to neutral. No mirrored axes, mismatched labels or missing releases. Record mode and host for any mismatch. |
| 6 · USB passthrough, 3 min | Tap Passthrough on Home with experiments off. Attach a USB keyboard, mouse or controller. Check each input, verify the destination, press Start and forward a harmless key or movement. Rotate, take a screenshot, unplug during a drag, stop and reopen the dashboard. | No accidental forwarding, stuck buttons, capture after Stop or loss of saved layouts. A second connection must not send input to the old receiver. |

## Before wider distribution

- **Play upgrade** · On a spare phone with the Play 1.1.0 build, save a theme, layout, sound pack and pairing. Update through an authorized internal Play track without clearing data. Check the notes appear once, previous choices and files remain, experiments stay off and the saved PC receives input. Also test a clean install with permissions denied then granted. Lab installs separately.
- **Hardware partners** · Assign a second Android vendor, a phone without HID support, Apple receivers including Mac identification and iPad/iPhone, Android TV, Linux/Steam Deck and ChromeOS. Test pairing, wake, reconnect and keyboard, mouse, controller and media separately. Match French AZERTY on both ends and check keypad usages. Confirm TV manual selection and Xiaomi reconnect. Never infer device support from a pairing alone.
- **Accessibility and size** · Pair with a first-time user. Test TalkBack and switch navigation, reduced motion, large text, a narrow screen and a tablet or folding device through resize and rotation. Check light, dark and black. Ask someone fluent to review translated store copy.
- **Optional wireless relay** · Enable Experimental controls. Test Bluetooth input accessory switching and the stop path separately. Turn experiments off, then reopen Home and confirm USB passthrough remains available without a wireless prompt.
- **Performance** · Follow [the performance gate](Release.md) for repeated matched traces and the hour-long soak. A smooth short test alone cannot clear it. For handoff, establish real Classic delivery first, connect the accessory, verify forwarded movement, then disconnect it and retest the original controls without changing the receiver.
- **Stop conditions** · Pause on data loss, accidental input, stuck keys, repeated disconnects, persistent pointer stalls, crashes or a permission dead end. Reproduce, attach redacted evidence, fix and repeat the affected check.

## Play reviewer instructions

No account or companion software is needed. Use an Android phone with Bluetooth HID Device support and a second device accepting Bluetooth keyboards. Enable Bluetooth. Allow nearby devices, or location for discovery on Android 11 and earlier. Open Bluetooth pairing on the receiver, scan from Bluke, select the receiver and approve matching system prompts. For an existing bond use Connect. Open a blank editor on the receiver, launch Keyboard in Bluke and type test. Switch to Touchpad, move the pointer and close controls. For standard passthrough, attach a USB keyboard, mouse or controller, tap Passthrough on Home, verify its input and the receiving device, then start forwarding. Only wireless relay and custom controller layouts need Experimental controls. Stop before entering private text.

## Release owner

Check package and upload certificate, unused code 11 across tracks, store listing preview, privacy and Data safety answers, connected-device foreground service declaration, app access, content rating and pre-launch results. Verify the GitHub and F-Droid distribution identities independently. Start with internal testing after approval. Move to closed testing and a staged rollout only with recorded evidence. Check crash and ANR reports, support messages and connection regressions at each stage. Halt a bad rollout and ship a higher-code correction. Do not assume users can downgrade without losing data.
