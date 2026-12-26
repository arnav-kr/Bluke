# Privacy Policy for Bluke

Last updated: December 26, 2026

**Bluke** ("the App") is committed to protecting your privacy. This Privacy Policy explains how the App handles user information and data.

---

## 1. Information Collection and Use

Bluke sends keyboard, pointer, controller and media commands to a receiving device over Bluetooth.

* **Input passthrough**. Bluke forwards input from selected accessories only after you start forwarding. The alternate wireless relay is an optional experiment. Check the destination before starting and stop forwarding before typing sensitive information.
* **Local files**. Bluke stores imported sound packs, custom layouts and preferences on the phone. Android’s backup settings may affect app data.

* **Local data**. Bluke remembers settings and the last Bluetooth host for reconnection. Android manages pairing. Bluke does not send this data to a server.
* **Keyboard and clipboard**. Input goes to the connected host over Bluetooth. The phone keyboard can temporarily display recent input. Your chosen Android keyboard has its own privacy settings.
* **Optional diagnostics**. Developer mode can retain local connection details and timing. Older builds may include raw input reports. Review logs before sharing and never record sensitive input.
* **No Telemetry or Analytics**: The App does not contain any tracking software, telemetry, cookies, or third-party analytics libraries.

---

## 2. Permissions Required

To function properly, Bluke requires the following system permissions on your Android device:

* **Bluetooth / Bluetooth Connect / Bluetooth Advertise / Bluetooth Scan**: Used exclusively to discover, pair with, and connect to host devices (computers, tablets, TVs, etc.) as a Bluetooth HID device.
* **Location**. Android 11 and earlier require location permission for Bluetooth discovery. On Android 12 and later Bluke requests Nearby devices access.
* **Vibrate** provides feedback for controls.
* **Connected device foreground service** keeps Bluetooth sessions available while the app is in use. Android may show a notification.

None of these permissions are used to collect data or track your behavior.

---

## 3. Data Transmission and Security

All communication between the App and your paired device occurs directly over local Bluetooth connections. Bluke does not request internet access. The receiving device can read input sent to it. Only pair with devices you trust.

---

## 4. Third-Party Services

The App does not integrate with any third-party services, ad networks, or cloud databases. 

---

## 5. Changes to This Privacy Policy

We may update this Privacy Policy from time to time. Any changes will be posted directly within the App's source repository with an updated date at the top of this document.

---

## 6. Contact Us

If you have any questions or feedback regarding this Privacy Policy, please open an issue in the official source code repository.
