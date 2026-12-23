#!/bin/bash
# Opens the editor on a virtual phone, taps the size buttons and saves a screenshot after each tap.
set -e
PKG=com.example.notiftiles
mkdir -p shots
adb root; adb wait-for-device
adb install -r app/build/outputs/apk/debug/*.apk

# Your own settings, when tools/uitest/layout.txt is in the project (made with Arrange > Export layout)
if [ -f tools/uitest/layout.txt ]; then
  python3 - <<'PY'
import re, os
parts = re.split(r'^=== (\S+)\n', open('tools/uitest/layout.txt', encoding='utf-8').read(), flags=re.M)
os.makedirs('prefs', exist_ok=True)
for name, body in zip(parts[1::2], parts[2::2]):
    open('prefs/' + os.path.basename(name), 'w', encoding='utf-8').write(body)
PY
  adb shell mkdir -p /data/data/$PKG/shared_prefs
  for f in prefs/*.xml; do adb push "$f" /data/data/$PKG/shared_prefs/; done
  OWNER=$(adb shell stat -c %u /data/data/$PKG | tr -d '\r')
  adb shell chown -R $OWNER:$OWNER /data/data/$PKG/shared_prefs
  adb shell restorecon -R /data/data/$PKG
fi

adb shell am start -W -n $PKG/.v2.EditorActivity
sleep 8
shot() { adb exec-out screencap -p > shots/$1.png; }
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  adb pull /sdcard/ui.xml ui.xml >/dev/null
  XY=$(python3 - "$1" <<'PY'
import sys, re, xml.etree.ElementTree as ET
for n in ET.parse('ui.xml').iter('node'):
    if n.get('text', '').replace('\n', ' ').lower() == sys.argv[1].lower():
        a, b, c, d = map(int, re.findall(r'\d+', n.get('bounds')))
        print((a + c) // 2, (b + d) // 2)
        break
PY
)
  if [ -z "$XY" ]; then echo "Button not found: $1"; shot "missing"; exit 1; fi
  adb shell input tap $XY
  sleep 8
}
shot 1-editor
tap "Same size"; tap "Shortcuts"; tap "OK"; shot 2-same-size
tap "All +"; shot 3-all-plus
tap "All +"; shot 4-all-plus-twice
tap "Undo size"; shot 5-undo-size
adb logcat -d -s AndroidRuntime:E > shots/crashes.txt
