# Reproduce a Bluetooth failure without a watch or PC

Run from the checkout with the Android SDK installed. No emulator, Bluetooth adapter or paired host is needed.

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "*BluetoothReplayTest"
```

On Linux or macOS use `./gradlew`. The regular debug unit test task includes these checks. Open `app/build/reports/tests/testDebugUnitTest/index.html` for a failed script and its time-stamped command trace.

Add a case to [bluetooth.replay](../app/src/test/resources/bluetooth.replay) separated by a line containing `---`. Use synthetic host aliases and relative milliseconds. Never paste a raw device log into this file. Translate observations manually. Keep unknown proxy readings absent and run both plausible orderings when evidence is incomplete.

```text
0 both A CONNECTED
1 select B
10 callback A DISCONNECTED
60 expect disconnect:A
70 proxy A DISCONNECTED
105 expect disconnect:A connect:B
120 both B CONNECTED
160 result CONNECTED
```

Each row advances the virtual clock, applies the row and drains work due now. At an exact timer deadline the first row runs before the timer. Insert a tick at that timestamp to run the timer first. Each scenario starts clean. Expectations compare the entire command history. Always include a final assertion after the last relevant deadline.

| Row after timestamp | Meaning |
|---|---|
| proxy A STATE / callback A STATE / both A STATE | Update the facade, deliver a callback, or do both. States are CONNECTING, CONNECTED, DISCONNECTING, DISCONNECTED. |
| select A / auto A / fresh A | Replace the outstanding request with a manual, automatic or fresh connection. |
| teardown / cancel | Disconnect all through the coordinator or cancel the caller without undoing physical effects. |
| start A / registered true / registered false | Run registration then connection, or publish registration state. |
| reject connect:A / allow connect:A | Change command acceptance. Also supports disconnect:A, register:HID and unregister:HID. |
| tick / expect / result pending | Drain scheduled work, assert zero commands, or assert no recorded completion. Use result cancelled after explicit cancellation. A pending request cannot end a script. |
| result CONNECTED / expect connect:A | Check a result name or an ordered list of commands separated by spaces. |

The test uses production connection and registration coordinators. Timeouts are compressed to 200 ms for connect and 100 ms for disconnect and registration. The polling interval remains 50 ms. Retry delay starts at 20 ms with zero registration jitter. Commands never change the fake link automatically. The fake unregister clears registration immediately on acceptance. The runner supplies cancellation and registration-to-connect sequencing. It does not execute the entire Android service.

The 17 saved traces each run three times in separate scopes and must produce identical timestamped histories. The generated matrix covers 8 proxy times × 8 callback times × 2 duplication choices plus 5 stale disconnect times × 3 old-link states. Another 64 seeded bursts vary duplicate count and timing. A failure prints its seed and script. A proxy transition that begins and ends between polls without any callback is unobservable. It does not exhaust all Android schedules. For a new report, remove unrelated rows until the smallest failing trace remains, retain it as a regression and check the same path with a real host. An accepted HID report does not prove that the host interpreted it correctly.
