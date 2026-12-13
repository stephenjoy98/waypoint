#!/usr/bin/env bash
# Emulator smoke test, run by CI on a booted emulator: installs the debug APK, waits for the GTA VI map, opens a
# pin's sheet and ticks it off, long-presses another, opens the filters, the game picker (GTA V, GTA IV and back),
# search, Collections and a collection, then Settings (light theme), Backup, Updates, About and Changelog, and
# saves a screenshot of each, a screen recording, the UI tree where a tap missed, and the logs. Exits non-zero only
# if the app crashed.
#
#   tools/emulator-smoke.sh <debug.apk> <version> [output dir]
set -uo pipefail

APK=$1
VERSION=$2
OUT=${3:-emulator-output}
PKG=io.github.stephenjoy98.waypoint
mkdir -p "$OUT"
NOTES="$OUT/steps.txt"
: > "$NOTES"

note() { echo "$*" | tee -a "$NOTES"; }

shot() {
    sleep "${2:-3}"
    adb exec-out screencap -p > "$OUT/$1.png" && note "screenshot $1"
}

# The emulator itself sometimes shows "… isn't responding" (often the launcher); tap Wait so it doesn't block.
dismiss_system_dialogs() {
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    if adb shell cat /sdcard/ui.xml | grep -q "isn't responding\|keeps stopping"; then
        local xy
        xy=$(adb shell cat /sdcard/ui.xml | python3 -I -c "
import re, sys
for m in re.finditer(r'text=\"(Wait|Close app|OK)\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]', sys.stdin.read()):
    x1, y1, x2, y2 = map(int, m.groups()[1:])
    print((x1 + x2) // 2, (y1 + y2) // 2)
    break
")
        if [ -n "$xy" ]; then
            # shellcheck disable=SC2086
            adb shell input tap $xy
            note "dismissed a system 'not responding' dialog"
            sleep 2
        fi
    fi
}

# Taps the centre of the first on-screen element whose text (mode text) or content description (mode desc)
# is exactly $2. Saves the UI tree and notes it if there's no such element.
# A slow emulator can still be drawing (or showing the launcher) at the first look, so it looks again for ~15 s.
tap() {
    local mode=$1 label=$2 xy="" try
    for try in 1 2 3 4 5 6; do
    dismiss_system_dialogs
    # A failed dump would leave the previous tree behind; start from none.
    adb shell rm -f /sdcard/ui.xml
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb pull /sdcard/ui.xml "$OUT/.ui.xml" > /dev/null 2>&1
    xy=$(python3 -I - "$OUT/.ui.xml" "$mode" "$label" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, mode, label = sys.argv[1:4]
attr = "text" if mode == "text" else "content-desc"
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(0)
for node in root.iter("node"):
    if node.get(attr) == label:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
    [ -n "$xy" ] && break
    sleep 2
    done
    if [ -n "$xy" ]; then
        # shellcheck disable=SC2086
        adb shell input tap $xy
        note "tapped $mode \"$label\" at $xy"
    else
        local name
        name="missing-$(echo "$label" | tr -c 'A-Za-z0-9' '-')"
        cp "$OUT/.ui.xml" "$OUT/$name.xml" 2>/dev/null
        note "MISSING $mode \"$label\" (UI tree saved as $name.xml)"
    fi
}

back() { adb shell input keyevent KEYCODE_BACK; sleep "${1:-2}"; }

# Prints "x y" for the centre of the first element whose text is exactly $1 (nothing if there's none).
centre_of() {
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb pull /sdcard/ui.xml "$OUT/.ui.xml" > /dev/null 2>&1
    python3 -I - "$OUT/.ui.xml" "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(0)
for node in root.iter("node"):
    if node.get("text") == sys.argv[2]:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
}

# Centre of the first element whose text starts with $1 (mode "prefix") or whose content-desc is $1 (mode "desc").
centre_match() {
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb pull /sdcard/ui.xml "$OUT/.ui.xml" > /dev/null 2>&1
    python3 -I - "$OUT/.ui.xml" "$1" "$2" <<'PY'
import re, sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(0)
mode, want = sys.argv[2], sys.argv[3]
for node in root.iter("node"):
    ok = (node.get("text") or "").startswith(want) if mode == "prefix" else node.get("content-desc") == want
    if ok:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
}

# Like tap, but scrolls down (up to 5 times) until the element is on screen.
tap_scrolling() {
    local mode=$1 label=$2 attr
    [ "$mode" = text ] && attr=text || attr=content-desc
    for _ in 1 2 3 4 5; do
        adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
        if adb shell cat /sdcard/ui.xml | grep -q "$attr=\"$label\""; then
            tap "$mode" "$label"
            return
        fi
        adb shell input swipe 540 1700 540 700 300
        sleep 1
    done
    tap "$mode" "$label"
}

# Brings the app back to the front, so one missed tap can't end the run.
front() {
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
    sleep 2
}

adb wait-for-device
# Screen size, for taps in map space (pins are drawn by MapLibre, so they aren't in the UI tree).
read -r SW SH <<< "$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -n1 | tr x ' ')"

note "Waypoint $VERSION on $(adb shell getprop ro.build.version.release | tr -d '\r') (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"

# -g grants the runtime permissions it asks for (notifications).
adb install -r -g "$APK" | tee -a "$NOTES"

adb logcat -c
adb shell screenrecord --time-limit 170 --bit-rate 3000000 /sdcard/run.mp4 &
REC=$!

adb shell am start -W -n "$PKG/.ui.MainActivity" | tee -a "$NOTES"
for _ in $(seq 1 20); do
    dismiss_system_dialogs
    adb shell cat /sdcard/ui.xml | grep -q 'text="GTA VI"' && break
    sleep 3
done
# The map's tiles come over the network; give them time.
shot 01-map-gta6 12

# Zoom in on the centre (double tap), then tap pins near the middle until one opens its sheet.
adb shell input tap $((SW / 2)) $((SH / 2)); adb shell input tap $((SW / 2)) $((SH / 2))
shot 02-map-zoomed 6
opened=""
for dy in 0 -60 60 -120 120 -180 180; do
    for dx in 0 -60 60 -120 120; do
        adb shell input tap $((SW / 2 + dx)) $((SH / 2 + dy))
        sleep 2
        adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
        if adb shell cat /sdcard/ui.xml | grep -q 'text="Mark found"\|text="Found"'; then opened=1; break 2; fi
    done
done
if [ -n "$opened" ]; then
    note "opened a pin's sheet"
    shot 03-item-sheet 4
    tap text "Mark found"
    shot 04-item-found 2
    back
else
    note "MISSING: no pin opened near the centre"
fi

tap text "Showing all"
shot 05-filters 2
back

tap text "GTA VI"
shot 06-game-picker 2
tap text "Grand Theft Auto V"
shot 07-map-gta5 12
tap text "GTA V"
tap text "Grand Theft Auto IV"
shot 08-map-gta4 10
tap text "GTA IV"
tap text "Grand Theft Auto VI"
sleep 4

xy=$(centre_match prefix "Search ")
if [ -n "$xy" ]; then adb shell input tap $xy; note "tapped search at $xy"; else note "MISSING search bar"; fi
sleep 2
adb shell input text "flamingo"
shot 09-search 3
back 1
back 1

front
tap text "Collections"
shot 10-collections 3
tap text "Cocaine Flamingos"
shot 11-collection 3
back
tap_scrolling text "Landmarks"
shot 12-collection-landmarks 3
back

tap text "Settings"
shot 13-settings 2
tap text "Light"
shot 14-settings-light 2
tap text "Map"
shot 15-map-light 8
tap text "Settings"
tap text "Dark"
tap text "Backup"
shot 16-backup 3
back
tap_scrolling text "Updates"
shot 17-updates 4
back
tap_scrolling text "About Waypoint"
shot 18-about 3
xy=$(centre_match prefix "See all")
if [ -n "$xy" ]; then adb shell input tap $xy; note "tapped See all at $xy"; else note "MISSING \"See all\" features row"; fi
shot 19-about-features 2
back
for i in 1 2; do adb shell input swipe 540 1800 540 700 300; done
shot 20-about-credits 2
tap_scrolling text "Changelog"
shot 21-changelog 3
back
for i in 1 2 3 4 5; do adb shell input swipe 540 1800 540 400 300; done
shot 22-about-bottom 2
back
back
shot 23-home-again 3

kill "$REC" 2> /dev/null
sleep 3
adb pull /sdcard/run.mp4 "$OUT/run.mp4" > /dev/null 2>&1 || note "no screen recording"

adb logcat -d > "$OUT/logcat.txt"
adb logcat -d -b crash > "$OUT/crash.txt"
rm -f "$OUT/.ui.xml"

if grep -q "Process: $PKG" "$OUT/crash.txt"; then
    note "CRASH: see crash.txt"
    exit 1
fi
if ! adb shell pidof "$PKG" > /dev/null; then
    note "The app isn't running at the end of the test"
    exit 1
fi
note "No crashes"
