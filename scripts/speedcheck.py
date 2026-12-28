#!/usr/bin/env python3
"""
Is this build slower than the last release? Run it before every release:

    ./gradlew :app:assembleRelease -PlocalSign
    scripts/speedcheck.py

Installs both in turns on a running emulator, so a busy computer slows both.
Exits with 1 when the new build is clearly slower or takes more memory.
Emulators only: it removes Aerial, with its settings, before each turn.
"""
import argparse
import re
import statistics
import subprocess
import sys
import time
import urllib.request
from pathlib import Path

PKG = "nl.julian.aerial"
ROOT = Path(__file__).resolve().parent.parent
BUILD = ROOT / "app/build/outputs/apk/release"
LATEST = "https://github.com/Gulianrdgd/aerial-tv-launcher/releases/latest/download"
STARTS = 4
WALKS = 2
# What is measured: its unit, and how much more counts as slower: this part of the old value, and at least
# this much. A build compared with itself stays within 1%.
METRICS = {
    "Start": ("ms", 0.10, 20),
    "Processor time to start": ("ms", 0.10, 40),
    "Processor time to move around": ("ms", 0.10, 60),
    "Slow frames take (90th percentile)": ("ms", 0.20, 4),
    "Memory": ("MB", 0.10, 5),
}


def adb(*args):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, check=True, timeout=60).stdout


def shell(command):
    return adb("shell", command)


def cpu_ms():
    """Processor time Aerial has used since it started, all threads together."""
    fields = shell(f"cat /proc/$(pidof {PKG})/stat").rsplit(")", 1)[1].split()
    return (int(fields[11]) + int(fields[12])) * 10


def screen():
    """What is on screen, as Android's XML; empty while something moves."""
    return shell("uiautomator dump /sdcard/speedcheck.xml >/dev/null; cat /sdcard/speedcheck.xml 2>/dev/null; rm -f /sdcard/speedcheck.xml")


def close():
    """Stops Aerial. With another app in front, or Android brings its Home app straight back."""
    shell(f"am start -a android.settings.SETTINGS; sleep 2; am force-stop {PKG}; sleep 1")


def install(apk, profile):
    # Removed while on screen, Android's clean-up seconds later kills the next build as it starts.
    close()
    subprocess.run(["adb", "-s", serial, "uninstall", PKG], capture_output=True)
    adb("install-multiple", str(apk), str(profile))
    # The first start fills the caches, and opens the setup wizard.
    shell(f"am start -n {PKG}/.MainActivity")
    time.sleep(6)
    for _ in range(12):
        shown = screen()
        if not shown:
            time.sleep(1)
            continue
        if "Welcome to Aerial" not in shown and "Quick settings" in shown:
            return
        # To Skip, left of the focused Start; the very first press only wakes the focus up.
        focused = re.search(r'text="([^"]+)"', shown.rsplit('focused="true"', 1)[-1])
        shell(f"input keyevent {'DPAD_CENTER' if focused and focused[1] == 'Skip' else 'DPAD_LEFT'}; sleep 2")
    sys.exit("The setup wizard didn't close, or the home screen didn't open.")


def start():
    """Starts Aerial from nothing: how long until its first picture, or None if Android was quicker to start it."""
    close()
    if shell(f"pidof {PKG} || true").strip():
        return None
    # Not "am start -W", which sometimes never returns.
    shell(f"logcat -c; am start -n {PKG}/.MainActivity")
    for _ in range(20):
        time.sleep(0.5)
        shown = re.search(rf"Displayed {PKG}/\S+ .*?\+(?:(\d+)s)?(\d+)ms", shell("logcat -d -s ActivityTaskManager:I"))
        if shown:
            return int(shown[1] or 0) * 1000 + int(shown[2])
    return None


def turn(apk, profile):
    """One turn of a build: what it measured, by metric."""
    install(apk, profile)
    found = {name: [] for name in METRICS}
    for _ in range(STARTS):
        ms = start()
        if ms:
            found["Start"].append(ms)
            time.sleep(3)
            found["Processor time to start"].append(cpu_ms())
    if len(found["Start"]) < STARTS // 2:
        sys.exit("Aerial's starts couldn't be measured: is anything else using the emulator?")
    time.sleep(4)
    for i in range(WALKS + 1):
        shell(f"dumpsys gfxinfo {PKG} reset")
        before = cpu_ms()
        # The walk most people do: along the dock, down through the sections and back up.
        for key, times in ("DPAD_RIGHT", 2), ("DPAD_DOWN", 5), ("DPAD_UP", 5), ("DPAD_LEFT", 2):
            shell(f"for i in $(seq {times}); do input keyevent {key}; sleep 0.3; done")
        time.sleep(1)
        used = cpu_ms() - before
        frames = shell(f"dumpsys gfxinfo {PKG}")
        # The first walk still has the end of the start in it.
        if i > 0:
            found["Processor time to move around"].append(used)
            found["Slow frames take (90th percentile)"].append(int(re.search(r"90th percentile: (\d+)ms", frames)[1]))
    found["Memory"].append(int(re.search(r"TOTAL PSS:\s+(\d+)", shell(f"dumpsys meminfo {PKG}"))[1]) / 1024)
    return found


parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
parser.add_argument("--serial", default="emulator-5554", help="the emulator, as in adb devices")
parser.add_argument("--old", type=Path, help="folder with an older app-release.apk and .dm, instead of the last release")
parser.add_argument("--turns", type=int, default=2, help="turns for each build")
args = parser.parse_args()
serial = args.serial
if shell("getprop ro.boot.qemu").strip() != "1":
    sys.exit(f"{serial} isn't an emulator. This removes Aerial and its settings, so not on a real TV.")

new = (BUILD / "app-release.apk", BUILD / "baselineProfiles/0/app-release.dm")
if not new[0].exists():
    sys.exit("Build it first: ./gradlew :app:assembleRelease -PlocalSign")
if args.old:
    old = (args.old / "app-release.apk", args.old / "app-release.dm")
else:
    folder = ROOT / "build/speedcheck"
    folder.mkdir(parents=True, exist_ok=True)
    old = (folder / "app-release.apk", folder / "app-release.dm")
    urllib.request.urlretrieve(f"{LATEST}/aerial.apk", old[0])
    urllib.request.urlretrieve(f"{LATEST}/aerial-api31.dm", old[1])

results = {"old": [], "new": []}
for i in range(args.turns):
    # Old first, then new first: whatever changes over time hits both.
    for name in ("old", "new") if i % 2 == 0 else ("new", "old"):
        print(f"Measuring the {name} build, turn {i + 1} of {args.turns}", flush=True)
        results[name].append(turn(*(old if name == "old" else new)))

slower = False
print(f"\n{'':36}{'old':>8}{'new':>8}")
for metric, (unit, part, least) in METRICS.items():
    a, b = (statistics.median(x for t in results[n] for x in t[metric]) for n in ("old", "new"))
    worse = b - a > max(a * part, least)
    slower |= worse
    print(f"{metric:36}{a:8.0f}{b:8.0f} {unit}  {(b - a) / a:+.0%}{'  SLOWER' if worse else ''}")
print("\nSlower than the last release: find out why before releasing." if slower else "\nNot slower than the last release.")
sys.exit(slower)
