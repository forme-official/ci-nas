"""Checks real blocking on a virtual Android phone. Needs adb and a running emulator.

Usage: python3 emulator_check.py app-debug.apk screenshots-folder

It can't check NFC, as virtual phones have none. A paired Ciúnas is put in place
by hand instead, and blocking is stopped with an emergency unblock.
"""

import html
import pathlib
import re
import subprocess
import sys
import time

APP = "com.formeofficial.ciunas.test"
CODE = "com.formeofficial.ciunas"
apk, shots = sys.argv[1], pathlib.Path(sys.argv[2])
shots.mkdir(parents=True, exist_ok=True)


def adb(*args, text=True):
    return subprocess.run(["adb", *args], capture_output=True, text=text, timeout=180).stdout


def shell(command):
    return adb("shell", command)


def shot(name):
    (shots / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", text=False))


def in_front():
    """The screen Android says is open, such as "com.app/.Main"."""
    found = re.search(r"(?:topResumedActivity|mResumedActivity|ResumedActivity).*?u0 (\S+?/\S+)", shell("dumpsys activity activities"))
    return found.group(1).rstrip("}") if found else ""


def wait_for(what, test, seconds=15):
    start = time.time()
    while time.time() - start < seconds:
        if test():
            return time.time() - start
        time.sleep(0.1)
    shot("failed")
    sys.exit(f"FAILED: {what}. In front: {in_front()}\nOn screen: {words()}\n"
             + shell("logcat -d -t 300 '*:W'")[-6000:])


def screen():
    shell("uiautomator dump /sdcard/ui.xml")
    return html.unescape(shell("cat /sdcard/ui.xml"))


def words():
    return [w for w in re.findall(r'text="([^"]*)"', screen()) if w]


def tap(label):
    def find():
        global spot
        spot = re.search(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(label), screen())
        return spot
    wait_for(f'"{label}" on screen', find)
    x1, y1, x2, y2 = map(int, spot.groups())
    shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")


def see(label):
    wait_for(f'"{label}" on screen', lambda: label in words())


def open_app(package):
    shell(f"monkey -p {package} -c android.intent.category.LAUNCHER 1")


def blocked_screen():
    return in_front() == f"{APP}/{CODE}.BlockedActivity"


def ok(text):
    print("ok  ", text, flush=True)


def ready():
    wait_for("the phone to start", lambda: shell("getprop sys.boot_completed").strip() == "1", 240)
    time.sleep(8)
    shell("input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard; input keyevent KEYCODE_HOME")
    time.sleep(2)


ready()
print("Android", shell("getprop ro.build.version.release").strip())
adb("uninstall", APP)
if "Success" not in adb("install", apk):
    sys.exit("FAILED: the app did not install")

installed = shell("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER")
apps = re.findall(r"^\s+(\S+)/\S+$", installed, re.M)
target = next(a for a in apps if "deskclock" in a or a.endswith("contacts"))
other = next(a for a in apps if a != target and ("calendar" in a or "messaging" in a or "settings" in a))
print("Blocks", target, "and leaves", other)

# 1. Setup, as a new user sees it.
open_app(APP)
see("Welcome to Ciúnas")
shot("01-welcome")
tap("Get started")
see("Allow usage access")
shot("02-usage-access")
tap("Allow usage access")
wait_for("Android's usage access page", lambda: any("usage" in w.lower() for w in words()) and "settings" in in_front().lower())
time.sleep(2)
shot("03-android-usage-access")
shell(f"appops set {APP} GET_USAGE_STATS allow")
open_app(APP)
see("Allow display over apps")
ok("setup moves on after usage access")
shot("04-cover-apps")
shell(f"appops set {APP} SYSTEM_ALERT_WINDOW allow")
shell("input keyevent KEYCODE_HOME")
open_app(APP)
see("Choose apps to block")
ok("setup moves on after display over apps")
shot("05-choose-apps")
tap("Choose apps")
see("Done")
time.sleep(3)
shot("06-app-list")
listed = words()
assert "Settings" not in listed and "Ciúnas" not in listed, f"should not be offered: {listed}"
ok("Settings and Ciúnas are not in the list")
shell("input keyevent KEYCODE_BACK")
see("Choose apps")

# 2. Start from the phone, with a paired Ciúnas put in place.
shell(f"am force-stop {APP}")
prefs = f"""<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
<boolean name="setupDone" value="true" />
<set name="chosenApps"><string>{target}</string></set>
<string name="pairedTags">[{{&quot;id&quot;:&quot;04A1B2C3D4E5F6&quot;,&quot;name&quot;:&quot;Car&quot;}}]</string>
</map>"""
subprocess.run(["adb", "shell", f"run-as {APP} sh -c 'mkdir -p shared_prefs; cat > shared_prefs/ciunas.xml'"],
               input=prefs, text=True, check=True)
open_app(APP)
see("Blocking is off")
shot("07-home-off")
tap("Settings")
see("Your Ciúnas")
shot("08-settings")
tap("Your Ciúnas")
see("Add another Ciúnas")
shot("09-your-ciunas")
shell("input keyevent KEYCODE_BACK")
tap("About Ciúnas")
see("Privacy")
shot("10-about")
shell("input keyevent KEYCODE_BACK")
tap("Home")
tap("Start from phone")
see("Start blocking now?")
time.sleep(1)
shot("11-start")
tap("Start blocking")
see("Blocking is on")
time.sleep(1)
shot("12-home-on")
ok("blocking starts")

# 3. Does it block?
shell("input keyevent KEYCODE_HOME")
for turn in range(5):
    open_app(target)
    ok(f"blocked app covered in {wait_for('the blocked screen', blocked_screen, 10):.1f}s")
    see("Tap your Ciúnas to unlock.")
    if turn == 0:
        time.sleep(1)
        shot("13-blocked")
    if turn % 2:
        shell("input keyevent KEYCODE_BACK")
    else:
        tap("Close")
    wait_for("the Home screen", lambda: APP not in in_front() and target not in in_front())
    time.sleep(1.5)
    assert not blocked_screen(), "the blocked screen came back over the Home screen"
ok("Close and Back both go to the Home screen, and it stays there")

open_app(other)
time.sleep(4)
assert other in in_front(), f"another app was covered: {in_front()}"
ok("other apps still open")

# 4. Ways round it.
shell("input keyevent KEYCODE_HOME")
pid = shell(f"pidof {APP}").strip()
shell(f"su 0 kill -9 {pid}")
wait_for("Ciúnas to be killed", lambda: shell(f"pidof {APP}").strip() != pid)
back = wait_for("Ciúnas to come back after being killed",
                lambda: shell(f"pidof {APP}").strip() not in ("", pid), 60)
open_app(target)
wait_for("the blocked screen after Ciúnas was killed", blocked_screen, 10)
ok(f"killed, Ciúnas comes back by itself in {back:.0f}s and still blocks")
shell("input keyevent KEYCODE_HOME; input keyevent KEYCODE_SLEEP")
time.sleep(4)
shell("input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard")
time.sleep(1)
open_app(target)
wait_for("the blocked screen after sleep", blocked_screen, 10)
ok("still blocks after the screen was off")

shell("input keyevent KEYCODE_HOME")
adb("reboot")
time.sleep(20)
adb("wait-for-device")
ready()
wait_for("the service after a restart", lambda: "BlockService" in shell(f"dumpsys activity services {APP}"), 90)
ok("carries on by itself after the phone restarts")
time.sleep(5)
assert not blocked_screen(), "covered the Home screen after a restart"
open_app(target)
wait_for("the blocked screen after a restart", blocked_screen, 20)
ok("still blocks after a restart")
shell("input keyevent KEYCODE_HOME")

open_app(APP)
see("Blocking is on")
tap("Settings")
see("Locked while blocking")
tap("Apps to block")
see("Locked while blocking is on.")
shot("14-settings-locked")
tap("OK")
ok("apps and Ciúnas are locked while blocking")
tap("Home")

# 5. A permission switched off is not hidden from the user.
shell(f"appops set {APP} GET_USAGE_STATS ignore")
shell("input keyevent KEYCODE_HOME")
open_app(APP)
see("Your apps are not being blocked")
shot("15-not-working")
shell(f"appops set {APP} GET_USAGE_STATS allow")
shell("input keyevent KEYCODE_HOME")
open_app(APP)
wait_for("the warning to go", lambda: "Your apps are not being blocked" not in words())
ok("warns if its permission is switched off")

# 6. Emergency unblock.
tap("Emergency unblock")
see("Unblock without your Ciúnas?")
time.sleep(1)
shot("16-emergency")
tap("Keep blocking")
see("Blocking is on")
tap("Emergency unblock")
tap("Unblock now")
see("Blocking is off")
open_app(target)
time.sleep(5)
assert target in in_front(), f"still blocked after an unblock: {in_front()}"
wait_for("the service to stop", lambda: "ServiceRecord" not in shell(f"dumpsys activity services {APP}"))
ok("emergency unblock opens the apps, and the checking stops")

wanted = shell(f"dumpsys package {APP}")
assert "android.permission.INTERNET" not in wanted, "the app can reach the internet"
ok("no internet permission")
crashes = shell("logcat -d -b crash")
assert CODE not in crashes, crashes
print("ALL PASSED")
