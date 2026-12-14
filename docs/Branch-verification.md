# Branch review after 4b5b81c

The six [Stitch loops](https://stitch.google.com/loop/arnav-kr/bluke/loops) were pointed at bluke-deterministic-replay with a requirement to check the SHA before reviewing. The 34 entries below group the resulting reports by failure mode. The follow-up patch requires independent verification. The original [40-item review](Finding-review.md) provides the earlier baseline.

## Bluetooth session (4)

1. Duplicate profile delivery. Keep the first binding and close a distinct duplicate. Test delivery before registration. Concurrent manager instances still require a lifecycle test.
2. Host takeover. Guard superseded requests and simultaneous hosts. Recheck a contradictory disconnect at 150, 500, 1000 and 2000 ms. Android may remain stale longer.
3. Missing unregister callback. Retire the uncertain attempt and proxy before a retry. The manager shadow can now omit this callback.
4. State ownership. Gate input and launch on readiness, pending operations and reconciliation. Service and UI still project separate states. Repeat issues #21, #33, #52, #55 and #57 on affected devices before claiming resolution.

## Input (6)

1. Mouse bursts. Combine compatible pending deltas under pressure. Preserve button transitions and never mutate a dispatched report. Saturated motion can still be lost. Measure actual cursor distance on a slow host.
2. Rejected partial keyboard and absolute gamepad reports. Retry once within the same session. Never replay relative motion.
3. Gamepad transitions. Clear held state on console, mode, editor, lifecycle and host changes.
4. Touchpad. Cancel delayed actions on disposal, release buttons and allow a button-strip hold plus a second moving finger. Check both lift orders and system gesture cancellation on hardware.
5. Close. Flush neutral keyboard, mouse, gamepad and media reports in order before unregistering. Delivery after transport loss is inherently uncertain.
6. IME. Flush composition before toolbar actions. Discard it on stop and reject callbacks from retired editors. Verify Gboard and other keyboards with autocorrect enabled.

## Diagnostics (6)

1. Run [replay](Bluetooth-replay.md) plus BluetoothManagerSessionTest. Coordinator time is virtual. Android executor tests still use real scheduling.
2. Host aliases replace addresses. Avoid names, raw axis and LED values in diagnostic events.
3. Phantom connection after a delayed disconnect shares the session fix above.
4. Elapsed times, request IDs, epochs, bounded logs and the existing share action aid correlation. Review exports before sharing.
5. A rapid callback drop during proxy lag now waits for reconciliation. Test both recovery and confirmed drop. Purely unobserved transitions cannot be reconstructed.
6. The issue template requests build, ordered evidence and redaction. Historical reports without traces remain unverified.

## Compatibility (6)

1. Resolve printable Shift through the selected layout once. Retest modifiers and Unicode on a host.
2. Linux controller mappings vary by driver. Try the alternative mapping described in USAGE and verify axes and buttons. Native and Web profiles retain their existing wire format.
3. Website and usage guidance distinguish targets from confirmed combinations. Hardware matrix cells remain unverified.
4. Hungarian, Italian and French punctuation and dead keys need OS-specific verification. Match the selected host layout and check skipped characters.
5. The reminder explicitly covers every device. Confirmation is still user-reported and global. Android cannot inspect a remote HID cache.
6. Some emulators ignore composite HID. A gamepad-only descriptor remains a separate feature requiring re-pair and compatibility testing.

## Accessibility (7)

1. Additional semantic actions for touch controls. Check continuous movements with Switch Access.
2. Recovery actions reflect Bluetooth and permission state.
3. Compose tests cover a subset of recovery, input semantics and large text. Full TalkBack traversal remains manual.
4. Adjusted dark colors and indicators. Check custom themes independently.
5. Scrollable controls reduce clipping. Check small displays, split screen and rotation.
6. Device rows use typed state instead of English text. Some dynamic manager messages still need translation.
7. Onboarding progress and timing have explicit semantics.

## Settings (5)

1. Recover interrupted replacement backups, validate the destination before discarding its backup and persist selection with the cycle. Bound decoder time and generated audio. Skip unusable slices. Interrupted staging folders remain hidden and may require cleanup.
2. Guard invalid layout values, finish pending writes on exit and surface I/O failure. A process kill before persistent storage completes can still lose edits.
3. Retain legacy locale during asynchronous migration, update radio state and recover stale layout cycles.
4. Serialize theme writes, sync temporary data and rename within the directory. Refuse destructive replacement on unreadable JSON.
5. Move profile switching, theme edits and repository refresh work off the UI thread. Measure cold start and remaining sound loading paths with StrictMode.

## Lint

The initial 141 findings included resource reachability, plural forms, typography, redundant icons, KTX usage and build versions. Keep upgrade advisories visible. Review dependency updates and the Android target change separately with behavior and compatibility tests.
