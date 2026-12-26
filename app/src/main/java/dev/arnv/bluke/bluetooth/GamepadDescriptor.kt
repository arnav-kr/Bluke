package dev.arnv.bluke.bluetooth

private fun keyboardCollection(apple: Boolean) = byteArrayOf(
    0x05.toByte(), 0x01.toByte(),         // USAGE_PAGE (Generic Desktop)
    0x09.toByte(), 0x06.toByte(),         // USAGE (Keyboard)
    0xa1.toByte(), 0x01.toByte(),         // COLLECTION (Application)
    0x85.toByte(), 0x01.toByte(),         //   REPORT_ID (1)
    0x05.toByte(), 0x07.toByte(),         //   USAGE_PAGE (Keyboard)
    0x19.toByte(), 0xe0.toByte(),         //   USAGE_MINIMUM (Keyboard LeftControl)
    0x29.toByte(), 0xe7.toByte(),         //   USAGE_MAXIMUM (Keyboard Right GUI)
    0x15.toByte(), 0x00.toByte(),         //   LOGICAL_MINIMUM (0)
    0x25.toByte(), 0x01.toByte(),         //   LOGICAL_MAXIMUM (1)
    0x75.toByte(), 0x01.toByte(),         //   REPORT_SIZE (1)
    0x95.toByte(), 0x08.toByte(),         //   REPORT_COUNT (8)
    0x81.toByte(), 0x02.toByte(),         //   INPUT (Data,Var,Abs) - Modifier byte
    0x95.toByte(), 0x01.toByte(),         //   REPORT_COUNT (1)
    0x75.toByte(), 0x08.toByte(),         //   REPORT_SIZE (8)
    0x81.toByte(), 0x03.toByte(),         //   INPUT (Cnst,Var,Abs) - Reserved byte
    0x95.toByte(), 0x05.toByte(),         //   REPORT_COUNT (5)
    0x75.toByte(), 0x01.toByte(),         //   REPORT_SIZE (1)
    0x05.toByte(), 0x08.toByte(),         //   USAGE_PAGE (LEDs)
    0x19.toByte(), 0x01.toByte(),         //   USAGE_MINIMUM (Num Lock)
    0x29.toByte(), 0x05.toByte(),         //   USAGE_MAXIMUM (Kana)
    0x91.toByte(), 0x02.toByte(),         //   OUTPUT (Data,Var,Abs) - LED report
    0x95.toByte(), 0x01.toByte(),         //   REPORT_COUNT (1)
    0x75.toByte(), 0x03.toByte(),         //   REPORT_SIZE (3)
    0x91.toByte(), 0x03.toByte(),         //   OUTPUT (Cnst,Var,Abs) - LED report padding
    0x95.toByte(), 0x06.toByte(),         //   REPORT_COUNT (6)
    0x75.toByte(), 0x08.toByte(),         //   REPORT_SIZE (8)
    0x15.toByte(), 0x00.toByte(),         //   LOGICAL_MINIMUM (0)
    *(if (apple) byteArrayOf(0x26, -1, 0) else byteArrayOf(0x25, 0x65)), // Logical maximum
    0x05.toByte(), 0x07.toByte(),         //   USAGE_PAGE (Keyboard)
    0x19.toByte(), 0x00.toByte(),         //   USAGE_MINIMUM (Reserved)
    *(if (apple) byteArrayOf(0x2a, -1, 0) else byteArrayOf(0x29, 0x65)), // Usage maximum
    0x81.toByte(), 0x00.toByte(),         //   INPUT (Data,Ary,Abs) - Keycodes (6 bytes)
    0xc0.toByte(),                        // END_COLLECTION

)
private val fullMouse = byteArrayOf(
    // Mouse/Trackpad (Report ID 2)
    0x05.toByte(), 0x01.toByte(),         // USAGE_PAGE (Generic Desktop)
    0x09.toByte(), 0x02.toByte(),         // USAGE (Mouse)
    0xa1.toByte(), 0x01.toByte(),         // COLLECTION (Application)
    0x85.toByte(), 0x02.toByte(),         //   REPORT_ID (2)
    0x09.toByte(), 0x01.toByte(),         //   USAGE (Pointer)
    0xa1.toByte(), 0x00.toByte(),         //   COLLECTION (Physical)
    0x05.toByte(), 0x09.toByte(),         //     USAGE_PAGE (Button)
    0x19.toByte(), 0x01.toByte(),         //     USAGE_MINIMUM (Button 1)
    0x29.toByte(), 0x05.toByte(),         //     USAGE_MAXIMUM (Button 5)
    0x15.toByte(), 0x00.toByte(),         //     LOGICAL_MINIMUM (0)
    0x25.toByte(), 0x01.toByte(),         //     LOGICAL_MAXIMUM (1)
    0x95.toByte(), 0x05.toByte(),         //     REPORT_COUNT (5)
    0x75.toByte(), 0x01.toByte(),         //     REPORT_SIZE (1)
    0x81.toByte(), 0x02.toByte(),         //     INPUT (Data,Var,Abs) - L, R, M, back, forward
    0x95.toByte(), 0x01.toByte(),         //     REPORT_COUNT (1)
    0x75.toByte(), 0x03.toByte(),         //     REPORT_SIZE (3)
    0x81.toByte(), 0x03.toByte(),         //     INPUT (Cnst,Var,Abs) - padding
    0x05.toByte(), 0x01.toByte(),         //     USAGE_PAGE (Generic Desktop)
    0x09.toByte(), 0x30.toByte(),         //     USAGE (X)
    0x09.toByte(), 0x31.toByte(),         //     USAGE (Y)
    0x15.toByte(), 0x81.toByte(),         //     LOGICAL_MINIMUM (-127)
    0x25.toByte(), 0x7f.toByte(),         //     LOGICAL_MAXIMUM (127)
    0x75.toByte(), 0x08.toByte(),         //     REPORT_SIZE (8)
    0x95.toByte(), 0x02.toByte(),         //     REPORT_COUNT (2)
    0x81.toByte(), 0x06.toByte(),         //     INPUT (Data,Var,Rel) - delta X and Y movement
    0x09.toByte(), 0x38.toByte(),         //     USAGE (Wheel)
    0x15.toByte(), 0x81.toByte(),         //     LOGICAL_MINIMUM (-127)
    0x25.toByte(), 0x7f.toByte(),         //     LOGICAL_MAXIMUM (127)
    0x75.toByte(), 0x08.toByte(),         //     REPORT_SIZE (8)
    0x95.toByte(), 0x01.toByte(),         //     REPORT_COUNT (1)
    0x81.toByte(), 0x06.toByte(),         //     INPUT (Data,Var,Rel) - scroll wheel
    0x05, 0x0c,                           //     USAGE_PAGE (Consumer)
    0x0a, 0x38, 0x02,                     //     USAGE (AC Pan, 0x0238)
    0x81.toByte(), 0x06,                  //     INPUT (Data,Var,Rel) - horizontal wheel
    0xc0.toByte(),                        //   END_COLLECTION
    0xc0.toByte(),                        // END_COLLECTION

)
private val appleMouse = byteArrayOf(
    0x05.toByte(), 0x01.toByte(),         // USAGE_PAGE (Generic Desktop)
    0x09.toByte(), 0x02.toByte(),         // USAGE (Mouse)
    0xa1.toByte(), 0x01.toByte(),         // COLLECTION (Application)
    0x85.toByte(), 0x02.toByte(),         //   REPORT_ID (2)
    0x09.toByte(), 0x01.toByte(),         //   USAGE (Pointer)
    0xa1.toByte(), 0x00.toByte(),         //   COLLECTION (Physical)
    0x05.toByte(), 0x09.toByte(),         //     USAGE_PAGE (Button)
    0x19.toByte(), 0x01.toByte(),         //     USAGE_MINIMUM (Button 1)
    0x29.toByte(), 0x03.toByte(),         //     USAGE_MAXIMUM (Button 3)
    0x15.toByte(), 0x00.toByte(),         //     LOGICAL_MINIMUM (0)
    0x25.toByte(), 0x01.toByte(),         //     LOGICAL_MAXIMUM (1)
    0x95.toByte(), 0x03.toByte(),         //     REPORT_COUNT (3)
    0x75.toByte(), 0x01.toByte(),         //     REPORT_SIZE (1)
    0x81.toByte(), 0x02.toByte(),         //     INPUT (Data,Var,Abs) - L, R, M clicks
    0x95.toByte(), 0x01.toByte(),         //     REPORT_COUNT (1)
    0x75.toByte(), 0x05.toByte(),         //     REPORT_SIZE (5)
    0x81.toByte(), 0x03.toByte(),         //     INPUT (Cnst,Var,Abs) - padding
    0x05.toByte(), 0x01.toByte(),         //     USAGE_PAGE (Generic Desktop)
    0x09.toByte(), 0x30.toByte(),         //     USAGE (X)
    0x09.toByte(), 0x31.toByte(),         //     USAGE (Y)
    0x15.toByte(), 0x81.toByte(),         //     LOGICAL_MINIMUM (-127)
    0x25.toByte(), 0x7f.toByte(),         //     LOGICAL_MAXIMUM (127)
    0x75.toByte(), 0x08.toByte(),         //     REPORT_SIZE (8)
    0x95.toByte(), 0x02.toByte(),         //     REPORT_COUNT (2)
    0x81.toByte(), 0x06.toByte(),         //     INPUT (Data,Var,Rel) - delta X and Y movement
    0x09.toByte(), 0x38.toByte(),         //     USAGE (Wheel)
    0x15.toByte(), 0x81.toByte(),         //     LOGICAL_MINIMUM (-127)
    0x25.toByte(), 0x7f.toByte(),         //     LOGICAL_MAXIMUM (127)
    0x75.toByte(), 0x08.toByte(),         //     REPORT_SIZE (8)
    0x95.toByte(), 0x01.toByte(),         //     REPORT_COUNT (1)
    0x81.toByte(), 0x06.toByte(),         //     INPUT (Data,Var,Rel) - scroll wheel
    0xc0.toByte(),                        //   END_COLLECTION
    0xc0.toByte(),                        // END_COLLECTION
)

private val controllerCollections = byteArrayOf(
    // Gamepad (Report ID 3)
    0x05.toByte(), 0x01.toByte(),         // USAGE_PAGE (Generic Desktop)
    0x09.toByte(), 0x05.toByte(),         // USAGE (Gamepad)
    0xa1.toByte(), 0x01.toByte(),         // COLLECTION (Application)
    0x85.toByte(), 0x03.toByte(),         //   REPORT_ID (3)
    0x05.toByte(), 0x09.toByte(),         //   USAGE_PAGE (Button)
    0x19.toByte(), 0x01.toByte(),         //     USAGE_MINIMUM (Button 1)
    0x29.toByte(), GAMEPAD_BUTTON_COUNT.toByte(), // USAGE_MAXIMUM (Button 19)
    0x15.toByte(), 0x00.toByte(),         //     LOGICAL_MINIMUM (0)
    0x25.toByte(), 0x01.toByte(),         //     LOGICAL_MAXIMUM (1)
    0x75.toByte(), 0x01.toByte(),         //     REPORT_SIZE (1)
    0x95.toByte(), GAMEPAD_BUTTON_COUNT.toByte(), // REPORT_COUNT (19)
    0x81.toByte(), 0x02.toByte(),         //     INPUT (Data,Var,Abs) - 19 Buttons
    0x75.toByte(), 0x01.toByte(),         //     REPORT_SIZE (1)
    0x95.toByte(), GAMEPAD_BUTTON_PADDING_BITS.toByte(), // REPORT_COUNT (5)
    0x81.toByte(), 0x03.toByte(),         //     INPUT (Cnst,Var,Abs) - button padding
    0x05.toByte(), 0x01.toByte(),         //     USAGE_PAGE (Generic Desktop)
    0x09.toByte(), 0x39.toByte(),         //     USAGE (Hat Switch)
    0x15.toByte(), 0x00.toByte(),         //     LOGICAL_MINIMUM (0)
    0x25.toByte(), 0x07.toByte(),         //     LOGICAL_MAXIMUM (7)
    0x35.toByte(), 0x00.toByte(),         //     PHYSICAL_MINIMUM (0)
    0x46.toByte(), 0x3b.toByte(), 0x01.toByte(), // PHYSICAL_MAXIMUM (315)
    0x65.toByte(), 0x14.toByte(),         //     UNIT (English Rotation, degrees)
    0x75.toByte(), 0x04.toByte(),         //     REPORT_SIZE (4)
    0x95.toByte(), 0x01.toByte(),         //     REPORT_COUNT (1)
    0x81.toByte(), 0x42.toByte(),         //     INPUT (Data,Var,Abs,Null)
    0x65.toByte(), 0x00.toByte(),         //     UNIT (None)
    0x75.toByte(), 0x04.toByte(),         //     REPORT_SIZE (4)
    0x95.toByte(), 0x01.toByte(),         //     REPORT_COUNT (1)
    0x81.toByte(), 0x03.toByte(),         //     INPUT (Cnst,Var,Abs) - byte padding
    0x05.toByte(), 0x01.toByte(),         //     USAGE_PAGE (Generic Desktop)
    0x09.toByte(), 0x30.toByte(),         //     USAGE (X) - Left Stick X
    0x09.toByte(), 0x31.toByte(),         //     USAGE (Y) - Left Stick Y
    0x09.toByte(), 0x32.toByte(),         //     USAGE (Z) - Right Stick X
    0x09.toByte(), 0x33.toByte(),         //     USAGE (Rx) - Right Stick Y
    0x09.toByte(), 0x35.toByte(),         //     USAGE (Rz) - Android Right Stick Y
    0x15.toByte(), 0x00.toByte(),         //     LOGICAL_MINIMUM (0)
    0x27.toByte(), 0xff.toByte(), 0xff.toByte(), 0x00.toByte(), 0x00.toByte(), // LOGICAL_MAXIMUM (65535)
    0x75.toByte(), 0x10.toByte(),         //     REPORT_SIZE (16)
    0x95.toByte(), 0x05.toByte(),         //     REPORT_COUNT (5)
    0x81.toByte(), 0x02.toByte(),         //     INPUT (Data,Var,Abs) - X, Y, Z, Rx, Rz
    // Retain existing axis offsets. Simulation controls are unsigned pedal axes.
    0x05, 0x02, 0x09, 0xc5.toByte(), 0x09, 0xc4.toByte(), // Brake, Accelerator
    0x15, 0x00, 0x26, 0xff.toByte(), 0x00,
    0x75, 0x08, 0x95.toByte(), 0x02, 0x81.toByte(), 0x02,
    // Vendor-defined output 5: weak motor, strong motor, duration in 10 ms units.
    0x06, 0x00, 0xff.toByte(), 0x85.toByte(), 0x05,
    0x19, 0x01, 0x29, 0x03, 0x95.toByte(), 0x03, 0x91.toByte(), 0x02,
    0xc0.toByte(),                        // END_COLLECTION (Application)

    // Opt-in controller motion, three little-endian float32 values in rad/s.
    0x06, 0x00, 0xff.toByte(), 0x09, 0x06, 0xa1.toByte(), 0x01,
    0x85.toByte(), 0x06, 0x19, 0x01, 0x29, 0x0c, 0x95.toByte(), 0x0c,
    0x81.toByte(), 0x02, 0xc0.toByte(),

)
private val consumerCollection = byteArrayOf(
    // Consumer controls (Report ID 4)
    0x05.toByte(), 0x0c.toByte(),         // USAGE_PAGE (Consumer)
    0x09.toByte(), 0x01.toByte(),         // USAGE (Consumer Control)
    0xa1.toByte(), 0x01.toByte(),         // COLLECTION (Application)
    0x85.toByte(), 0x04.toByte(),         //   REPORT_ID (4)
    0x15.toByte(), 0x00.toByte(),         //   LOGICAL_MINIMUM (0)
    0x26.toByte(), 0xff.toByte(), 0x03.toByte(), // LOGICAL_MAXIMUM (1023)
    0x19.toByte(), 0x00.toByte(),         //   USAGE_MINIMUM (Unassigned)
    0x2a.toByte(), 0xff.toByte(), 0x03.toByte(), // USAGE_MAXIMUM (1023)
    0x75.toByte(), 0x10.toByte(),         //   REPORT_SIZE (16)
    0x95.toByte(), 0x01.toByte(),         //   REPORT_COUNT (1)
    0x81.toByte(), 0x00.toByte(),         //   INPUT (Data,Ary,Abs)
    0xc0.toByte()                         // END_COLLECTION (Application)
)

// One source for the advertised bytes and the per-receiver compatibility checks.
internal class ReportLayout(collections: Map<HidCapability, ByteArray>) {
    val bytes = collections.values.fold(byteArrayOf()) { result, part -> result + part }
    val signatures = collections.mapValues { (_, part) ->
        java.util.Base64.getEncoder().encodeToString(part)
    }
    val signature = java.util.Base64.getEncoder().encodeToString(bytes)
}

private fun reportLayoutFor(apple: Boolean) = ReportLayout(buildMap {
    put(HidCapability.KEYBOARD, keyboardCollection(apple))
    put(HidCapability.POINTER, if (apple) appleMouse else fullMouse)
    if (!apple) put(HidCapability.CONTROLLER, controllerCollections)
    put(HidCapability.CONSUMER, consumerCollection)
})

internal val standardReports = reportLayoutFor(false)
internal val appleReports = reportLayoutFor(true)
internal val SHARED_HID_DESCRIPTOR = standardReports.bytes
private val appleDescriptor = appleReports.bytes

// All modes advertise the same fields, even on cold launch. Receivers may cache SDP
// across reconnects, so mode changes must only change the values inside these fields.
@Suppress("UNUSED_PARAMETER")
internal fun hidDescriptorForMode(mode: GamepadDpadOutputMode, apple: Boolean = false): ByteArray {
    return (if (apple) appleDescriptor else SHARED_HID_DESCRIPTOR).copyOf()
}

@Suppress("UNUSED_PARAMETER")
internal fun requiresGamepadDescriptorRestart(
    previous: GamepadDpadOutputMode,
    next: GamepadDpadOutputMode,
): Boolean = false

/** Wait for the latest descriptor choice without cancelling a registration already in flight. */
internal suspend fun registerLatestGamepadDescriptor(
    selectedMode: () -> GamepadDpadOutputMode,
    registeredMode: () -> GamepadDpadOutputMode?,
    register: suspend () -> Boolean,
): Boolean {
    do {
        if (!register()) return false
    } while (registeredMode()?.let {
        requiresGamepadDescriptorRestart(it, selectedMode())
    } != false)
    return true
}

