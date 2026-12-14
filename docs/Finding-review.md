# Bluke reliability review

For the follow-up branch review and remaining limits see [Branch verification](Branch-verification.md). The original 40 findings below describe the earlier pass.

The [Bluke workspace](https://stitch.google.com/loop/arnav-kr/bluke/loops) reviewed main at 5e53952. These rows follow the findings in each loop in review order. The comparisons below apply to the local bluke-deterministic-replay branch. Stitch citations that mention simulations were treated as leads. Only the tests checked in here count as local replay evidence.

Run ./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug before each candidate. Record the commit, compare the ordered commands and outcomes in [replay](Bluetooth-replay.md), then inspect BluetoothManagerSessionTest for Android callbacks and InputAccessibilityTest for Compose semantics. CI saves debug reports on this branch after push and on PRs to main. A remote loop must identify the same revision before closing a finding. A local commit cannot trigger remote verification.

## Bluetooth session recovery

| # | Finding | Branch disposition and verification |
|---|---|---|
| 01 | Duplicate service proxy or two owners | Manager ignores redundant proxy delivery and guards descriptor work during recovery. Repeated restart test expects one registration. Check duplicate ServiceListener deliveries on firmware. |
| 02 | Failed unregister wedges retry | HidRegistrationAttempt rolls back a rejected teardown. Replay rejects cleanup then retries. Manager test requires a successful second restart. Lost callbacks after an accepted command still require Android evidence. |
| 03 | Late A callback after B or A reconnect | Coordinator checks proxy state. Manager checks active host and reconciles a contradictory disconnect again after 150 ms using the link identity. Replay covers stale events and the manager test checks host retention. Lag beyond that window remains possible. |
| 04 | Audio cleanup reaches a former host | Each sweep checks link identity, opt-in and current host again when the proxy arrives. Validate rapid A-B-A on devices with audio profiles enabled. |
| 05 | Bond loss and incoming connects stay pending | Clear pending work on bond loss and bound incoming connection waits. Test forgetting the device on either side and an incoming request with no final callback. |
| 06 | Recreation during registration | Configuration changes no longer count as leaving the application. Focus loss releases inputs. Rotation and process death must be tested separately on Android. |
| 07 | Competing sources of session truth | The manager gates input on pending operations and uses a link token separately from the input epoch. Partial. Service, lifecycle and operation states remain separate. Check each state against the actual host in reports #21, #33, #52, #55 and #57. |

## Stuck inputs

| # | Finding | Branch disposition and verification |
|---|---|---|
| 08 | Pointer backlog under slow Bluetooth | MouseReportBudget sheds same-mask motion after 16 pending reports and preserves button edges. A pressure test checks 1,000 excess samples. This trades movement fidelity for latency under overload. Measure host latency for #45. |
| 09 | Focus and mode changes leave keys held | Release on focus loss and mode exits. Keyboard pointer cancellation releases its tracked set. Exercise screen lock while holding Shift and a mouse button. |
| 10 | Switching hosts or disconnect drops releases | Queue neutral keyboard, mouse, gamepad and media reports before teardown. Wait at most 250 ms for the sender. Android shadow checks ordering. Abrupt radio loss cannot guarantee delivery. |
| 11 | Rejected releases | Retry neutral reports once while the session matches. Test rejects the first neutral keyboard report and counts two attempts. Partial releases while other keys remain held and repeated transport failure still need investigation. |
| 12 | Cancelled gamepad gestures | Restored cancellation handling and GamepadInputTest coverage. Interrupt a simultaneous stick, trigger and D-pad hold with navigation. |
| 13 | Lift and scroll incorrectly change buttons | A flushed remainder cannot start a drag. A scroll carries the active mask. Test slow drags, quick second taps and multi-pointer cancellation on a touch display. |
| 14 | IME work survives the session | Check an epoch per stroke, clear latches, limit the queue to 32,768 strokes and admit whole batches. Clipboard accepts up to 4,096 UTF-16 units. Delayed IME test covers same and different hosts. |

## Diagnostics and replay

| # | Finding | Branch disposition and verification |
|---|---|---|
| 15 | Wall-clock race tests | Virtual time drives production coordinators. Reject malformed, incomplete and incorrectly cancelled scenarios. Repeat each fixture three times and compare complete traces. Android shadow integration still uses real executor scheduling. |
| 16 | Payloads in logs | Removed raw outbound report bytes and masked Bluetooth addresses in developer logging. Inspect exported logs for names and other identifiers before sharing. |
| 17 | Missing timing and bounded storage | Serialized diagnostic writes, bounded log growth and added queue age. Partial. No automatic conversion from production logs to a lossless trace. |
| 18 | Brief connection treated as timeout | Track last connected revision through a rapid disconnect. A 4 ms fixture expects LINK_DROPPED and one connect command. |
| 19 | Reports lack stage context | Issue template requests reproduction context. Keep raw clipboard content and addresses out of issues. Follow the replay guide for ambiguous evidence. |

## Compatibility

| # | Finding | Branch disposition and verification |
|---|---|---|
| 20 | Linux native and browser mappings | Open. Compare raw HID, Linux input events and browser mappings on one paired host before changing public report geometry. A descriptor change can invalidate existing pairings. |
| 21 | Overstated platform support | Website and usage copy distinguish host requirements from tested behavior. No new compatibility claim based on synthetic output. |
| 22 | Non-US punctuation | Partial. German caret and grave include a terminating space with a regression test. Hungarian, Italian and French variants need OS-specific vectors before enabling speculative mappings. |
| 23 | Touchpad keypad uses number row | Keypad digits, operators, Enter and Num Lock use their own usages. Percent and equals use the host layout. Compose test checks down/up for four keys. Check Num Lock and decimal separator on AZERTY. |
| 24 | Old descriptor warning cleared accidentally | Explicit confirmation replaces generic acknowledgement. Not now keeps the old revision pending. The host cache cannot be read through HID. |
| 25 | Emulators classify composite device as keyboard | Feature request. A separate gamepad-only descriptor would require a pairing and rollback design. No change to the shared descriptor. |
| 26 | Shift and Unicode shortcuts | PhoneKeyboardBridge tests cover modifier handling. Code-point deletion delegates local composition to Android. HID cannot inspect host text or selection. |

## Accessibility and interaction

| # | Finding | Branch disposition and verification |
|---|---|---|
| 27 | Pointer-only controls | Added keyboard click semantics, keypad buttons and D-pad custom actions. Partial. Analog controls and complex multi-key gestures still need assistive-technology testing. |
| 28 | RTL physical controls | Keep physical input geometry left-to-right. Test keypad actions under RTL. Check actual coordinates, focus traversal and surrounding translated chrome on device. |
| 29 | Conflicting status and launch affordance | Header prioritizes blocked states and disables Scan when permissions are missing. Compose and policy tests cover blocked and stale states. |
| 30 | English text used as state | Status labels use resource IDs, device rows use addresses, and stall detection and error toasts use lifecycle state. Partial. Several manager explanations remain English. |
| 31 | No accessibility assertions | Added narrow-screen Robolectric Compose coverage for permissions and large-font RTL keypad actions. This cannot certify TalkBack usability. |
| 32 | Contrast | Updated dark button colors, D-pad arrows and numpad legends. KeyCap chooses readable ink when contrast is low. Test preserves compliant colors. Check custom translucent surfaces visually. |
| 33 | Orientation and toolbar constraints | Partial. Home follows system orientation. Immersive controls support reverse landscape and skip the lock in multi-window. Toolbar controls have 48 dp height and scroll horizontally. Test split-screen, foldable and small landscape targets before changing orientation policy. |
| 34 | Onboarding | Scrolling and permission handling updated. Test deny, retry, optional notification refusal and return from Settings on multiple API levels. |

## Settings and persistence

| # | Finding | Branch disposition and verification |
|---|---|---|
| 35 | Staging packs, replacements and invalid slices | Ignore hidden staging and backup folders, replace pack directories and reject invalid sample ranges. Test unfinished imports and existing archive cases. Check interruption during replacement. |
| 36 | Corrupt layout preferences | DataStore corruption handler restores defaults. A corrupt layout may be lost. Verify restart with a damaged preferences file in an isolated install. |
| 37 | Malformed theme hides neighbors | Parse entries independently and preserve current choices during migration. Regression inserts a malformed neighbor and resolves the saved theme. Whole-file corruption is a separate recovery case. |
| 38 | Wrong sound at cold start | Initialize using saved selection before preparing samples. Compare actual first key and subsequent playback after process restart. |
| 39 | Empty cycle and language migration | Repair obsolete-only legacy cycles before persistence and preserve locale selection. Regression reads the stored cycle back. |
| 40 | Storage work on UI thread | Initial theme and pack listings run on IO. Reuse loaded lists and do import and deletion refreshes on IO. Partial. Theme save, selection resolution and other synchronous paths still warrant StrictMode testing. |

## Release gate

Keep this branch separate until all blocking cases have host evidence. Capture app revision, Android build, host OS, pairing age, layout, profile and the first observable mismatch. Test at least one clean and one upgraded pairing, two hosts, radio power loss, a rejected release, focus loss, mixed pointer input, keyboard composition and TalkBack navigation. Never infer host receipt from sendReport returning true.
