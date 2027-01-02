"""Checks real blocking on a virtual Android phone. Needs adb and a running emulator.

Usage: python3 emulator_check.py app-debug.apk screenshots-folder app-release.apk part

The parts are blocking, timing and screens. They don't depend on each other, so
they run side by side.

It can't check NFC, as virtual phones have none. A paired Ciúnas is put in place
by hand instead, and blocking is stopped with an emergency unblock. To check
timers and the like without waiting hours, saved times are put in place the same way.
"""

import datetime
import html
import json
import pathlib
import re
import subprocess
import sys
import time

APP = "com.formeofficial.ciunas.test"
CODE = "com.formeofficial.ciunas"
apk, shots, release = sys.argv[1], pathlib.Path(sys.argv[2]), sys.argv[3]
part = sys.argv[4]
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
    print(shell(f"dumpsys activity services {APP}")[:3000])
    print(shell(f"logcat -d -b events | grep -E 'am_(proc|kill|crash|schedule|create_service|destroy)' | grep {APP}")[-4000:])
    print(shell("logcat -d | grep -iE 'ciunas|BlockService|Background activity start'")[-4000:])
    sys.exit(f"FAILED: {what}. In front: {in_front()}\nOn screen: {words()}\n"
             + shell("logcat -d -b crash")[-5000:] + shell("logcat -d -t 300 '*:W'")[-3000:])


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


def box_of(pattern):
    found = re.search(pattern + r'[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', screen())
    return tuple(map(int, found.groups())) if found else None


def press(described, hold=100):
    """Touches something by its spoken name."""
    wait_for(f'"{described}" on screen', lambda: box_of(f'content-desc="{re.escape(described)}'))
    x1, y1, x2, y2 = box_of(f'content-desc="{re.escape(described)}')
    x, y = (x1 + x2) // 2, (y1 + y2) // 2
    shell(f"input swipe {x} {y} {x} {y} {hold}")


def scroll_to(label):
    for _ in range(8):
        if label in words():
            return
        shell("input swipe 540 1700 540 1100 400")
        time.sleep(0.8)
    see(label)


def see_part(text):
    wait_for(f'"{text}" on screen', lambda: any(text in w for w in words()))


def pref(name, value):
    if isinstance(value, bool):
        return f'<boolean name="{name}" value="{str(value).lower()}" />'
    if isinstance(value, (set, list)):
        return f'<set name="{name}">' + "".join(f"<string>{v}</string>" for v in value) + "</set>"
    if isinstance(value, str):
        return f'<string name="{name}">{html.escape(value)}</string>'
    kind = "int" if name.endswith(("Minutes", "Start", "End", "Used", "Left")) and name != "scheduleLastStart" else "long"
    return f'<{kind} name="{name}" value="{value}" />'


TAGS = '[{"id":"04A1B2C3D4E5F6","name":"Car"}]'


def saved(**values):
    """Closes Ciúnas, replaces everything it has saved, and opens it again."""
    shell("input keyevent KEYCODE_HOME")
    shell(f"am force-stop {APP}")
    everything = {"setupDone": True, "chosenApps": [target], "pairedTags": TAGS, **values}
    text = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
    text += "\n".join(pref(k, v) for k, v in everything.items()) + "\n</map>"
    subprocess.run(["adb", "shell", f"run-as {APP} sh -c 'mkdir -p shared_prefs; cat > shared_prefs/ciunas.xml'"],
                   input=text, text=True, check=True)
    open_app(APP)


def now():
    """The phone's own clock, in milliseconds."""
    return int(shell("date +%s")) * 1000


def phone_time():
    return datetime.datetime.strptime(shell("date '+%Y-%m-%d %H:%M:%S'").strip(), "%Y-%m-%d %H:%M:%S")


MINUTE = 60_000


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
# The phone's clock reads early afternoon, whatever time the check runs.
ahead = 13 - datetime.datetime.now(datetime.timezone.utc).hour
shell(f"su 0 cmd alarm set-timezone Etc/GMT{'-' if ahead >= 0 else '+'}{abs(ahead)}")
time.sleep(1)
print("Android", shell("getprop ro.build.version.release").strip())
adb("uninstall", APP)
if "Success" not in adb("install", apk):
    sys.exit("FAILED: the app did not install")

installed = shell("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER")
apps = re.findall(r"^\s+(\S+)/\S+$", installed, re.M)
target = next(a for a in apps if "deskclock" in a or a.endswith("contacts"))
other = next(a for a in apps if a != target and ("calendar" in a or "messaging" in a or "settings" in a))
print("Time on the phone", phone_time())
print("Blocks", target, "and leaves", other)

if part != "blocking":
    shell(f"appops set {APP} GET_USAGE_STATS allow; appops set {APP} SYSTEM_ALERT_WINDOW allow")


def blocking():
    """Setup, starting, blocking, ways round it, and an emergency unblock."""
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
    tap("Camera")
    tap("Done (1 chosen)")
    see("STEP 4 OF 6")
    time.sleep(1)
    shot("06a-pair")
    tap("I don't have it yet, set up later")
    time.sleep(1)
    shot("06b-later")
    tap("Continue")
    see("STEP 5 OF 6")
    time.sleep(1)
    shot("06c-slow-deleting")
    tap("Next")
    see("STEP 6 OF 6")
    tap("2 hours")
    time.sleep(1)
    shot("06d-reminder")
    tap("Not now")
    see("Pair your Ciúnas in Settings first.")
    ok("setup can be finished without a Ciúnas or reminders")

    # 2. Start from the phone, with a paired Ciúnas put in place.
    saved()
    see("Blocking is off")
    shot("07-home-off")
    tap("Settings")
    see("Your Ciúnas")
    shot("08-settings")
    tap("Your Ciúnas")
    see("Add another Ciúnas")
    shot("09-your-ciunas")
    shell("input keyevent KEYCODE_BACK")
    scroll_to("About Ciúnas")
    shot("08-settings-more")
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
    for gone in ("ACCESS_NETWORK_STATE", "datatransport"):
        assert gone not in wanted, f"{gone} should have been left out"


def timing():
    """What happens by itself: waits, timers, breaks, schedules and reminders."""
    # 7. Deleting an app during a block.
    def deleting():
        return in_front() == f"{APP}/{CODE}.DeletePauseActivity"


    def ask_to_delete():
        shell(f"am start -a android.intent.action.DELETE -d package:{APP}")


    saved(blockStartedAt=now() - 5 * MINUTE)
    see("Blocking is on")
    shell("input keyevent KEYCODE_HOME")
    wait_for("the Home screen", lambda: APP not in in_front())
    time.sleep(2)
    ask_to_delete()
    ok(f"deleting paused in {wait_for('the wait before deleting', deleting, 10):.1f}s")
    see("Give it a minute")
    time.sleep(1)
    shot("17-delete-wait")
    tap("Keep blocking")
    wait_for("the Home screen", lambda: APP not in in_front())
    ask_to_delete()
    wait_for("the wait before deleting, again", deleting, 10)
    time.sleep(40)
    assert "Let me delete" not in words(), "let them through too soon"
    wait_for("the way through", lambda: "Let me delete" in words(), 60)
    tap("Let me delete")
    wait_for("the Home screen", lambda: APP not in in_front())
    ask_to_delete()
    time.sleep(5)
    assert "ninstall" in in_front(), f"deleting was not allowed after the wait: {in_front()}"
    ok("after a minute's wait, deleting is allowed")
    shell("input keyevent KEYCODE_HOME")

    # 8. A timer, and a break.
    saved(blockStartedAt=now() - 65 * MINUTE, blockEndsAt=now() + 40_000, breakMinutes=15)
    see_part("Ends by itself at")
    shot("18-timer")
    shell("input keyevent KEYCODE_HOME")
    open_app(target)
    wait_for("the blocked screen before the timer ends", blocked_screen, 10)
    tap("Close")
    time.sleep(42)
    open_app(target)
    time.sleep(4)
    assert target in in_front(), f"still blocked after the timer: {in_front()}"
    ok("a timer ends the block by itself")
    open_app(APP)
    see("Blocking is off")
    tap("Activity")
    see("Won back this month")
    see("Stamp ready")
    time.sleep(1)
    shot("19-activity")
    ok("the hour counts towards today's stamp")

    saved(blockStartedAt=now() - 5 * MINUTE, breakMinutes=15)
    tap("15-minute break")
    see("On a break")
    time.sleep(1)
    shot("20-break")
    shell("input keyevent KEYCODE_HOME")
    open_app(target)
    time.sleep(4)
    assert target in in_front(), f"blocked during a break: {in_front()}"
    ok("apps open during a break")
    saved(blockStartedAt=now() - 5 * MINUTE, breakMinutes=15, breakEndsAt=now() + 25_000)
    see("On a break")
    open_app(target)
    time.sleep(2)
    assert target in in_front(), f"blocked before the break was over: {in_front()}"
    wait_for("blocking to come back after a break", blocked_screen, 45)
    ok("blocking comes back by itself after a break, over an app left open")

    # 9. A schedule, with Ciúnas closed.
    shell(f"appops set {APP} SCHEDULE_EXACT_ALARM allow")
    begins = phone_time() + datetime.timedelta(minutes=2)
    start = begins.hour * 60 + begins.minute
    saved(scheduleOn=True, scheduleStart=start, scheduleEnd=start + 30,
          scheduleDays=[str(d) for d in range(1, 8)], breakMinutes=0, scheduleVideoSeen=True)
    see("Blocking is off")
    shell("input keyevent KEYCODE_HOME")
    time.sleep(2)
    shell(f"am kill {APP}")
    time.sleep(1)
    assert not shell(f"pidof {APP}").strip(), "Ciúnas did not close"
    open_app(target)
    time.sleep(3)
    assert target in in_front(), "blocked before the schedule began"
    waited = wait_for("the schedule to start blocking", blocked_screen, 150)
    late = (phone_time() - begins.replace(second=0)).total_seconds()
    ok(f"a schedule starts by itself with Ciúnas closed, {late:.0f}s after its time")
    open_app(APP)
    see("Blocking is on")
    see_part("Ends by itself at")
    tap("Settings")
    scroll_to("Locked while a schedule is running")
    shot("21-schedule-running")
    ok("the schedule is locked while it runs")

    # 12. A reminder.
    shell(f"pm grant {APP} android.permission.POST_NOTIFICATIONS")
    saved(remindersOn=True, reminderMinutes=1, slowDeleting=True)
    see("Blocking is off")
    open_app(target)
    time.sleep(65)
    # What Android's alarm does, without waiting for it.
    wake = f"su 0 am broadcast -n {APP}/{CODE}.core.WakeReceiver -a {CODE}"

    def reminded():
        shell(f"{wake}.REMINDER")
        time.sleep(2)
        return "on your chosen apps today" in shell("dumpsys notification --noredact")

    # A slow virtual phone may take a while to open the app.
    wait_for("the reminder", reminded, 60)
    shell("cmd statusbar expand-notifications")
    time.sleep(2)
    shot("37-reminder")
    shell("cmd statusbar collapse")
    shell(f"{wake}.AGAIN --ei minutes 15")
    wait_for("remind me again", lambda: 'name="againMinutes" value="15"' in shell(f"run-as {APP} cat shared_prefs/ciunas.xml"))
    ok("reminds after the set time, and can be asked to remind again")


def screens():
    """Settings, Activity and stamps, then the Play Store version."""
    global APP
    # 10. Settings, and setting a schedule by hand.
    saved()
    tap("Settings")
    see("Slow down deleting")
    shot("22-settings")
    tap("Free unblocks")
    see("Turn off free unblocks?")
    tap("Turn off anyway")
    see("Off. You can still buy one")
    tap("Breaks")
    see("Break length")
    time.sleep(1)
    shot("23-breaks")
    tap("30 minutes")
    see("30 minutes each")
    scroll_to("Schedule")
    tap("Schedule")
    see("Got it")
    time.sleep(3)
    shot("24-schedule-video")
    tap("Got it")
    see("Turn on schedule")
    time.sleep(1)
    shot("25-schedule")
    tap("Start")
    see("OK")
    time.sleep(1)
    shot("26-time")
    tap("OK")
    tap("Turn on schedule")
    scroll_to("Times and days")
    shot("27-settings-more")
    ok("settings and the schedule can be changed")

    # With the free ones off, one has to be bought. Virtual phones have no Play Store to buy it from.
    tap("Home")
    tap("Start from phone")
    tap("Start blocking")
    see("Blocking is on")
    tap("Emergency unblock")
    see("No emergency unblocks left")
    see_part("Buying more is not available right now")
    time.sleep(1)
    shot("28-buy")
    tap("OK")
    ok("without a Play Store, buying says so and blocking stays on")

    # 11. Stamps: the last one on a card.
    today = phone_time().date()
    stamps = json.load(open(pathlib.Path(__file__).parents[2] / "Ciunas/Resources/stamps.json"))
    month = stamps["months"][str(today.month)]
    art = (month["stamps"] + stamps["core"])[:20]
    card = [{"day": f"{today:%Y-%m}-{d:02d}", "art": a, "tilt": (i * 5 % 13) - 6, "postmark": i % 2 == 0}
            for i, (d, a) in enumerate(zip([d for d in range(1, 29) if d != today.day], art[1:]))]
    day = 24 * 60 * MINUTE
    blocks = [[now() - n * day - (40 + n * 23 % 200) * MINUTE, now() - n * day] for n in range(27, 0, -1) if n % 6]
    blocks.append([now() - 75 * MINUTE, now() - 5 * MINUTE])
    full = dict(sessions=json.dumps(blocks), breakMinutes=15,
                stampCards=json.dumps([{"month": "2020-01", "stamps": card[:8]}, {"month": f"{today:%Y-%m}", "stamps": card}]))
    saved(**full)
    tap("Activity")
    see("Stamp ready")
    time.sleep(1)
    shot("29-stamps")
    press(f"Stamp, {int(card[0]['day'][-2:])} ")
    see("Tap the stamp to turn it over")
    time.sleep(2.5)
    shot("30-stamp-back")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1)
    if not box_of('content-desc="Today\'s stamp is ready'):
        shell("input swipe 540 1700 540 1000 400")
        time.sleep(1)
    press("Today's stamp is ready", hold=1200)
    see("Card complete!")
    time.sleep(1)
    shot("31-card-complete")
    scroll_to("Share my card")
    codes = json.load(open(pathlib.Path(__file__).parents[2] / "Ciunas/Resources/reward-codes.json"))
    if f"{today:%Y-%m}" in codes:
        assert codes[f"{today:%Y-%m}"][0] in words(), f"no discount code: {words()}"
    shot("32-code")
    tap("Share my card")
    wait_for("Android's share sheet", lambda: APP not in in_front() or "intentresolver" in in_front().lower() or "Chooser" in in_front())
    time.sleep(2)
    shot("33-share")
    subprocess.run(f"adb exec-out run-as {APP} cat cache/share/ciunas-card.png > {shots}/34-shared-card.png", shell=True)
    assert (shots / "34-shared-card.png").stat().st_size > 20_000, "the shared picture is empty"
    ok("holding stamps the day, a full card gives its code, and the card can be shared")
    shell("input keyevent KEYCODE_BACK; input keyevent KEYCODE_BACK")

    saved(**full)
    tap("Activity")
    scroll_to("Breakdown")
    tap("Breakdown")
    see("Last 4 weeks")
    shot("35-breakdown")
    shell(f"am start -n {APP}/{CODE}.WidgetPreviewActivity")
    time.sleep(2)
    shot("36-widget")
    see_part("stamps")
    ok("the widget draws")

    # 13. The Play Store version: smaller, and built a different way.
    adb("uninstall", APP)
    APP = CODE
    if "Success" not in adb("install", release):
        sys.exit("FAILED: the Play Store version did not install")
    shell(f"appops set {APP} GET_USAGE_STATS allow; appops set {APP} SYSTEM_ALERT_WINDOW allow")
    open_app(APP)
    see("Welcome to Ciúnas")
    time.sleep(1)
    shell(f"am force-stop {APP}")
    folder = f"/data/data/{APP}"
    owner = shell(f"su 0 stat -c %u {folder}").strip()
    text = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map>" + "".join(
        pref(k, v) for k, v in {"setupDone": True, "chosenApps": [target], "pairedTags": TAGS, **full}.items()) + "</map>"
    (shots / "saved.xml").write_text(text)
    adb("push", str(shots / "saved.xml"), "/data/local/tmp/saved.xml")
    shell(f"su 0 mkdir -p {folder}/shared_prefs; su 0 cp /data/local/tmp/saved.xml {folder}/shared_prefs/ciunas.xml; "
          f"su 0 chown -R {owner}:{owner} {folder}/shared_prefs; su 0 restorecon -R {folder}/shared_prefs")
    open_app(APP)
    see("Blocking is off")
    tap("Activity")
    see("Stamp ready")
    time.sleep(1)
    shot("38-release-stamps")
    press(f"Stamp, {int(card[0]['day'][-2:])} ")
    see("Tap the stamp to turn it over")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1)
    tap("Home")
    tap("Start from phone")
    tap("Start blocking")
    see("Blocking is on")
    shell("input keyevent KEYCODE_HOME")
    open_app(target)
    wait_for("the blocked screen in the Play Store version", lambda: in_front().startswith(APP) and in_front().endswith(".BlockedActivity"), 10)
    tap("Close")
    open_app(APP)
    for _ in range(3):
        tap("Emergency unblock")
        tap("Unblock now")
        see("Blocking is off")
        tap("Start from phone")
        tap("Start blocking")
        see("Blocking is on")
    tap("Emergency unblock")
    see_part("Buying more is not available right now")
    ok("the Play Store version works too")


def store():
    """Clean pictures for the Play Store listing."""
    # Late in the month, so the numbers look like someone has been using it.
    shell("settings put global auto_time 0")
    shell(f"su 0 date {phone_time():%m}241348{phone_time():%Y}.00")
    time.sleep(3)
    shell("settings put global sysui_demo_allowed 1")
    demo = "am broadcast -a com.android.systemui.demo -e command"
    shell(f"{demo} enter; {demo} clock -e hhmm 1348; {demo} notifications -e visible false; "
          f"{demo} battery -e level 100 -e plugged false; {demo} network -e wifi show -e level 4 -e mobile hide")
    installed = shell("pm list packages")
    apps = [target] + [a for a in ("com.google.android.youtube", "com.android.chrome", "com.google.android.apps.photos")
                       if f"package:{a}\n" in installed]
    day = 24 * 60 * MINUTE
    blocks = [[now() - n * day - (70 + n * 37 % 160) * MINUTE, now() - n * day] for n in range(27, 0, -1) if n % 6]
    today = phone_time().date()
    stamps = json.load(open(pathlib.Path(__file__).parents[2] / "Ciunas/Resources/stamps.json"))
    card = [{"day": f"{today:%Y-%m}-{d:02d}", "art": a, "tilt": (i * 5 % 13) - 6, "postmark": i % 2 == 0}
            for i, (d, a) in enumerate(zip([d for d in range(1, 24) if d % 2], stamps["months"][str(today.month)]["stamps"]))]
    nice = dict(chosenApps=apps, sessions=json.dumps(blocks), breakMinutes=15, scheduleVideoSeen=True,
                scheduleOn=True, stampCards=json.dumps([{"month": f"{today:%Y-%m}", "stamps": card}]))

    def page(name):
        time.sleep(2)
        shot(f"store-{name}")

    shell(f"appops set {APP} SCHEDULE_EXACT_ALARM allow")
    saved(**nice)
    see("Blocking is off")
    page("home")
    tap("Activity")
    see("Won back this month")
    page("activity")
    scroll_to("Breakdown")
    tap("Breakdown")
    page("breakdown")
    saved(**nice)
    see("Blocking is off")
    time.sleep(3)
    tap("Settings")
    see("Slow down deleting")
    page("settings")
    scroll_to("Times and days")
    tap("Times and days")
    page("schedule")
    saved(**nice, blockStartedAt=now() - 95 * MINUTE)
    see("Blocking is on")
    page("blocking")
    shell("input keyevent KEYCODE_HOME")
    open_app(target)
    wait_for("the blocked screen", blocked_screen, 10)
    page("blocked")


def stays_blocked(seconds=12):
    """Seconds until the Ciúnas screen is up and stays up, or None if it never does."""
    start, since, asked = time.time(), None, False
    while time.time() - start < (30 if asked else seconds):
        if blocked_screen():
            since = since or time.time()
            if time.time() - since > 1.5:
                return since - start
        else:
            since = None
            if "GrantPermissionsActivity" in in_front() and time.time() - start > 3:
                # An old permission question, left open in front of the app. Answer it, and
                # allow time for that: the app behind it must then be covered.
                asked = True
                box = box_of(r'resource-id="[^"]*permission_deny[^"]*"')
                if box:
                    shell(f"input tap {(box[0] + box[2]) // 2} {(box[1] + box[3]) // 2}")
        time.sleep(0.1)
    return None


def installed_apps():
    installed = shell("pm list packages")
    return [target] + [a for a in ("com.google.android.youtube", "com.android.chrome", "com.google.android.apps.photos",
                                   "com.google.android.calendar", "com.google.android.deskclock", "com.android.deskclock")
                       if f"package:{a}\n" in installed]


def try_opening(app, how, results):
    shell("input keyevent KEYCODE_HOME")
    time.sleep(1.5)
    if how == "cold":
        shell(f"am force-stop {app}")
    elif how == "first time":
        shell(f"pm clear {app}")
    open_app(app)
    took = stays_blocked()
    if took is None and in_front().split("/")[0] not in (app, "com.google.android.permissioncontroller", "com.android.permissioncontroller"):
        # The app closed itself, or sent the user to another app, such as Google sign-in.
        print("Not open:", app, how, "in front:", in_front())
        results.append(0)
        return
    results.append(took)
    if took is not None:
        return
    print("MISSED", app, how, "in front:", in_front(), "phone time:", phone_time())
    print("\n".join("    " + e.strip()[:170] for e in shell("dumpsys usagestats | grep -E 'type=ACTIVITY_(RES|PAU)' | tail -6").split("\n")))
    print(shell("logcat -d | grep -E 'START u0|UsageStats|Background activity' | tail -12"))


def report(results):
    times = [r for r in results if r is not None]
    print(f"Opened {len(results)} times, slowest {max(times, default=0):.1f}s, missed {results.count(None)}")
    assert None not in results, "a blocked app stayed open"


def soak():
    """Opens blocked apps over and over, cold and warm, to catch a miss that only happens now and then."""
    apps, results = installed_apps(), []
    saved(chosenApps=apps, blockStartedAt=now() - 5 * MINUTE)
    see("Blocking is on")
    started = time.time()
    while time.time() - started < 360:
        n = len(results)
        try_opening(apps[n % len(apps)], ("cold", "warm", "first time")[n // len(apps) % 3], results)
    report(results)
    ok("every blocked app was covered, every time")


def clock():
    """Changing the phone's clock must not let a blocked app through."""
    apps, results = installed_apps(), []
    shell("settings put global auto_time 0")
    saved(chosenApps=apps, blockStartedAt=now() - 5 * MINUTE)
    see("Blocking is on")
    try_opening(apps[0], "cold", results)
    for name, change in (("20 days on", 20 * 24 * 60), ("3 hours back", -180), ("10 minutes on", 10), ("2 minutes back", -2)):
        before = phone_time()
        shell(f"su 0 date {before + datetime.timedelta(minutes=change):%m%d%H%M%Y.%S}")
        print("Clock", name, before, "->", phone_time())
        for app in apps[:4]:
            try_opening(app, "cold", results)
        shell("input keyevent KEYCODE_HOME")
        time.sleep(1.5)
        open_app("com.android.settings")
        time.sleep(5)
        assert in_front().startswith("com.android.settings"), f"Settings was covered: {in_front()}"
    # And again when the block starts after the clock was changed, forwards or a long way back.
    for days in (0, -40):
        shell(f"su 0 date {phone_time() + datetime.timedelta(days=days):%m%d%H%M%Y.%S}")
        saved(chosenApps=apps, blockStartedAt=now() - 5 * MINUTE)
        see("Blocking is on")
        print("Block started", days, "days", phone_time())
        for app in apps[:4]:
            try_opening(app, "cold", results)
    report(results)
    ok("blocking holds when the clock is changed")


{"blocking": blocking, "timing": timing, "screens": screens, "store": store, "soak": soak, "clock": clock}[part]()
crashes = shell("logcat -d -b crash")
assert CODE not in crashes, crashes
print("ALL PASSED")
