#!/usr/bin/env bash
# Emulator smoke test, run by CI on a booted emulator: installs the debug APK, waits for the GTA VI map, opens a
# pin's sheet and ticks it off, long-presses another, opens the filters, the game picker (GTA V, GTA IV and back),
# search, Collections and a collection, then Settings (light theme), Backup, Updates, About and Changelog, and
# saves a screenshot of each, a screen recording, the UI tree where a tap missed, and the logs. Exits non-zero only
# if the app crashed.
#
#   tools/emulator-smoke.sh <debug.apk> <version> [output dir] [suite]
#
# suite = map, games, search, collections, settings or all (default). CI runs the suites at the same time, each on its own
# emulator (app-common docs/CI.md); screenshot names don't overlap, so they can share one folder.
set -uo pipefail

APK=$1
VERSION=$2
OUT=${3:-emulator-output}
SUITE=${4:-all}
PKG=io.github.stephenjoy98.waypoint
mkdir -p "$OUT"
NOTES="$OUT/steps.txt"
: > "$NOTES"

note() { echo "$*" | tee -a "$NOTES"; }

# Waits (default 2 s, or $2) for the screen to settle, then saves a screenshot. Taps already wait for what
# they tap, so this pause only covers the animation into the new screen.
shot() {
    sleep "${2:-2}"
    adb exec-out screencap -p > "$OUT/$1.png" && note "screenshot $1"
}

# The emulator itself sometimes shows "… isn't responding" (often the launcher); tap Wait so it doesn't block.
dismiss_system_dialogs() {
    # A failed dump would leave the previous tree behind, and "Wait" would be tapped where the dialog no longer is.
    adb shell rm -f /sdcard/ui.xml
    adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" > /dev/null 2>&1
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

# True when the app's window has the focus (not the launcher, a system dialog or another app).
in_front() { adb shell dumpsys window 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' | grep -q "$PKG"; }

# Taps the centre of the first on-screen element whose text is exactly $2 (mode text), starts with $2 (mode
# prefix), contains $2 (mode contains) or whose content description is $2 (mode desc). One UI dump per look, up to 4 looks ~1.5 s apart (a
# slow emulator can still be drawing); a "not responding" dialog in the dump is dismissed, and if the app has
# left the front it is brought back, so one stray Back can't spoil the rest of the run. Saves the UI tree and
# notes it if there's no such element.
tap() {
    local mode=$1 label=$2 xy="" try
    for try in 1 2 3 4; do
        # A failed dump would leave the previous tree behind; start from none.
        adb shell rm -f /sdcard/ui.xml
        adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" > /dev/null 2>&1
        adb pull /sdcard/ui.xml "$OUT/.ui.xml" > /dev/null 2>&1
        xy=$(python3 -I - "$OUT/.ui.xml" "$mode" "$label" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, mode, label = sys.argv[1:4]
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(0)
def centre(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
    return f"{(x1 + x2) // 2} {(y1 + y2) // 2}"
nodes = list(root.iter("node"))
texts = " ".join(n.get("text") or "" for n in nodes)
if "isn't responding" in texts or "keeps stopping" in texts:
    for n in nodes:
        if n.get("text") in ("Wait", "Close app", "OK"):
            print("DIALOG", centre(n))
            sys.exit(0)
for n in nodes:
    t, d = n.get("text") or "", n.get("content-desc") or ""
    if (mode == "text" and t == label) or (mode == "prefix" and t.startswith(label)) or (mode == "contains" and label in t) or (mode == "desc" and d == label):
        print(centre(n))
        break
PY
)
        if [ "${xy%% *}" = DIALOG ]; then
            # shellcheck disable=SC2086
            adb shell input tap ${xy#DIALOG }
            note "dismissed a system 'not responding' dialog"
            xy=""; sleep 2; continue
        fi
        [ -n "$xy" ] && break
        if ! in_front; then note "the app wasn't in front; bringing it back"; front; continue; fi
        sleep 1.5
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

# Back, then make sure the app is still in front (Back on a top-level screen leaves it).
# The checked state and centre of the switch on the row whose title is $1, from one UI dump: "true 980 1234".
switch_at() {
    adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" > /dev/null 2>&1
    adb shell cat /sdcard/ui.xml | python3 -c '
import re, sys
xml = sys.stdin.read(); title = sys.argv[1]
nodes = re.findall(r"<node [^>]*>", xml)
def box(n):
    a = list(map(int, re.search(r"bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"", n).groups())); return a
row = next((box(n) for n in nodes if f"text=\"{title}\"" in n), None)
if row:
    y = (row[1] + row[3]) // 2
    for n in nodes:
        if "checkable=\"true\"" in n:
            b = box(n)
            if b[1] <= y <= b[3] and b[0] > row[0]:
                print(re.search(r" checked=\"(\w+)\"", n).group(1), (b[0] + b[2]) // 2, (b[1] + b[3]) // 2); break
' "$1"
}

back() {
    adb shell input keyevent KEYCODE_BACK
    sleep "${1:-2}"
    in_front || { note "Back left the app; bringing it back"; front; }
}

# Like tap, but scrolls (up to 20 swipes, enough for GTA VI's ~70 collections) until the element is on screen:
# down by default, up when $3 is "up".
tap_scrolling() {
    local mode=$1 label=$2 attr from=1800 to=600
    [ "${3:-}" = up ] && from=700 to=1900
    [ "$mode" = text ] && attr=text || attr=content-desc
    for _ in $(seq 20); do
        adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" > /dev/null 2>&1
        if adb shell cat /sdcard/ui.xml > "$OUT/.ui.xml" && grep -q "$attr=\"$label\"" "$OUT/.ui.xml"; then
            # Found, but low on the screen it can sit behind the floating dock: scroll it up a little first.
            local y
            y=$(python3 -I - "$OUT/.ui.xml" "$attr" "$label" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, attr, label = sys.argv[1:4]
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(0)
for n in root.iter("node"):
    if n.get(attr) == label:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds", "")))
        print((y1 + y2) // 2)
        break
PY
)
            if [ -n "$y" ] && [ "$y" -gt 1900 ]; then adb shell input swipe 540 1500 540 1000 400; sleep 1; fi
            tap "$mode" "$label"
            return
        fi
        adb shell input swipe 540 $from 540 $to 300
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

note "Suite $SUITE: Waypoint $VERSION on $(adb shell getprop ro.build.version.release | tr -d '\r') (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"

# -g grants the runtime permissions it asks for (notifications).
adb install -r -g "$APK" | tee -a "$NOTES"

# Every haptic played goes to the log (app-common's docs/HAPTICS.md); steps.txt lists them at the end.
adb shell setprop log.tag.Haptics VERBOSE
adb logcat -G 16M
adb logcat -c
adb shell screenrecord --time-limit 170 --bit-rate 3000000 /sdcard/run.mp4 &
REC=$!

adb shell am start -W -n "$PKG/.ui.MainActivity" | tee -a "$NOTES"
for _ in $(seq 1 20); do
    dismiss_system_dialogs
    adb shell cat /sdcard/ui.xml | grep -q 'text="GTA VI"' && break
    sleep 3
done

# Zoom all the way out, then drag hard the same way several times: the whole map must fit, and it must stay on screen
# (1.18.1: GTA V and IV stopped short of fitting, and any map could be dragged off into the dark).
zoom_out_and_drag() {
    for _ in 1 2 3 4 5 6 7 8; do tap desc "Zoom out"; done
    shot "$1-zoomed-out" 3
    for _ in 1 2 3 4; do adb shell input swipe $((SW / 10)) $((SH / 2)) $((SW * 9 / 10)) $((SH / 2)) 200; sleep 0.5; done
    for _ in 1 2 3 4; do adb shell input swipe $((SW / 2)) $((SH / 4)) $((SW / 2)) $((SH * 3 / 4)) 200; sleep 0.5; done
    shot "$1-dragged" 3
}

# Suite map: the GTA VI map, zoom, a pin's sheet (small, regular, closed), the filters sheet and its search.
suite_map() {
    # The map's tiles come over the network; give them time.
    shot 01-map-gta6 12

    # Zoom in on the centre (double tap), then tap pins near the middle until one opens its sheet.
    adb shell input tap $((SW / 2)) $((SH / 2)); adb shell input tap $((SW / 2)) $((SH / 2))
    shot 02-map-zoomed 6
    # The zoom buttons (1.10.0).
    tap desc "Zoom in"
    tap desc "Zoom in"
    shot 02b-zoom-buttons 3
    tap desc "Zoom out"
    tap desc "Zoom out"
    sleep 1
    # Taps around the middle of the map until a pin opens its sheet (or a chooser for pins on one spot).
    open_a_pin() {
        local dx dy
        for dy in 0 -60 60 -120 120 -180 180; do
            for dx in 0 -60 60 -120 120; do
                adb shell input tap $((SW / 2 + dx)) $((SH / 2 + dy))
                sleep 2
                adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" > /dev/null 2>&1
                if adb shell cat /sdcard/ui.xml | grep -q 'text="Mark found"\|text="Found"\|here"'; then return 0; fi
            done
        done
        return 1
    }
    opened=""
    open_a_pin && opened=1
    if [ -n "$opened" ]; then
        note "opened a pin's sheet"
        shot 03-item-sheet 4
        tap text "Mark found"
        shot 04-item-found 2
        # 1.16.0: the sheet dims the map but leaves it usable. Panning the map brightens it and makes the sheet small;
        # a swipe up makes it regular again; a swipe down makes it small, and a second one closes it.
        adb shell input swipe 300 700 700 760 400
        shot 04b-sheet-small 2
        adb shell input swipe 540 2250 540 1300 300
        shot 04c-sheet-regular 2
        adb shell input swipe 540 1500 540 2350 300
        shot 04d-sheet-swiped-small 2
        # adb's short swipes lose some of their movement, so this one is as long as a real thumb's.
        adb shell input swipe 540 2000 540 2390 400
        shot 04e-sheet-closed 2
        if adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" >/dev/null 2>&1 && adb shell cat /sdcard/ui.xml | grep -qE 'text="(Mark found|Found|Tick all|All done)"'; then
            note "MISSING: the sheet is still open after two swipes down; trying a longer one"
            adb shell input swipe 540 2000 540 2390 400; sleep 2
            shot 04f-sheet-longer-swipe 1
            adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" >/dev/null 2>&1
            if adb shell cat /sdcard/ui.xml | grep -qE 'text="(Mark found|Found|Tick all|All done)"'; then note "MISSING: still open"; back; else note "a longer swipe closed it"; fi
        else
            note "sheet: small, regular, small, closed"
        fi
    else
        note "MISSING: no pin opened near the centre"
    fi

    tap prefix "Showing "
    shot 05-filters 2
    # Section pills pick one section at a time (1.12.1): Collectible cards, then Exploration replaces it.
    tap text "Collectible cards"
    tap text "Exploration"
    shot 05a-filters-one-section 2
    # A short section keeps the sheet at full height. Stunts is off-screen on a narrow phone: scroll the chips first.
    adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" > /dev/null 2>&1
    adb pull /sdcard/ui.xml "$OUT/.ui.xml" > /dev/null 2>&1
    read -r cx cy <<< "$(python3 -I - "$OUT/.ui.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(0)
for n in root.iter("node"):
    if n.get("text") == "Exploration":
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds", "")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
    )"
    if [ -n "${cx:-}" ]; then adb shell input swipe "$cx" "$cy" 100 "$cy" 400; sleep 1; fi
    tap text "Stunts"
    shot 05a2-filters-short-section 2
    tap text "Stunts"
    # The sheet's search finds collections by their types too: "cars" lists Standout vehicles (1.10.0).
    tap prefix "Search collections"
    sleep 1
    adb shell input text "cars"
    shot 05b-filters-search-cars 2
    back
    back
}

# Suite games: the game picker, GTA V and GTA IV (fit and drag limits, a GTA IV pin), back to GTA VI.
suite_games() {
    # Taps around the middle of the map until a pin opens its sheet (or a chooser for pins on one spot).
    open_a_pin() {
        local dx dy
        for dy in 0 -60 60 -120 120 -180 180; do
            for dx in 0 -60 60 -120 120; do
                adb shell input tap $((SW / 2 + dx)) $((SH / 2 + dy))
                sleep 2
                adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" > /dev/null 2>&1
                if adb shell cat /sdcard/ui.xml | grep -q 'text="Mark found"\|text="Found"\|here"'; then return 0; fi
            done
        done
        return 1
    }

    # The map's tiles come over the network; give them time.
    sleep 8

    tap text "GTA VI"
    shot 06-game-picker 2
    tap text "Grand Theft Auto V"
    shot 07-map-gta5 12
    zoom_out_and_drag 07a-gta5
    tap text "GTA V"
    tap text "Grand Theft Auto IV"
    shot 08-map-gta4 10
    # Pins must open after changing game (the tap listener used to keep the first game's pins and find nothing).
    if open_a_pin; then
        note "opened a GTA IV pin after changing game"
        shot 08b-gta4-pin-sheet 3
        back
    else
        note "MISSING: no GTA IV pin opened after changing game"
    fi
    zoom_out_and_drag 08c-gta4
    tap text "GTA IV"
    tap text "Grand Theft Auto VI"
    sleep 4
}

# Suite search: the dock's search on the map, a car's sheet, the toast over a sheet, a thing at several spots.
suite_search() {
    sleep 6
    # Tapping away a "not responding" dialog at start-up can fall through onto a pin, whose sheet hides the dock: close
    # any open sheet first (back() brings the app to the front again if there was none and Back left it).
    adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" > /dev/null 2>&1
    if adb shell cat /sdcard/ui.xml | grep -q 'content-desc="Make the sheet smaller"'; then
        note "a sheet was open at the start; closing it"
        back 1
        back 1
    fi
    # The map has no search bar of its own any more: the dock's search button says "Search Leonida" there (1.10.0).
    tap desc "Search"
    shot 09a-map-search-hint 2
    adb shell input text "flamingo"
    shot 09-search 3
    # The search is a floating card over the map (1.9.0); its back arrow closes it.
    tap desc "Close search"

    # A car's sheet with its picture (GTABase's): search, open the result on the map.
    front
    tap desc "Search"
    sleep 2
    adb shell input text "Infernus"
    sleep 2
    tap prefix "'96 Pegassi Infernus"
    shot 09b-vehicle-sheet 8
    back 1

    # Finishing a category from an open sheet: the toast (and, with animations on, the confetti) shows above the sheet.
    front
    tap desc "Search"
    sleep 2
    adb shell input text "Akane"
    sleep 2
    # Matched by part of its name: the collectibles data (data branch) dropped the maker, "Declasse", on 2026-12-23,
    # and the app shows the downloaded name once it has it.
    tap contains "Cousin Carlo's Akane"
    sleep 3
    tap text "Mark found"
    shot 09d-toast-over-sheet 1
    sleep 5
    tap text "Found"
    back 1

    # A thing found at several spots (1.15.0): its sheet lists the other spots, the map rings and numbers them, and
    # Show all fits them on screen with a small sheet; Just this goes back to the one.
    front
    tap desc "Search"
    sleep 2
    adb shell input text "Dumpster"
    sleep 2
    tap prefix "Dumpster Lawyer"
    shot 09e-repeated-sheet 6
    # 1.18.0: the sheet opens down to "At N spots"; the list shows when it's pulled up or the header is tapped.
    tap desc "Show the list of spots"
    shot 09e2-list-shown 3
    # 1.17.0: the arrows beside Mark found step through the spots (the map hops there, its tile lit); only the list
    # scrolls, with its scrollbar.
    tap desc "Next spot"
    shot 09f-next-spot 3
    tap desc "Next spot"
    shot 09f2-next-spot-again 3
    adb shell input swipe 540 2250 540 1850 600
    shot 09f3-list-scrolled 2
    tap text "Show all"
    shot 09g-show-all 5
    tap text "Just this"
    shot 09h-just-this 5
    back 1
    shot 09i-map-before-tabs 2
}

# Suite collections: the Collections tab, its search, Standout vehicles, a celebration, an item from a list, GTABase's sections.
suite_collections() {
    front
    tap desc "Collections"
    shot 10-collections 3
    # The floating dock's search button opens the search card with the keyboard; on the tab it searches the whole game.
    tap desc "Search"
    sleep 1
    adb shell input text "gauntlet"
    sleep 2
    shot 10b-collections-search 2
    tap desc "Close search"
    # Categories are searchable too (1.10.0): "cars" lists the Cars type, which opens Standout vehicles' Cars page.
    tap desc "Search"
    sleep 1
    adb shell input text "cars"
    sleep 2
    shot 10c-category-search 2
    tap text "Cars"
    shot 10d-category-cars 3
    back
    back
    tap_scrolling text "Cocaine Flamingos"
    shot 11-collection 3
    back
    tap_scrolling text "Standout vehicles"
    shot 11b-standout-tiles 3
    # A kind's tile opens its type's page with that kind picked; Back returns to the tiles.
    tap text "Supercars"
    shot 11c-standout-cars-supercars 3
    # Ticking all of a kind finishes it: confetti and a toast. Then un-tick them again.
    tap desc "Tick them all"
    tap text "Tick all"
    shot 11c2-celebration 1
    sleep 5
    tap desc "Un-tick them all"
    tap text "Un-tick all"
    sleep 2
    # An item opens on the map with its sheet; Back closes the sheet and comes back to this page.
    # Only the start of the name: the site the data comes from rewords the rest ("Cheetah (1010 Murals reward)" became
    # "Cheetah 1010"), and the app downloads new data by itself.
    tap prefix "Andrew Node"
    shot 11c3-item-from-list 6
    # A recording of the swipes back, to see whether the page flashes as it goes (app-common 4ec5a95): back.mp4.
    adb shell screenrecord --time-limit 25 --bit-rate 6000000 /sdcard/back.mp4 &
    RECORDING=$!
    sleep 1
    # A swipe back that's let go at the edge again is cancelled: the map and its sheet must stay as they were (eb9a4e0).
    adb shell "input motionevent DOWN 2 1300; input motionevent MOVE 120 1300; input motionevent MOVE 260 1300; input motionevent MOVE 120 1300; input motionevent MOVE 2 1300; input motionevent UP 2 1300"
    shot 11c3b-map-after-cancelled-back 2
    # Each `input motionevent` is its own command, so the swipe's timing varies: say which way it went, and only press Back
    # when the map and its sheet are still there (otherwise the swipe already went back to the list).
    adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" > /dev/null 2>&1
    if adb shell cat /sdcard/ui.xml | grep -q 'text="Mark found"'; then
        note "Cancelled swipe back: the map and its sheet stayed"
        back 1
    else
        note "MISSING: the cancelled swipe back went back to the list instead (check whether the system or the app took it)"
    fi
    shot 11c4-back-to-list 3
    # A whole swipe back from the type's list (Cars) to its collection (Standout vehicles), slowly, then let the recording finish.
    adb shell input swipe 2 1300 800 1300 900
    sleep 3
    adb shell pkill -INT screenrecord > /dev/null 2>&1; wait "$RECORDING" 2> /dev/null; sleep 1
    adb pull /sdcard/back.mp4 "$OUT/back.mp4" > /dev/null 2>&1 || note "no recording of the swipes back"
    adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" > /dev/null 2>&1
    if adb shell cat /sdcard/ui.xml | grep -q "Andrew Node"; then note "MISSING: the swipe back didn't leave Cars; pressing Back"; back
    else note "Swipe back: left Cars for Standout vehicles"; fi
    tap_scrolling text "Helicopters"
    shot 11d-standout-helicopters 3
    back
    # The search searches the page first, then the whole game.
    tap desc "Search"
    sleep 1
    adb shell input text "volatus"
    sleep 2
    shot 11e-standout-search 2
    tap desc "Close search"
    # Let the card and the keyboard finish closing, or Back lands on them instead of the page.
    sleep 2
    back
    # GTABase's features (1.14.0): the Places section (last), random events counted once per event (Missions, above),
    # and the portal's steps in order (Exploration, further up).
    tap_scrolling text "Parking garages"
    shot 12b-places-parking-garages 3
    back
    tap_scrolling text "Random events" up
    shot 12c-random-events 3
    back
    tap_scrolling text "Vice City portal" up
    shot 12d-vice-city-portal 3
    back
    # A section opens the Collections tab scrolled to it.
    tap desc "Search"
    sleep 1
    adb shell input text "vehicles"
    sleep 2
    tap text "Vehicles"
    shot 10e-category-section 3
}

# Suite settings: Settings, light and dark maps, winter, Updates, About, Changelog, What's new.
suite_settings() {
    tap desc "Settings"
    shot 13-settings 2
    tap text "Map"
    shot 13b-map-settings 2
    back
    tap text "Your progress"
    shot 13c-your-progress 2
    back
    tap text "Look and feel"
    shot 13d-look 2
    tap text "Light"
    shot 14-look-light 2
    back
    shot 14b-settings-light 2
    # The map opens where it was left (1.15.0), not at the game's default view.
    tap desc "Map"
    shot 15-map-light 8
    tap desc "Settings"
    tap text "Look and feel"
    tap text "Dark"
    back
    tap desc "Map"
    shot 15b-map-dark 8
    # Winter theme (1.18.0): on by itself in December to February. Off, then the map without snow, then on again.
    tap desc "Settings"
    tap text "Look and feel"
    tap_scrolling text "Winter"
    shot 15c-winter-off 2
    back
    tap desc "Map"
    shot 15d-map-no-snow 4
    # A tap right after Back must not reach the page just left (app-common eb9a4e0, 1.22.2). Snow is off here, so the UI dump
    # can read the page. Slow animations make the leaving page stay on screen while the tap lands where its switch was.
    tap desc "Settings"
    tap text "Look and feel"
    read -r EXP_BEFORE EXP_X EXP_Y <<< "$(switch_at "Material expressive")"
    if [ -n "${EXP_X:-}" ]; then
        adb shell settings put global animator_duration_scale 5
        adb shell "input keyevent KEYCODE_BACK; sleep 0.3; input tap $EXP_X $EXP_Y"
        sleep 4
        adb shell settings put global animator_duration_scale 1
        shot 15g-tap-after-back 2
        # Wherever that tap went on the Settings page, come back to Look and feel and read the switch again.
        switch_at "Material expressive" > /dev/null || true
        adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" > /dev/null 2>&1
        if ! adb shell cat /sdcard/ui.xml | grep -q 'text="Material expressive"'; then
            adb shell cat /sdcard/ui.xml | grep -q 'text="Look and feel"' || back
            tap text "Look and feel"
        fi
        read -r EXP_AFTER _ _ <<< "$(switch_at "Material expressive")"
        if [ "$EXP_BEFORE" = "$EXP_AFTER" ]; then
            note "Tap after Back: the page just left didn't take it (Material expressive stayed $EXP_BEFORE)"
        else
            note "MISSING: a tap right after Back changed Material expressive on the page just left ($EXP_BEFORE -> $EXP_AFTER)"
            tap_scrolling text "Material expressive"
        fi
        back
    else
        note "MISSING: no Material expressive switch to try the tap after Back on"
        back
    fi
    # Settings → Back goes to the map tab: the map must be drawn at once (app-common eb9a4e0 no longer places a page once it
    # has faded out; the map is a MapLibre view).
    adb shell input keyevent KEYCODE_BACK
    shot 15h-map-after-back 1
    shot 15h2-map-after-back-4s 3
    # The same by the dock's Map tab, to compare: switching tabs makes the map view again, so its tiles take a moment either way.
    tap desc "Settings"
    tap desc "Map"
    shot 15i-map-by-tab 1
    shot 15i2-map-by-tab-4s 3
    tap desc "Settings"
    tap text "Look and feel"
    tap_scrolling text "Winter"
    shot 15e-winter-on 2
    back
    # Settings › Localization (app-common, 1.23.0): the date format changes the dates shown; back to the default after.
    tap desc "Settings"
    tap_scrolling text "Localization"
    shot 16-localization 2
    tap text "Date format"
    shot 16b-date-formats 2
    tap text "31 January, 2028"
    adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" > /dev/null 2>&1
    if adb shell cat /sdcard/ui.xml | grep -q 'text="31 January, 2028"'; then note "Localization: the date shows as 31 January, 2028"
    else note "MISSING: the date format didn't change the date shown"; fi
    shot 16c-date-changed 2
    tap text "Date format"
    tap text "2028-01-31"
    back
    # The backup in Google Drive (1.24.0): the Backup page's states, from the debug build's preview (the emulator has no Google account).
    for state in OLD MOVING NOWHERE DRIVE FULL NOT_ALLOWED; do
        adb shell am start -n "$PKG/.debug.DrivePreviewActivity" --es state "$state" > /dev/null 2>&1
        low=$(echo "$state" | tr 'A-Z_' 'a-z-')
        shot "17-drive-$low" 3
        if [ "$state" = DRIVE ]; then
            adb shell input swipe 540 1900 540 600 400
            shot "17-drive-$low-storage" 2
        fi
        adb shell input keyevent KEYCODE_BACK
        sleep 1
    done
    # The dock's snow button is gone (1.19.0): Settings → Look and feel → Winter is the switch.
    tap desc "Map"
    adb shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml || { sleep 1; uiautomator dump /sdcard/ui.xml; }" > /dev/null 2>&1
    adb shell cat /sdcard/ui.xml | grep -q 'content-desc="Snow o' && note "MISSING: the dock still has a snow button"
    shot 15f-dock-no-snow-button 2
    tap desc "Settings"
    tap_scrolling text "Updates"
    shot 17-updates 4
    back
    tap_scrolling text "About Waypoint"
    shot 18-about 3
    tap prefix "See all"
    shot 19-about-features 2
    back
    for i in 1 2; do adb shell input swipe 540 1800 540 700 300; done
    shot 20-about-credits 2
    tap_scrolling text "Changelog" up
    shot 21-changelog 3
    back
    for i in 1 2 3 4 5; do adb shell input swipe 540 1800 540 400 300; done
    shot 22-about-bottom 2
    # What's new after an update (1.19.0: short): pretend the last version seen was 1.17.2, then open the app again.
    adb shell am force-stop "$PKG"; sleep 1
    adb shell "run-as $PKG sed -i 's|name=\"last_seen_version\">[^<]*<|name=\"last_seen_version\">1.17.2<|' shared_prefs/waypoint.xml"
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
    shot 22b-whats-new-short 6
    tap text "All the notes"
    shot 22c-whats-new-all 3
    tap text "Just the gist"
    tap text "Got it"
    shot 22d-after-whats-new 2
    # Leaves the app on purpose (raw Back presses, not back(), which would bring it to the front again).
    adb shell input keyevent KEYCODE_BACK; sleep 2
    adb shell input keyevent KEYCODE_BACK; sleep 2
    shot 23-home-again 3
}

case "$SUITE" in
    map) suite_map ;;
    games) suite_games ;;
    search) suite_search ;;
    collections) suite_collections ;;
    settings) suite_settings ;;
    all) suite_map; suite_games; suite_search; suite_collections; suite_settings ;;
    *) note "Unknown suite: $SUITE"; exit 2 ;;
esac


kill "$REC" 2> /dev/null
sleep 3
adb pull /sdcard/run.mp4 "$OUT/run.mp4" > /dev/null 2>&1 || note "no screen recording"

adb logcat -d > "$OUT/logcat.txt"
note "haptics played: $(grep -o 'Haptics *: .*' "$OUT/logcat.txt" | sed 's/.*: //' | tr -d '\r' | sort | uniq -c | awk '{printf "%s x%s, ", $2, $1}')"
# What the daily collectibles check (pack/PackData) did: up to date, updated, or why it couldn't.
grep -E "PackData|DataWorker" "$OUT/logcat.txt" | tail -n 5 | sed 's/^/data check: /' | while read -r l; do note "$l"; done || true
grep -E "MapHop" "$OUT/logcat.txt" | tail -n 4 | sed 's/^/hop: /' | while read -r l; do note "$l"; done || true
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
