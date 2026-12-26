# Bluke customization lab

## Try it

In 1.2.0, standard passthrough is on Home. Only wireless relay and custom controller layouts need **Settings → Experimental controls**.

Build with `./gradlew :app:assembleDebug -PblukeLab=true` to install Bluke Lab alongside Bluke. The two apps have separate preferences and permissions. Disconnect one before trying the other.

- Choose Off, Vertical, Horizontal or Both under Touchpad → Edge scrolling. Vertical is the default. Choose Left or Right for vertical scrolling and Top or Bottom for horizontal scrolling. Choose Fade, Dots or Arrows for both indicators. Start a drag on the short indicator. It widens while you drag. Move off the line to keep your finger clear of the edge. Lift and start again to scroll farther. The speed setting and direction follow the existing two-finger gesture. A drag that starts on the pad stays a cursor drag when it crosses the line.
- On a phone, hold the touchpad icon on the full keyboard and move with another finger. Release to return. Tap once to keep the pad open for one-handed use, then tap again or use Back. Switching releases held keys.
- On a tablet, use the touchpad below the keys. The areas beside it are palm rests. Tap the sliders beside the pad to adjust it or tap **Touchpad** in the toolbar to hide it. The Classic 75 layout adds Fn, right Alt and right Ctrl on large screens.
- In tabletop mode the lower display holds both the keys and the touchpad. The upper display carries the toolbar, destination and playback controls. In book mode the keys split around the hinge when both sides have enough room. Either half of the spacebar sends Space.
- In **Controller → Layout**, choose Xbox Series, PlayStation 5 or Nintendo Switch Pro. The badge shows the lower face button. You can also change the layout from the gamepad toolbar. The layout controls button labels and positions. Host compatibility is a separate setting.
- In Controller → Button mapping, choose a source, select the outputs that should press together and save. For example, keep A selected and add LB. Holding the physical LB control independently keeps LB down when A lifts. Reset restores the selected source on Save. All layouts share logical button mappings. The bottom button is A on Xbox, Cross on PlayStation and B on Nintendo. An A mapping follows A when switching from Xbox to Nintendo, even though the button moves. D-pad compatibility, system buttons and analog movement remain separate.
- In Keyboard layouts, enable ISO for compatible ANSI boards. This prototype shortens left Shift, adds usage 0x64 and moves the key beside Enter to usage 0x32. The L-shaped Enter spans two rows. The key tucked under its top arm has its own hit area. The host input language still determines what text appears.

## Experimental controller layouts

In **Settings → Controller**, choose a starting layout and tap **New layout**. Give it a unique name. You can save up to eight custom layouts. Each starts from the chosen controller’s button labels on a 12 × 6 grid. Existing edits to the built-in presets stay separate.

- Drag a group or a button, or select it and tap a dot. Dots mark valid top-left positions. An invalid drop keeps the last position. Resize changes between two sizes when space permits.
- Rotate the face group in quarter turns or split it into individual buttons. Individual buttons can rotate their legends. Stick and D-pad directions always stay aligned with the screen.
- Remove a control to put it in **Add controls**. Choose it there and tap a dot to place it again. A stick includes its click, so remove the stick first if you want a standalone L3 or R3 instead.
- **Save** activates the layout and adds it to toolbar cycling. Back discards unsaved edits. To edit or delete a saved layout, select it under **Layout** and use **Edit Layout**. Removing the active custom layout restores its base preset.
- Positions never change the Bluetooth descriptor. Shared button mappings, including simultaneous outputs, still apply. The editor sends no live input. Receiver support for guide and share buttons varies.

## Input passthrough

Tap **Passthrough** or swipe its handle to the right. **Connect** opens the main device page. When available, **Switch** lets you choose a different destination. Connecting to a new host returns you to the dashboard. Back cancels the picker. Forwarding only starts when you tap **Start**.

Keep Bluke in front while forwarding. Android routes physical controls to the focused window. Bluke dims the screen after 25 seconds and stops drawing the animated dashboard. If Android restricts background use, open app info and check **Battery**. Allowing background use can help keep the Bluetooth link alive but does not enable input capture in other apps.

Opening the dashboard doesn’t start forwarding. A keyboard, mouse and one controller can work at the same time. Multiple keyboards and mice share the destination’s keyboard and pointer. A keyboard and its matching media controls share one switch when Bluke can identify the pair. Two separate controllers still require a choice.

**Check inputs** works before you connect a destination. Move the mouse, press a letter, turn a media dial or use a controller. Bluke shows the most recent input type and accessory name. No characters are displayed or saved. This check updates the capabilities detected for that connection. Tap Done and review the selected devices before you start forwarding.

If a mouse does not move the remote pointer, first check whether moving it registers here. Then look for Pointer captured during forwarding. The check confirms local input only. If the mouse disconnects when Bluke starts, try Wireless relay.

### Wireless relay (experimental)

See [connection behavior and verification](Unified-Bluetooth.md) for the BLE test results and remaining hardware checks.

1. Enable **Settings → Experimental controls**. On Home, open the three-dot menu, choose **Connect another way** and confirm. This ends the Classic session. Bluke remembers which connection type you chose.
2. For on-screen controls, no accessory is required. For passthrough, connect your keyboard, mouse or controller to the phone.
3. Leave Home open. A saved standard connection can use Bluetooth Classic even when the phone name is identical. Wait for the receiver to reconnect over Bluetooth Low Energy (BLE). For first-time setup on Windows, use **Add device → Bluetooth** and look for the advertised phone. If the phone is already saved, clicking its entry may only attempt the standard connection.
4. If Bluke says a device found Bluke, wait for the receiver to enable input. If progress stops, try **Try again**. Restarting Bluetooth on the receiver can also trigger a fresh connection, but will disconnect its other accessories. Avoid removing a working pairing as a first step.
5. Verify the destination. Use the usual controls on Home. For physical accessories, open **Passthrough**, tap **Check inputs** and use each selected device before starting.
6. Keep Bluke in the foreground. Stop forwarding before changing accessories. Returning Home keeps the connection. Choose **Home → ⋮ → Connect another way** only when you want to change the Bluetooth connection type.

Changing the input source keeps the same BLE report map and releases held inputs. A receiver can enable only some inputs. A subscription indicates the receiver requested reports. Verify the result in the receiving app.

The phone must support connectable BLE advertising. Pairing, concurrent Bluetooth roles and report support vary by device. Motion and vibration are unavailable over this experimental path. Background input capture is unavailable.

Changing an accessory or controller mode does not normally require pairing the receiver again. **Check inputs** verifies the phone sees each accessory. The receiver also needs to subscribe to the corresponding keyboard, mouse or controller reports. If an input is unavailable, try each type separately. If a required input drops out, check the selection before starting again.

[Returning to standard mode](USAGE.md#cant-reconnect-after-wireless-relay) can require reconnecting from the receiver’s saved Bluetooth devices. Try that before removing a pairing.

### Standard mode

Connect the destination in Bluke. Switch to a different paired destination before starting if needed. Attach a USB receiver or cable, select your accessories, then tap **Check inputs**. Move each mouse, press a key on each keyboard and use the selected controller. Once each has a checkmark, tap **Done**, then **Start**. The check is local and stores device roles, not what you typed. The animated path shows recent input at the phone. It cannot confirm receipt by the destination. Stop before changing devices. A brief overlay releases held inputs. Bluke can resume within three seconds if the session and devices are unchanged and the activity stayed visible. Press any held keys again.

Tap the tune icon beside an enabled accessory to change its options. A single setting opens in place. Devices with more options have their own page. Turning off or unplugging that accessory resets its options. Other devices keep their settings until you leave passthrough.

The screen dims after 25 seconds. Tap to wake it. Back, loss of focus, unplugging a selected source or changing Bluetooth sessions stops forwarding and releases held controls. New devices cannot join an active session.

Android [disables the Bluetooth HID host service](https://developer.android.com/reference/android/bluetooth/BluetoothHidDevice) while an app is registered with the classic Bluetooth HID Device API. Wireless relay skips this registration. Bluke will accept external input that Android still delivers, including a Bluetooth accessory if available. USB is the most reliable choice. The phone must support USB host mode. Some receivers appear as multiple devices.

### What passes through

- Mouse movement uses Android relative events when available. If the dashboard shows screen coordinates, movement can stop at display edges. Re-enter passthrough to retry pointer capture. The default multiplier is 1×. Changing it scales movement in Bluke and never writes DPI to the mouse. Both scroll axes and five buttons are supported.
- Keyboard reports carry six simultaneous ordinary keys plus modifiers. Media keys can also be forwarded. Android may intercept system shortcuts. A hardware macro works when the accessory emits a supported sequence of input events. Vendor configuration and macros stored in desktop software stay on that device.
- Choose one controller. Passthrough starts in Native. Choose Android or Web for that destination if needed. This leaves the on-screen Gamepad setting alone. Stick input has no added dead zone. Digital L2/R2 events travel independently of trigger pressure. By default, LT and RT also send button presses above 50% pressure. Turn this option off if a game counts both signals. Analog triggers use HID Brake and Accelerator with 256 levels each. Adding accessories, changing controller modes and normal app updates do not require new pairing. Standard and wireless connections may need separate pairing. Only forget and pair again if reconnecting fails and the receiver still uses an older report layout.
- On Android 12 or newer, motion and vibration options appear only when the selected controller exposes the relevant hardware. Both start off. They require software that understands the Bluke reports. A game expecting Xbox or PlayStation protocols cannot use these automatically.

### Check controller input on a computer

Open [Controller check](../tools/controller-check.html) locally in desktop Chrome or Edge. Start passthrough in Bluke, then select the paired Bluke device in the page. For pressure, squeeze each trigger slowly. For vibration or gyro, enable those options in Bluke before starting. The browser needs permission for the relevant HID collections. Some operating systems hide these collections or split them across entries. Disconnect in the page after testing.

### Lab receiver reports

The Bluetooth HID report ID is separate from each payload. The desktop HID API may prefix it to the buffer.

| ID | Direction | Payload |
| --- | --- | --- |
| 2 | To host | Button mask in bits 0–4, relative X/Y, wheel and pan |
| 3 | To host | Existing 14 bytes followed by left and right trigger pressure, unsigned 0–255 |
| 5 | To controller | Three bytes for weak amplitude, strong amplitude and duration in 10 ms units. Each pulse is capped at one second. Zero duration cancels. A single motor uses the larger amplitude. |
| 6 | To host | Controller gyro X/Y/Z in radians per second, three little-endian 32-bit floats |

The receiver must account for Android input processing and Bluetooth latency. Check diagonal movement, rapid button chords and unplugging while held on real hardware.

### How pairing checks work

Bluke saves the report definitions advertised when it observes both a new pairing and a standard connection. The comparison uses actual Bluetooth report bytes per receiver and input type. Dismissing a tip does not mark the receiver as updated. A saved system pairing, an older app-wide preference or a successful reconnect alone cannot prove the receiver refreshed its controls.

Wireless relay tracks its report map separately after the first bonded subscription. A missing subscription can indicate limited support or a cached report map. Check individual inputs before removing the pairing. Neither transport lets the phone inspect the receiver’s cached definitions.

## Typing layouts

Choose typing layouts in Keyboard settings. Shift + Space sends the shortcut to the destination by default. For local switching, select two layouts in turn and choose the local action under Shift + Space. Only the two most recently selected layouts alternate. A brief label confirms the result.

Set the computer to the same input source as the full keyboard. The app language changes menu text independently. Portuguese uses the Portugal layout. Hindi uses [Devanagari InScript](https://kbdlayout.info/KBDINDEV/shiftstates). Japanese covers shared JIS positions for Romaji input. Conversion runs on the computer and dedicated JIS conversion keys are absent. Phone Keyboard text conversion uses its own supported host list.

## Decisions to test before release

The [iPhone spacebar gesture](https://support.apple.com/en-euro/guide/iphone/iph3c50f96e/ios) is familiar, but Bluke also needs Space repeats, Shift+Space and games. A dedicated target keeps those inputs available. Compare time to point, click and resume typing with the existing mode switch. Include a one-handed user, a screen reader user, edge navigation, left and right handed grips, and interrupted holds. Check missed cursor starts near the line and accidental Back gestures before choosing a default width. The line is a relative wheel, so it cannot show the remote document position.

## How customization should grow

Keep each mode usable with its default controls. Put common choices in that mode’s settings and open a full editor for placement or multi-step changes. The toolbar should offer quick access to the same saved choices. Use previews from the same catalog in both places. Leave speed values as text and show a diagram only when it distinguishes options.

| User goal | Owns the setting | What stays unchanged |
| --- | --- | --- |
| Move a stick or change a key width | Layout | Output assignments and host compatibility |
| Change colors or labels | Appearance | Hit areas and output assignments |
| Send several buttons together | Button mapping | Other inputs holding the same buttons |
| Change how a tap or hold works | Interaction behavior | Layout and appearance |
| Correct host interpretation | Device compatibility | Personal layout and shortcuts |

Before adding profiles, give each control and action a stable ID independent of display order, language and artwork. Keep the current shared mappings as the default. A future per-layout override should inherit by default, show its scope in the editor and have a **Use shared mapping** action. Keep existing saved IDs readable and test upgrades, missing layouts and rollback. Never change the active host report format merely because someone changes the artwork.

For each editor, verify that previewing sends no input, Cancel preserves the last saved profile, and switching layouts or disconnecting during a hold leaves no stale output. Provide a tap alternative to dragging. Test remapped buttons by logical ID, including layouts where the same action moves to a different physical position.

## Proposed shared editor

Use one versioned profile per mode. Keep a library of named actions shared between profiles. Start from a working preset, tap a slot to replace its action and offer drag, resize, remove, undo and reset. Keep a list alternative for keyboard and screen reader access. Stage edits in a copy, preview locally with output disabled, and commit atomically. Retain the previous valid profile for recovery.

| Layer | Stored data | Example |
| --- | --- | --- |
| Geometry | Stable slot IDs, bounds, optional second rectangle | ISO Enter, split gap, right stick |
| Binding | Slot ID and typed output | HID usage, mouse wheel, consumer control, gamepad chord |
| Legend | Host language, shift layer and label override | German Z with the corresponding physical usage |
| Appearance | Theme, group and per-slot override | Recolor Enter without changing its binding |
| Interaction | Hold, repeat or bounded sequence | Press two buttons together, then release |

The lab maps simultaneous gamepad outputs. A timed macro needs a separate scheduler. Validate a finite list of press, release and delay steps before playback. Limit duration and events, reject unmatched releases and unbalanced holds, and prevent nesting. Run on the session clock. Track owners per output, including physical fingers, and transmit the union. Cancel on host or profile change, input epoch change, loss of focus or Stop. Discard old callbacks. Test each interruption between every adjacent pair of steps with a virtual clock and assert the final report is neutral unless another owner remains.

For a [Keyboard Layout Editor](https://github.com/ijprest/kle-serial) import, parse exported JSON into an unbound preview. Preserve key dimensions, offsets and secondary rectangles. Flag rotated clusters and unsupported geometry before applying. Never infer an executable action from a printed legend. Ask for a base layout, match by position, then highlight unresolved keys. Keep colors optional and import them as a separate theme. Validate duplicate slots, overlaps, out-of-bounds keys and unsupported usages. Test round trips with ANSI, ISO, split rows, stepped Enter and a repeated Shift label.

Start the shared editor with button grids. Keep continuous surfaces such as sticks and touchpads as protected regions. For multimedia, offer consumer actions and wheel controls. For touchpads, offer edge actions and configurable mouse buttons. Test the same profile after rotation, resizing, process recreation and switching between phone and tablet.
