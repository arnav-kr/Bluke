# Bluke User Guide & Troubleshooting

Use your Android phone as a Bluetooth keyboard, touchpad, gamepad or media remote. The receiving device needs Bluetooth input support.

### No sound when typing?

1. Open **Settings → Keyboard → Key sound packs**. Turn on **Key sounds** and tap a preview. Previews work even with typing sounds off.
2. Adjust **media volume** on this page. From 1.2.0, key sounds use media volume even in silent or vibrate mode. To type quietly, turn key sounds off. Older builds may follow the ringer.
3. If sound comes from the wrong speaker, check Android’s media output. **Keep audio on this phone** attempts to prevent the receiving device taking over audio. It cannot unmute the phone.
4. If only an imported pack is quiet, try a built-in pack. Some packs have no release sample or omit individual keys.

### Release notes

After an update, scroll through the highlights and tap **Got it**. Open **Settings → About → Changelogs** to see them again, including earlier release highlights. No internet connection is needed.

### Optional controls in 1.2.0

Open **Passthrough** on Home to forward a USB keyboard, mouse or controller. Enable **Settings → Experimental controls** only to try wireless relay or custom controller layouts. Confirm the destination, check inputs, then start forwarding. Stop before entering sensitive information. If the pointer stutters, compare it with forwarding stopped and try a wired accessory. Turning off experiments hides custom layouts without deleting them and ends an active alternate connection.

---

## 1. Connect your first device

Turn on Bluetooth on both devices. Open Bluke and allow access to nearby devices. You do not need to install anything on the device you want to control.

**Already paired?** Tap **Connect** next to the device in Bluke. Wait for **Connected** before typing.

### Find the other device from Bluke

1. Open Bluetooth settings on the other device and keep that screen open.
2. Tap **Scan** in Bluke. Find the device name and tap **Pair**.
3. Check that both screens show the same code before accepting. Cancel if the codes differ or you do not recognize the device.
4. If the device appears under **Paired devices**, tap **Connect**.

### Find your phone from the other device

1. On Bluke’s home screen, open the Bluetooth card’s three-dot menu, choose **Make phone visible** and allow Android’s temporary visibility request.
2. On the other device, choose **Add device** or **Pair new device**. Look for the phone name shown in Bluke while the timer runs.
3. Check the code on both screens and confirm. If needed, tap **Connect** in Bluke.

If the list looks empty, tap **Show hidden** when available. Device names and categories can be misleading. You can try pairing a hidden device, but some accessories cannot accept keyboard input.

---

## 2. Core Interface: The Unified App Bar

Every control surface in Bluke shares a consistent, unified top toolbar built around two simple actions:

* **Tap to Cycle:** Tapping any toolbar button quickly cycles through your active favorites (such as typing layouts, color themes, switch sound profiles, gamepad modes, or pointer speeds).
* **Hold to Configure:** Long-pressing any toolbar button opens its full settings screen, allowing you to choose from the complete library or customize which options appear in your quick-cycle loop.

Tap **Connect** on the keyboard, gamepad, touchpad or multimedia toolbar to return to the device list. If you have a saved device, the reconnect button retries it directly.

---

## 3. Input Modes & Controls

### Mechanical Keyboard
An authentic mechanical typing surface featuring tactile haptics, realistic acoustics, and customizable layouts.

- **Typing Layouts:** Choose between **QWERTY**, **AZERTY**, **QWERTZ**, **Dvorak**, **Colemak**, and **Russian (ЙЦУКЕН)**.
- **On-Screen Shortcut:** Hold on-screen **Shift** and tap **Space** to switch typing layouts on the fly without leaving the keyboard.
  > [!TIP]
  > Keyboards send physical key positions rather than typed letters. To type in Russian (ЙЦУКЕН) or French (AZERTY), make sure your computer is also set to that language. See [Troubleshooting: Host Keyboard Languages](#russian-or-accented-characters-do-not-type-correctly).
- **Physical Layouts (Geometries):** Choose your preferred keyboard form factor: **Classic 75%**, **Compact 75%**, **Inline 75%**, **Standard 65%**, **Balanced 65%**, **Extended 65%**, or **HHKB 60%**.
- **In-Place Fn Shortcuts:** Holding the **Fn** key transforms F1–F12 keys into media and presentation controls right on the keycaps.
- **Switch Acoustics:** Turn typing sounds on/off or cycle between 12 mechanical switch profiles directly from the toolbar.

---

### Toolbar choices

Open **Settings → Keyboard → Toolbar choices** to choose between **Tap to cycle** and **Open a menu**. In a menu, tap an option to select it and close the menu. The color strips preview keyboard themes, and the touchpad diagrams show the mouse button layout.

For quick pointer access while typing, enable **Touchpad key beside Space** in Keyboard settings. Tap the key to open the touchpad. The keyboard returns after six seconds of inactivity.

### Touchpad

The number pad sends physical keypad digits, arithmetic operators, decimal and Enter. If digits move the cursor, turn on Num Lock on the receiving device. Its regional settings determine the decimal separator. For **%** and **=**, match **Settings → Keyboard → Phone Keyboard → Host keyboard layout** to the receiver, including French AZERTY.

Bluke sends relative Bluetooth mouse movement. Pinching sends Ctrl + mouse wheel. Apps that support this shortcut zoom in steps. The app on your computer decides how large each step is. Windows sees a mouse, so Windows Precision Touchpad gestures, settings and host-driven haptics are unavailable.

- **Tap-and-Drag:** Position your cursor over an item, **tap once, immediately touch down again nearby (within 180 ms), and move without lifting**. Lift your finger to drop.
  - *Tip:* Touching the screen with a 3rd finger immediately cancels an active drag.
- **Multi-Touch Gestures:**
  - Two-finger drag: scroll vertically or horizontally.
  - Two-finger tap: right-click.
  - Three- or four-finger taps send a middle-click. Swiping with three or four fingers does not switch apps or desktops.
- **Mouse buttons** — Choose Clickpad for the entire surface, or show two or three buttons. Hold a button and move a second finger on the pad to drag.
- **Touchpad shortcuts:** Tap the side keys button in the toolbar to show or hide shortcuts. The touchpad in the keyboard views shares these shortcuts. Use its settings button to show or hide them. Hold the side keys button on the main touchpad to edit them, or open **Settings → Touchpad → Touchpad shortcuts**. Tap a slot to choose a key, drag to move it, or drop it outside the pad to remove it. Tap **Save** when finished.
- **Modifier keys:** In **Settings → Touchpad**, choose **Hold**, **Auto-hold for one action**, or **Tap to turn on or off**. With auto-hold, you can tap Ctrl, move the pointer and click. Moving the pointer alone keeps Ctrl ready.
- **Edge scrolling:** In **Settings → Touchpad**, select a direction and try the enabled edges in the preview. The preview stays local. Adjust the side, indicator style and length for your grip.
- **Pointer & Scroll Speeds:** Adjust pointer and scrolling sensitivity from fine control (0.25x, 0.5x) to high speed (1.5x, 2.0x) from the toolbar.

---

### Gamepad Controller
A dual-stick controller with D-pad, face buttons (A/B/X/Y), shoulder bumpers, triggers, and Start/Select buttons.

Bluke includes **three controller profiles** that switch instantly without disconnecting:

| Profile | Best For | What it Does |
| :--- | :--- | :--- |
| **Native** | PC games | Generic HID. Verify mappings in your game before play |
| **Android** | Android games & Android TV | Try this mapping if the right stick or face buttons are swapped |
| **Web** | Browser games & online testers | Sends D-pad directions as buttons. Browser mappings vary |

> [!TIP]
> **Down behaves like L3, Y is missing, or the triggers are swapped**
>
> On Android or Android TV, choose **Android** under **Settings → Controller → Controller compatibility**. Web mode uses button positions for directions that Android may treat as stick clicks. Try the same buttons in the game again. LT and RT are digital buttons, so games requiring analog triggers may ignore them.
>
> Tap the stick for a click. Tap **L3** or **R3** beside a stick to hold it down, then tap again to release. The layout editor moves and resizes controls. It does not reassign their output.

> [!TIP]
> **Linux and emulators**
> Test both sticks, all four D-pad directions and each face button in the target game before playing. Try Android mode if the axes or buttons are mixed up. Some emulators ignore composite devices that also expose a keyboard and mouse. Bluke currently has no gamepad-only profile.

> **Playing PC Games on Steam?**
> Windows may expose Bluke as a generic controller. If a game expects an Xbox controller, try **Steam Input** and verify the mapping in that game. See [Troubleshooting: PC Games & Steam](#pc-games-ignore-the-controller).

---

### Multimedia Remote
A dedicated remote for couch media browsing and presentations.

- **Presentation Controls:** Start a slideshow (F5), navigate slides (Next/Previous), or exit (Escape), with an integrated mini-touchpad for pointing.
- **Media Controls:** Play/Pause, Next/Previous track, and Volume Up/Down/Mute.
- **Adaptive Layout:** Automatically rearranges buttons for easy one-handed thumb use whether holding your phone upright (portrait) or sideways (landscape).
- **Button feedback:** Use the vibration icon in Multimedia to turn feedback on or off independently of the touchpad. Android’s touch feedback setting also applies.
- **Phone volume buttons** — Choose **Settings → Behavior → Control volume with side keys**. Keep them on the phone, use them only in Multimedia, or control the connected device in all input modes. Outside an active connection they control the phone.
- **Rotation** — Tap Rotate to turn the remote a quarter turn and keep that orientation. Tap Auto or hold Rotate to follow the phone again. Multimedia starts at 1× pointer speed and remembers its own speed.

---

### Keyboard shortcuts

**Settings > Language** changes the app interface. Choose English, Russian, Spanish, Portuguese, Simplified Chinese, Traditional Chinese or the system language. Choose the layout used by the receiving device separately under **Keyboard > Phone Keyboard > Host keyboard layout**.

In **Settings > Keyboard > Modifier keys**, choose to hold Ctrl, Alt, Shift and Windows, tap once for the next key, or tap to turn them on and off. For example, with one-shot enabled, tap Ctrl, Windows, then Left. The modifiers release when the last regular key comes up.

**Shift + Space** cycles Bluke’s typing layout by default. Tap a layout in the popup to choose it directly. If your computer uses that shortcut to change languages, choose **Send to the connected device** in Keyboard settings. Adding Ctrl or Alt also passes the shortcut through.

### Keyboard and touchpad on larger screens

On tablets the keyboard and touchpad share a screen. Use the Touchpad button on the keyboard toolbar to hide or restore the pad. Tap the sliders at the top right of the pad to change pointer speed, scrolling, mouse buttons and vibration. The same menu is available in Phone Keyboard when the pad is visible. You can also open **Settings → Touchpad**. These controls share the standalone touchpad preferences.

When Android reports a separating fold, Bluke puts the keyboard and pad on opposite sides. A vertical fold places them side by side. A horizontal fold puts the keyboard above the pad. If the device does not report a fold, the layout uses the available window size.

### Connection help

Open **Help & Guide** to check permissions, Bluetooth, the input service and the device link. Pick the other device’s system for pairing instructions. Use **Still not working** to see the next step. The checks update as the connection changes.

### Phone Keyboard

Available from **1.2.0** under **Settings → Keyboard → Phone Keyboard**. The 1.1.0 release does not have this page.

Open the phone icon and choose how to type.

- **Live** sends keys straight to the connected device. Use it for shortcuts, terminal commands and editing at the remote cursor. Tap the center to bring the keyboard back. Raw input can limit predictions and voice typing.
- **Draft** lets you edit on the phone first. Use your keyboard’s microphone or suggestions if available. Choose the destination field on the other device before tapping **Send**. Each line break sends Enter, which can submit a form or run a command. Bluke adds no final Enter.
- If the layout cannot type a character, the draft stays on the phone. Shorten long drafts to fit the 4,096 UTF-16 unit and 32,768 key-event limits. After an interruption, check the other screen and remove any text already typed before resending. Bluke cannot read the remote cursor or confirm what the receiving app accepted.
- Drafts stay in memory while the home screen is alive. Closing the activity can lose an unsent draft. Your keyboard may use online services for dictation or predictions.

- **Touchpad** uses the space above the shortcuts. Tap the trackpad icon in Live to move the pointer, click or scroll. On a short landscape screen, enabling it hides the software keyboard to make room. Tap **Show keyboard** to bring it back. Draft never moves the pointer.
- **Extra keys** are customizable. Tap the gear in Phone Keyboard and choose **Extra keys**. The default has two rows of seven. Tap any key, including an arrow, then pick a replacement or search by name. The swap icon marks keys already in the row. Picking one exchanges their positions. Hold and drag a key to reorder it or swap it with a key in another row. Drag outside the preview and release to remove a key. Drag back inside to cancel removal. Tap a dotted slot to fill it. In **Edit rows**, set **Slots per row** for the whole layout (up to ten). The last column can be removed when it is empty in every row. Tap a key and adjust **Key width** to use an adjacent empty slot. Shrinking it restores that slot. Empty slots stay blank while typing. **New row** uses the same slot count once you pick its first key. You can have up to eight rows. Undo reverses your last edit before you save. Rows share a fixed grid. On narrow screens, they scroll sideways together.
- **Hold a key** in Live until it lights up. The computer controls key repeat. To hold Ctrl+Windows, tap Ctrl and hold the Windows logo, then lift to release both keys. A short tap on the logo after Ctrl sends a quick chord. A symbol that requires several keystrokes is typed once. Clipboard remains a tap action.
- **Modifiers** include Ctrl, Alt, Shift and Super. Tap once for the next key only, twice to lock (solid fill with a dot), and a third time to release. Tap the window icon to send Windows by itself. To hold Windows for a shortcut, add **Super for shortcuts**. On a Mac, Super sends Command.
- **Live preview** briefly shows recent keystrokes. It does not read back the remote screen.
- **Clipboard:** The Copy and Paste keys in the lower row use shortcuts on the other device. The clipboard button in the toolbar types out your phone's clipboard on the computer, as does your keyboard app's own paste and the optional *Clipboard* extra key. It is typed rather than pasted, so it works in any field and follows the host keyboard layout; Windows line breaks become a single Enter. A long clip shows how much is left, with *Stop* to drop the rest; leaving the app stops it too.
- **Sound & vibration:** Toggle both from the toolbar. Sound is off by default because your keyboard app usually clicks already.
- **Settings:** Under **Settings > Keyboard > Phone Keyboard**, set the **host keyboard layout** (the layout the *computer* is set to), an optional **Unicode entry fallback** for characters that layout cannot type, and the **extra keys** rows.

---

## 4. Settings & Customization

Hover over toolbar buttons for a label. On touchscreens, hold a single-action icon for a hint. Holding a mode, layout, theme or sound selector opens its settings.

Use **Search settings** to find a control by name. Try **Caps Lock**, **pointer speed**, **Mechvibes**, **hex** or a palette name such as **Fidelity**. Open a result, then go back to return to the same search. Clear the query to browse all available results.

### Personalization
* **Keyboard Theme Studio:**
  * Use the layout menu to preview another keyboard. Tap the magnifier to enlarge the keys, drag to pan and tap a key to edit it. The preview keeps your active layout unchanged.
  * Choose from built-in theme presets: *Olivia, Dracula, Model M, Mizu, Oblivion, Cafe, Laser, HHKB, 9009, 8008*.
  * Select a key in the preview, then zoom in to center it. Tap a color to pick a shade or enter a hex value. **Done** applies the color to the preview. Use the reset arrow beside a color to undo that change. **Save** keeps the theme.
  * Customize case color, matte or metallic finish, plate accents, keycap groups, and individual keys.
* **Key Sound Packs & Mechvibes Import:**
  * Imported sound packs can be renamed from their overflow menu. Renaming keeps the original files and toolbar selection. The preview uses press and release samples when available.
  * Tap Play to hear a sample through media audio. Tap the sound name to select it. The checkbox controls whether it appears in the toolbar cycle.
  * Choose from 12 built-in switch sounds: *Cherry MX Brown, Holy Panda, Alpaca, Turquoise Tealios, Gateron Black Ink, Cherry MX Black, Cherry MX Blue, Kailh Box Navy, Buckling Spring, SKCM Blue Alps, Topre 45g, NovelKeys Cream*.
  * **Import Mechvibes Packs:** Choose a Mechvibes keyboard ZIP. Bluke supports legacy numbered keys and V2 named keys, with one recording or separate files. Mouse-only packs are unsupported. Use one pack per ZIP, up to 16 MiB per file and 64 MiB unpacked.
  * Delete imported packs anytime (built-in switch sounds are permanently available).
* **Look & Feel:** Content is the default palette. Tap Palette style to choose a different one. With dynamic colors on, styles use the system accent. Turn dynamic colors off to pick your own color. Theme mode offers Auto (follows Android), Light, Dark and Black (pure black background).

### Controls & Connection
* **Quick-Cycle Choices:** Pick which layouts, themes, sounds, and controller modes appear when tapping toolbar buttons.
* **Behavior:** Turn on phone volume button forwarding, or enable the experimental *Keep audio on this phone* setting.
* **Controller Settings:** Set your default gamepad mode.

### Support & Developer Options
* Access in-app help, view open-source licenses, and test input response.
* **Developer Mode:** Tapping the Bluke logo 5 times in *Settings > About* reveals developer tools and connection logs (`BlukeHID` and `BlukeLifecycle`).

---

## 5. Troubleshooting & FAQ

### Connection & Pairing

#### The devices are paired but controls do not work

Pairing lets the devices remember each other. A separate connection carries your input. Wake the other device, select **Connect** in Bluke and wait for **Connected**. If another Bluetooth remote app is running on your phone, close it and retry. Use **Help** to check which step failed.

#### Controls behave differently after an update

Check the controller mode and keyboard layout first. If Bluke tells you the Bluetooth profile has changed, the other device may remember an older layout. Forget the pairing on both devices and pair again. You can keep your Bluke settings.

#### Pairing keeps failing

Check that you selected the right device and that the codes match. If only one device remembers the pairing, forget that entry and pair again. If Bluke cannot start its controls, follow the connection checks in Help before deleting any pairing.

### Already paired for calls or another app?

Try the saved device first. Keep Bluke open, wake the receiver and connect. Test a letter in a blank note and move the pointer. A saved phone connection alone does not show which controls the receiver accepts.

- If everything works, keep the pairing. Switching keyboard colors, shortcuts or controller mappings does not require pairing again.
- If no input works, check that the receiver supports Bluetooth keyboards. Retry with Bluetooth on and the receiving device awake. Restart Bluetooth if needed. This disconnects other accessories.
- If only one control fails, check its mode, layout and support in the receiving app. A TV might accept navigation keys and ignore a gamepad.
- If Bluke’s controls changed and reconnecting fails, forget the phone and receiver on both sides and pair again with Bluke open. You may need to reconnect calling or companion features. A new pairing cannot add input support to an incompatible receiver.

### Can’t reconnect after Wireless relay?

If you just want the on-screen controls, stop forwarding and return to Home. This keeps the Bluetooth LE connection.

To switch back to Classic, stop forwarding and choose **Connect another way** in the Home menu. On the receiving device, try the saved phone entry in Bluetooth settings. Then try Connect in Bluke. If that fails, restart Bluetooth on each device and retry. This temporarily disconnects other accessories.

If only one side remembers the pairing, or reconnecting still fails, remove just the phone and receiver from each other’s saved devices. Pair again in the mode you want to use. Leave your keyboard, mouse and controller paired with the phone.

If some controls work, check the selected inputs and controller compatibility mode first. [Wireless relay](Customization.md#wireless-relay-experimental) uses a different Bluetooth connection from standard mode. A receiver can support only some of the inputs.

#### Linux pairing prompt does not appear on the computer

Choose **Make phone visible** from the Bluetooth card’s three-dot menu in Bluke. If a scan finds nothing, the option appears directly. In your computer’s Bluetooth settings, add the phone by name. Confirm matching codes and tap **Connect** in Bluke if necessary.

#### Bluke connects to the wrong computer automatically
* **Cause:** A previously paired host may reconnect while another host is nearby. Check the connected device name before typing.
* **Fix:** Turn off Bluetooth on nearby computers you aren't using, or turn off *Reconnect on Launch* in Bluke's connection settings.

---

### Gaming & Controllers

#### PC games ignore the controller
* **Cause:** Bluke is recognized by Windows as a standard generic controller. Many modern PC games only accept Xbox controllers.
* **Fix:**
  1. Open **Steam > Settings > Controller**.
  2. Turn on **Enable Steam Input for Generic Controllers**.
  3. Steam will automatically translate Bluke's controls so any game works. For non-Steam games, add the game to your Steam library (*Games > Add a Non-Steam Game*) or use a tool like `x360ce`.

#### Browser games or web testers ignore the D-pad
* **Cause:** Many web browsers ignore directional pads configured as hat switches.
* **Fix:** Switch Bluke's controller profile to **Web** mode, which sends D-pad directions as standard buttons.

#### Android games do not recognize the right analog stick
* **Cause:** Android expects a different stick layout than Windows or Linux.
* **Fix:** Switch Bluke's controller profile to **Android** mode.

---

### Keyboard & Typing

#### Russian or accented characters do not type correctly
* **Cause:** Keyboards send physical key positions rather than typed letters. Your computer turns those keypresses into characters using whatever keyboard language is currently active on the computer.
* **Fix:** When switching to the Russian layout in Bluke, switch your computer's input language to Russian as well.

#### Phone Keyboard types the wrong symbols (for example `y` and `z` swapped)
* **Cause:** Phone Keyboard has to know which layout the computer is using to pick the right keys for each character.
* **Fix:** Set **Settings > Keyboard > Phone Keyboard > Host keyboard layout** to the layout the computer is set to. Layouts marked *untested* have not been checked against real hardware yet, so please report any wrong characters.

---

### Touchpad & Gestures

#### Tap-and-drag drops items or does not engage
* **Cause:** Tap-and-drag requires two quick taps: **tap once, immediately land a second finger nearby (within 180 ms), and drag without lifting**. It is not a single long-press.
* **Fix:** Practice the two-touch motion. Make sure a second or third finger is not resting on the screen, as extra touch points cancel the drag.

---

### Background Sessions & Audio

#### Bluke disconnects when the phone screen turns off or locks
* **Cause:** Bluke runs in the background to keep the connection alive, but aggressive phone battery savers can kill background Bluetooth processes.
* **Fix:** Go to your phone's **Settings > Apps > Bluke > Battery** and select **Unrestricted**.

#### Computer plays its audio through the phone
* **Cause:** Some computers mistake the phone for a Bluetooth speaker when connecting.
* **Fix:** Turn on *Keep audio on this phone* in Bluke's settings, or select your computer's built-in speakers in your computer's sound settings.

---

### Device Compatibility

#### "Unsupported Device" error
* **Cause:** Bluke requires Android 9 or higher and phone firmware that supports Bluetooth HID Device mode. Some budget phones or modified manufacturer ROMs disable this feature.
* **Fix:** Tap **Retry** once. If it continues to fail, your phone's software does not support this feature.

#### Mac, iPhone and iPad

Apple host support is experimental.

If an iPhone or iPad pairs but typing fails, turn off wireless relay, then enable **Settings → Behavior → Apple compatibility**. This changes the keyboard profile for all receivers and removes gamepad support. Follow the pairing refresh instructions once for the changed profile. Automatic relay switching stays off while this option is enabled. Test typing in Notes before trying pointer input.

- **Mac** — If [Keyboard Setup Assistant](https://support.apple.com/guide/mac-help/specify-a-keyboard-type-mchlp2886/mac) appears, open the full keyboard in Bluke. On Compact 75%, press the key immediately beside the Shift key indicated on the Mac. On a US ANSI layout that is Z beside left Shift or / beside right Shift. ISO adds a key between left Shift and the Z position. Follow the key position even if the label differs. Select the matching physical type if asked. Bluke cannot read the setup prompt or automatically select the Mac’s input source.
- **iPad** — Match the [hardware keyboard layout](https://support.apple.com/guide/ipad/ipad191d26a9/ipados) and test the pointer separately.
- **iPhone** — For a pointer, turn on [AssistiveTouch](https://support.apple.com/guide/iphone/use-assistivetouch-iph96b21954/ios) under Accessibility → Touch.
- **Apple compatibility** — Try this under Behavior if standard typing fails. It changes the standard Bluetooth profile for all receivers to keyboard, three-button mouse with vertical wheel, and media keys. It omits the controller. The touchpad sends mouse events, so native trackpad gestures are not advertised. Wireless relay has its own report map.

Pair Bluke from [Bluetooth settings on Mac](https://support.apple.com/en-euro/guide/mac-help/blth1004/27/mac/27) or [the Bluetooth device list on iPhone or iPad](https://support.apple.com/en-ph/111804), then try a short line in a blank note. Bluke uses Android’s Bluetooth HID Device profile. It handles host requests for keyboard, pointer, gamepad and media reports, lock indicators and protocol changes. A host that selects boot protocol gets keyboard and basic mouse input only. If you remove the pairing on the host, pair again before reconnecting. Match the host keyboard layout before sending symbols. Pairing, gamepad mappings, media keys and reconnect behavior still need verification on physical Apple devices.

In Bluke, open **Settings → Keyboard → Phone Keyboard → Extra keys**, tap a key or dotted slot, search for **Cmd**, pick a shortcut and tap **Save**. Use Cmd+A to select all, Cmd+C to copy and Cmd+V to paste the other device’s clipboard. **Phone clipboard** types the text copied on your phone into the focused app. Check the destination before using it. The other device owns the caret and selection. Moving the caret during a send redirects subsequent characters.

On iPhone, turn on [AssistiveTouch](https://support.apple.com/guide/iphone/use-assistivetouch-iph96b21954/ios) in Settings → Accessibility → Touch for pointer input. See Apple’s [iPad shortcuts](https://support.apple.com/en-euro/102393) and [Mac shortcuts](https://support.apple.com/en-la/102650). Shortcut handling varies by app. Leave the Unicode fallback off on iOS and iPadOS. The macOS hex fallback requires the Unicode Hex Input source on the Mac.

---

## 6. Capturing Diagnostics for Bug Reports

Use synthetic input while recording. Remove names, addresses and report data before sharing.

If you experience connection drops, unresponsive buttons, or incorrect joystick axes, capturing an in-app diagnostic log helps diagnose the problem quickly.

### In-App Log Collection (No PC Required)

1. **Enable Developer Mode:** Go to **Settings > About** and tap the Bluke logo 5 times.
2. **Open the Log Viewer:** Go to **Developer Options > Developer Logs** and tap **Clear** to remove old entries.
3. **Reproduce the Issue:**
   - **For Controller / Joystick Axis Issues:** Connect to your host and move the analog sticks in each direction (up, down, left, right), holding each direction for ~2 seconds so samples are recorded.
   - **For Connection Drops:** Attempt to connect, lock/unlock the phone, or tap Disconnect and reconnect to capture the failure sequence.
4. **Export the Log:** Return to **Developer Logs** and tap **Export** (or copy the text).

> [!WARNING]
> **Privacy Notice:** Bluetooth diagnostic logs include your device's Bluetooth MAC address, and active keystrokes record raw keycodes. Avoid typing passwords while logs are recording, and review the exported text before sharing publicly.

### Advanced PC Capture (ADB)
If you have your phone connected to a computer with USB Debugging enabled, you can stream both input and Bluetooth lifecycle logs live from terminal:
```bash
adb logcat -s BlukeHID BlukeLifecycle
```
