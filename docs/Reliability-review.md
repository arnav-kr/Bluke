# Bluke reliability and keyboard review

Baseline [5e53952](https://github.com/arnav-kr/Bluke/tree/5e53952). The review used the 57 issue and PR records, 68 discussion comments and merge metadata available in the snapshot. Issue numbers below refer to [Bluke](https://github.com/arnav-kr/Bluke/issues). A closed report is historical evidence, not proof of a fix. No private device logs or physical host measurements were used.

## What the replay established

In the original coordinator, select A at 0 ms, observe CONNECTING at 1, select B at 2, then deliver an old DISCONNECTED callback for A at 10. At 52 ms the coordinator sent connect(B) while the proxy still showed A CONNECTING. The first [fixture](../app/src/test/resources/bluetooth.replay) keeps the proxy busy until 75 ms. With the change the first eligible poll is 102 ms. A success callback alone also cannot establish a connection. This is a simulated race, not a diagnosis of #52, #55 or #57.

The coordinator, Android manager and rendered state are separate layers. LatestRequestProcessor cancels a coroutine, not a Bluetooth command. HidRegistrationAttempt identifies a registration, not every link within it. A delayed callback for the same address may therefore survive both checks. Keep separate evidence for what was requested, what Android reports and what the host actually receives.

## Initial audit at 5e53952

The table records the original risks. See the [40 finding verification record](Finding-review.md) for the branch changes and remaining checks.

| Priority | Evidence and interaction | Disposition or next verification |
|---|---|---|
| High | HidConnectionCoordinator.awaitEvent accepted contradictory callbacks. | Fixed and replayed. If an OEM never updates the proxy, Bluke now times out instead of claiming success. |
| High | PhoneKeyboardView paced individual strokes at 4 ms. BluetoothKeyboardManager assigned a session only on submission, so queued text could follow a new connection. | Clipboard and IME batches now carry the originating epoch. Manager test covers release, same-address reconnect and another host. Validate with a long synthetic paste and switch at every modifier boundary. |
| High | BluetoothKeyboardManager.disconnectAudioProfiles (#7) scheduled three delayed sweeps and two async proxy callbacks per sweep. | Added a per-link token and preference checks before requests and inside callbacks. Real OEM behavior, including reflection failure, still needs verification. |
| High | submitReport interpolated outgoing HID bytes into Logcat and optional saved diagnostics. | Removed raw outgoing bytes. Device names and addresses can still occur in other logs. Redact those before sharing. DeveloperLogManager launches independent file writes and clearing jobs. Test a clear during heavy logging and serialize writes before treating this as an ordered trace. |
| High | PhoneKeyboardView.sendClipboard reads and translates a full clip on the UI thread into an unlimited channel. KeystrokeEcho.pasted shows up to 48 characters. Skipped characters appear verbatim. | Limit work in flight, preview counts with contents hidden, and explicitly confirm multiline or lossy sends. Test large clips, slow content providers, Stop, screen lock and rejected reports. |
| High | BluetoothKeyboardManager.onConnectionStateChanged clears the active host by address. A late same-address disconnect could clear a newer connection. Ignoring every disconnect while the proxy says connected could instead leave a phantom connection. | Unresolved. Test both event orders with a bounded reconciliation window at the manager layer. Suspend input while uncertain. Do not infer an OEM cause from #21, #33, #52, #55, #57. |
| Medium | HidInputView previously treated code points as UTF-16 units during local composition. | Delegated local code-point deletion to Android. Empty-editor host deletion remains approximate because HID cannot inspect the host selection or graphemes. |
| Medium | PhoneKeyboardBridge records an echo before the queue drains. Offline input and rejected reports can look successful. PhoneKeyboardView shows an English-only skipped-character message and counts UTF-16 units for clipboard progress. | Separate local preview, queued and submitted counts. Localize the notice and keep content out of it. Avoid claiming delivery. |
| Medium | MainActivity.onStop and PhoneKeyboardView disposal both release inputs. A callback already inside sendReport cannot be withdrawn. | Test back, rotation, switching modes and background during key-down. Verify final neutral reports on a host and no latched modifiers crossing a newly selected host. |
| Medium | TouchpadView and GamepadView use gesture handlers. Pointer support alone does not demonstrate TalkBack operability. | Check focus order, actions and pressed state with TalkBack, Switch Access, RTL and large fonts. Include cancel and multi-pointer sequences (#18, #25, #27, #43, #45). |

## Release decisions from the PR history

- Merged #13 introduced the phone keyboard. #10 explicitly wanted prediction, translation and clipboard features. Closed unmerged #47 explored physical keyboards. Keep physical down/up forwarding distinct from the IME bridge, which synthesizes taps. Cover #14, #17, #49 and #54 in key-bar customization tests.
- #34 and #26 are historical refactoring and build context. Run the existing Gradle suite including replay on every change. Keep #59 isolated until merged. Its keypad, tile and Nintendo changes need separate tests for AZERTY (#40), cold launch (#44) and physical vs displayed mapping (#38). Check #16, #41, #42 and #46 against independent report vectors, especially axis limits and diagonals.
- Merged #53 fixed media icon direction. Check both icon and action in landscape and portrait. #56 and #58 established Chinese localization and native locale handling. Exercise recreation mid-input. Closed #50 is design context, not shipped theme behavior.
- Open #6 concerns Wi-Fi transport. It cannot resolve Bluetooth timing on its own. Closed #1 concerns assets and adds no evidence about connection behavior.

## Phone keyboard proposal

Keep **Live keys** as the existing default. Add **Write then send** beside it. Show the host name, connection status and host layout above the input. Keep the selection local to each host. On an unknown host ask once for the keyboard layout with a small test string. The phone language and the host keyboard layout are independent.

1. In Live keys, keep the raw editor, shortcuts, arrows and Escape. Show composing text separately. Send only committed input once. Clearly distinguish a latched modifier from a held one. Provide a single Clear modifiers action.
2. In Write then send, use a standard Android text editor. Let the IME own suggestions, dictation, cursor movement and corrections. No Bluetooth output during editing. Do not persist drafts implicitly. Make Send explicit. Enter edits the draft. Offer Send with Enter separately because a newline can submit a form or execute a command.
3. Freeze the destination and layout on Send. Preflight unsupported characters and line breaks. Offer Edit or explicit partial send. Show the host and remaining count with Stop always reachable. If interrupted, discard queued input, release held keys and never retry text automatically. Acknowledge that some characters may already have arrived.
4. Keep clipboard access user initiated. Default to hidden previews and a count. Exclude drafts and input payloads from logs, saved instance state and analytics. Explain that the phone keyboard and host can still see what the user types.
5. Test Gboard, Samsung Keyboard and a CJK IME with composition replacement, autocorrect, emoji, RTL, voice input, hardware keys, paste, back and rotation. Confirm no duplicate suffix after an IME rewrite. Test a host switch during a paste with disposable text. TalkBack should announce the destination and state changes without reading each secret or every progress tick.

[Appground](https://play.google.com/store/apps/details?id=io.appground.blek) advertises voice and clipboard transfer. [VibeKey](https://play.google.com/store/apps/details?id=com.astragrit.vibekey) emphasizes voice typing over Bluetooth. [Unified Remote](https://www.unifiedremote.com/remotes/send-text) offers a dedicated Send Text remote. [Remote Mouse](https://www.remotemouse.net/faq) documents application-specific keyboard compatibility. These are public feature comparisons, not hands-on performance tests. A companion-based remote can provide capabilities that a standard HID keyboard cannot assume.

Use Android's [InputConnection contract](https://developer.android.com/reference/android/view/inputmethod/InputConnection) for editor behavior and [Compose semantics](https://developer.android.com/develop/ui/compose/accessibility/semantics) for accessible roles, actions and state. Measure duplicate submissions, blocked recovery paths and wrong-host strokes separately. Keep simulated pass rates separate from device compatibility.
