#!/usr/bin/env bash
# The CI emulator is disposable. Never run this on a personal device.
set -euo pipefail
[[ "$GITHUB_ACTIONS" == true && "$ANDROID_SERIAL" == emulator-5580 ]]
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
pkg=dev.arnv.bluke
mkdir -p upgrade
cd upgrade
signer=$(find "$ANDROID_HOME/build-tools" -name apksigner | sort -V | tail -1)
curl -fLsS --retry 3 https://github.com/arnav-kr/Bluke/releases/download/v1.1.0/bluke-1.1.0.apk -o baseline.apk
echo '8c34f683315c7ccacdc5f3cf78bf6e8d7b8546bfb83f7275d112dd8ae58b5487  baseline.apk' | sha256sum -c -
"$signer" verify baseline.apk
"$signer" sign --ks "$RUNNER_TEMP/qa.jks" --ks-pass pass:android --out old.apk baseline.apk
adb uninstall "$pkg.test"
adb uninstall "$pkg"
adb root
adb wait-for-device
[[ "$(adb shell id -u | tr -d '\r')" == 0 ]]
adb install -g old.apk
launch() {
  adb shell am start -W -n "$pkg/.MainActivity"
  sleep 5
  adb exec-out screencap -p > "$1.png"
  adb shell rm -f /data/local/tmp/upgrade.xml
  adb shell uiautomator dump /data/local/tmp/upgrade.xml
  adb exec-out cat /data/local/tmp/upgrade.xml > "$1.xml"
}
launch before
adb shell am force-stop "$pkg"
# Seed documented code-10 preferences under the original UID before replacing the APK.
dir=/data/user/0/$pkg
owner=$(adb shell stat -c %u "$dir" | tr -d '\r')
[[ "$owner" =~ ^[0-9]+$ && "$owner" -ge 10000 ]]
prefs=$dir/shared_prefs/app_prefs.xml
adb shell "mkdir -p $dir/shared_prefs; cat > $prefs" <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
<boolean name="has_seen_onboarding" value="true" />
<boolean name="has_seen_help" value="true" />
<int name="last_run_version_code" value="10" />
<int name="keyboard_customization_schema" value="2" />
<string name="keyboard_geometry">BALANCED_65</string>
<string name="keyboard_theme_id">builtin:OLIVIA</string>
<boolean name="key_sound_enabled" value="false" />
</map>
XML
adb shell "chown $owner:$owner $dir/shared_prefs $prefs && restorecon -R $dir/shared_prefs"
launch seeded
adb shell am force-stop "$pkg"
adb install -r ../app/build/outputs/apk/release/app-release.apk
launch updated
python3 - <<'PY'
import re, subprocess, xml.etree.ElementTree as ET
root = ET.parse('updated.xml')
node = next(n for n in root.iter('node') if n.get('text') == 'Got it')
assert any('Changelog' in n.get('text','') for n in root.iter('node'))
l,t,r,b = map(int,re.findall(r'\d+',node.get('bounds')))
subprocess.run(['adb','shell','input','tap',str((l+r)//2),str((t+b)//2)],check=True)
PY
sleep 2
adb shell am force-stop "$pkg"
launch reopened
adb exec-out cat "$prefs" > after.xml
python3 - <<'PY'
import xml.etree.ElementTree as ET
vals={n.get('name'):n.get('value',n.text) for n in ET.parse('after.xml').getroot()}
for k,v in dict(keyboard_geometry='BALANCED_65',keyboard_theme_id='builtin:OLIVIA',
                key_sound_enabled='false',has_seen_onboarding='true').items():
    assert vals.get(k)==v,(k,vals.get(k))
assert int(vals['last_run_version_code'])>10
assert vals.get('experimental_controls','false')=='false'
texts=[n.get('text','') for n in ET.parse('reopened.xml').iter('node')]
assert any('Passthrough' in (n.get('text'), n.get('content-desc')) for n in ET.parse('reopened.xml').iter('node')), texts
assert 'Got it' not in texts and not any('Changelog' in t for t in texts)
assert any(n.get('package')=='dev.arnv.bluke' for n in ET.parse('reopened.xml').iter('node'))
print('In-place update kept layout, theme and mute. Notes dismissed once. Experiments off.')
PY

# Exercise the public settings path on the upgraded, optimized build (#64).
adb shell am start -W -n "$pkg/.SettingsActivity"
python3 - <<'PY'
import re, subprocess, time, xml.etree.ElementTree as ET

def shell(*args):
    return subprocess.check_output(["adb", "shell", *args])

def find(label):
    path = "/data/local/tmp/bluke-settings.xml"
    for _ in range(4):
        time.sleep(1)
        shell("rm", "-f", path)
        shell("uiautomator", "dump", path)
        try:
            root = ET.fromstring(shell("cat", path))
        except (subprocess.CalledProcessError, ET.ParseError):
            continue
        for node in root.iter("node"):
            if label in node.get("text", "").splitlines() and node.get("package") == "dev.arnv.bluke":
                l, t, r, b = map(int, re.findall(r"-?\d+", node.get("bounds")))
                if l < r and t < b:
                    return str((l+r)//2), str((t+b)//2)
    raise AssertionError(f"Missing visible settings row after upgrade: {label}")

for label in ("Keyboard", "Phone Keyboard"):
    shell("input", "tap", *find(label))
find("Extra keys")
PY
adb exec-out screencap -p > phone-keyboard-upgrade.png
adb shell am force-stop "$pkg"

# Save unedited QA captures separately from approved store images.
for size in phone tablet; do
  if [[ "$size" == tablet ]]; then
    adb shell wm size 1920x1200
    adb shell wm density 240
    sleep 3
  fi
  for screen in Settings KeyboardThemes SoundPacks Help; do
    adb shell am start -W -n "$pkg/.${screen}Activity"
    sleep 3
    adb exec-out screencap -p > "$size-$screen.png"
  done
done
