# Bluke customization lab

## Try it

- Start a drag on the thin line at the left of a touchpad. The thumb grows while you drag. Move off the line to keep your finger clear of the edge. Lift and start again to scroll farther. The speed setting and direction follow the existing two-finger gesture. A drag that starts on the pad stays a cursor drag when it crosses the line.
- On a phone, hold the touchpad icon on the full keyboard and move with another finger. Release to return. Tap once to keep the pad open for one-handed use, then tap again or use Back. Switching releases held keys. Large screens keep the two panes.
- In Controller → Button mapping, choose a source, select the outputs that should press together and save. For example, keep A selected and add LB. Holding the physical LB control independently keeps LB down when A lifts. Reset restores the selected source on Save. The two controller skins share bindings. D-pad compatibility, system buttons and analog movement remain separate.
- In Keyboard layouts, enable ISO for compatible ANSI boards. This prototype shortens left Shift, adds usage 0x64 and moves the key beside Enter to usage 0x32. Enter spans two rows with a rectangular hit box. The host input language still determines what text appears.

## Decisions to test before release

The [iPhone spacebar gesture](https://support.apple.com/en-euro/guide/iphone/iph3c50f96e/ios) is familiar, but Bluke also needs Space repeats, Shift+Space and games. A dedicated target keeps those inputs available. Compare time to point, click and resume typing with the existing mode switch. Include a one-handed user, a screen reader user, edge navigation, left and right handed grips, and interrupted holds. Check missed cursor starts near the line and accidental Back gestures before choosing a default width. The line is a relative wheel, so it cannot show the remote document position.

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
