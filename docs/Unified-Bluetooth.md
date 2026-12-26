# Unified Bluetooth in Lab

Classic is the default. For Bluetooth LE, choose **Home → ⋮ → Connect another way** and confirm. Bluke remembers this choice. Keep Bluke open and wait for the receiver to enable input. Use the usual control buttons on Home, or choose **Passthrough** to forward external accessories. Stop forwarding before leaving Passthrough.

Returning Home keeps the same Bluetooth LE server and report map. Choosing **Home → ⋮ → Connect another way** ends that session. An app update or process restart also ends the live session. A receiver may have a working pairing for only one transport.

On Classic, Cancel stops the current outgoing request. On Android 17 and later, Bluke can also cancel pairing it initiated. For earlier releases or pairing initiated elsewhere, use the system prompt. Cancelling does not forget a saved device.

## Automatic reconnection

With automatic reconnection enabled, the last successful input route is the starting point. Bluke can prefer a previously used LE connection when it detects an external input accessory. Android may report a USB device the same way, so an attached accessory also prevents automatic switching to Classic. Explicit choices take precedence during setup.

- For a saved LE receiver, ask Android to restore the link after advertising starts. If no input setup has begun after six seconds, try a direct connection once. Wait for input notifications before enabling controls.
- On idle Home, allow one change to another previously successful route for the same paired receiver. A Classic failure or 18 seconds of idle advertising can trigger this. Never treat an unpaired receiver or a different device as a fallback.
- Do not switch while scanning, pairing, controlling a device, checking accessories or waiting for a receiver that has already begun input setup. A rejected pairing is not permission to create a new bond.
- Android can request a connection. The receiving system still decides whether to enable input. Bluke cannot force the receiver to start its input driver.

## Adding a Bluetooth accessory during use

1. Open Passthrough. If Android already supplies the mouse, keyboard or controller, keep the working receiver connection. Check inputs and tap Start. Bluke never starts forwarding based on a Bluetooth event alone.
2. When Classic is active, Android can disable the phone’s input host service. If a bonded Bluetooth input device connects and no usable input appears for 750 ms, Passthrough can move to the same receiver’s previously working LE route. This requires automatic reconnection and a recent accessory event (within 15 seconds). New activity, another destination or a disconnect invalidates the request.
3. If Android never reports the accessory, use **Use a Bluetooth accessory** on the empty Passthrough screen. Confirm the change, then wake the accessory. Setup keeps the current destination even if a different computer used LE before. Dismissing the prompt cancels the automatic switch for that arrival. A receiver that has never accepted LE input may need pairing.
4. When forwarding ends, return Home and use the on-screen controls on that connection. Switching back to Classic would risk disconnecting the accessory.

### Automated checks

The manager tests simulate Android accessory broadcasts and GATT callbacks. They exercise saved and first-time connections, reject subscriptions from another bonded receiver and check that disconnect invalidates pending input. These checks cannot prove that Windows will subscribe or receive pointer movement.

### Hardware verification still required

Start with working Classic input and a receiver previously tested with LE. Switch on a bonded mouse just before and just after opening Passthrough. Record low-level accessory connection, Android input enumeration, Classic release, LE input subscriptions and actual pointer delivery separately. Repeat after waking the mouse, unplugging USB input, interrupting a handoff and returning Home. Verify that no second receiver gets input. Avoid querying GATT services from the receiver during this test, since the query can itself trigger recovery.

## Recovery checks

- The phone-side reconnect build restored input after an in-place update and a cold launch on one Android 16 phone and Windows laptop. No PC helper, pairing change or radio reset was used in those trials. The first queued request produced a link callback after about 170 ms. This measures link establishment, not input latency or the time until controls were ready.
- The device picker and Home share the status card, scan actions and paired device list. A manual LE request is tied to the selected device and expires after 18 seconds. An explicit disconnect pauses advertising and automatic reconnect until the user initiates a new connection or makes the phone available again.

- A Windows receiver with a saved LE pairing did not establish Classic input. Cancelling the outgoing Classic attempt returned to Ready and preserved all six saved devices. The phone ran Android 16, so the Android 17 pairing cancellation path still needs a hardware check.
- On the Home-based build, restarting advertising alone did not produce a connection during the observation window. A Windows-side uncached GATT service query restored the saved session and all four input subscriptions without another pairing. Bluke cannot issue that client query on the receiver’s behalf.
- On an earlier build, repeated links without input subscriptions recovered after restarting the phone’s Bluetooth. Windows registered an isolated Shift press and release and horizontal pointer movement. A subscription is weaker evidence than actual input delivery.

## Connection and input rules

Both paths publish the same forwarding destination. It includes the receiving device, a session number and the inputs the receiver accepts. The dashboard uses these to enable Start. Bluke checks the session again at Start, on resuming after a temporary overlay and before sending input. A device change, a release or a lost subscription invalidates the previous session. The receiver must be ready again before starting. Replacing a connection is an explicit choice because the receiving device may require a new pairing.

- Treat a saved pairing, a live BLE connection and enabled input reports as separate facts. An advertisement or a service read cannot authorize input.
- Only a bonded receiver that enables input notifications can become the host. Track keyboard, pointer, gamepad and media separately. A motion subscription alone cannot start a session.
- Release held inputs when leaving a control surface. Retire work from the old session on disconnect, host change or capability loss. Replace queued motion and presses with neutral reports for the subscribed inputs. A new subscription cannot restore an old held state.
- A short overlay can resume forwarding within three seconds if the activity stayed visible, the same devices are selected and the post-release session still matches. Press held keys again.
- On losing the connection, return to the dashboard. Check receiver availability and input subscriptions before recommending a new pairing. Standard Apple compatibility settings apply to Classic. BLE uses the shared report map. Motion and rumble forwarding remain unavailable on BLE.

## Verification record

| Check | Evidence | Scope |
| --- | --- | --- |
| Lab debug APK, JVM and Robolectric suite | 569 passed, zero failures or skips | Final installed build |
| Android lint | Zero errors, two dependency version warnings and one state allocation hint | Final installed build |
| Subscription changes | All 256 transitions among subsets of four input reports, stale tickets, closed sessions and missing hosts | Automated policy tests |
| Source release | All 16 subscription sets, a saturated queue and repeated releases | Automated queue tests |
| BLE dashboard → keyboard → settings → keyboard → dashboard, touchpad and back | 1,091 samples over two minutes with no observed Windows BLE disconnect | Earlier build in this iteration, one Android phone and one Windows laptop. Sampling can miss brief interruptions |
| Reconnecting after installation | A Windows uncached GATT service query restored the saved BLE session without re-pairing | External diagnostic helper, not automatic recovery in Bluke |
| Final APK | Installed with app data retained | Live input testing paused before sending any test input |

## Remaining hardware checks

Run only when the receiver is idle and a harmless test window has focus. Record the app revision, sender and receiver OS versions, transport, subscribed reports, timing and any external recovery step. Avoid recording typed content or pairing codes.

1. Establish BLE using the existing bond. Record whether the receiver reconnects unaided. If it stalls, distinguish advertising, service reads, notification subscriptions and actual report receipt.
2. Verify one isolated Shift down and up at the receiver and a short horizontal pointer movement. Check host lock indicators. Repeat after switching sources and confirm no held state survives.
3. Verify controller axes, triggers, D-pad, simultaneous buttons and media keys in an input viewer. Check actual accessory forwarding and switching back to on-screen controls.
4. Repeat rotation, settings, brief overlays, background and foreground, receiver sleep and reconnect. Check delayed callbacks and partial subscriptions. Do not unpair devices or toggle radios without explicit approval.
5. Compare Classic and BLE first-input delay, sustained latency, missed releases and reconnect behavior. Repeat on Android, Apple devices and other receivers before making broader compatibility claims.
