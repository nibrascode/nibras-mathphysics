#!/usr/bin/env python3
"""Captures store screenshots per locale on a running emulator (adb + uiautomator, no app changes)."""
import glob, os, re, subprocess, sys, time, xml.etree.ElementTree as ET

PKG = "com.nibrascode.mathphysics.debug"
OUT = "store-screenshots"
LANGS = {"en": "values", "az": "values-az", "ar": "values-ar", "tr": "values-tr", "ru": "values-ru", "fr": "values-fr",
         "de": "values-de", "es": "values-es", "pt": "values-pt", "id": "values-in", "ur": "values-ur"}
RES = "app/src/main/res"

def sh(*a, check=True):
    return subprocess.run(["adb", *a], check=check, capture_output=True, text=True).stdout

def strings(folder):
    def load(f):
        d = {}
        for e in ET.parse(f"{RES}/{f}/strings.xml").getroot().iter("string"):
            d[e.get("name")] = (e.text or "").replace("\\'", "'").replace('\\"', '"')
        return d
    base = load("values"); base.update(load(folder)); return base

def dump():
    for _ in range(5):
        sh("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
        x = sh("exec-out", "cat", "/sdcard/ui.xml", check=False)
        if "<hierarchy" in x:
            return ET.fromstring(x[x.index("<?xml"):] if "<?xml" in x else x)
        time.sleep(1)
    raise RuntimeError("uiautomator dump failed")

def center(n):
    a, b, c, d = map(int, re.findall(r"\d+", n.get("bounds")))
    return (a + c) // 2, (b + d) // 2, b

def find(text, exact=True, lowest=False):
    root = dump()
    best = None
    for n in root.iter("node"):
        t = n.get("text") or n.get("content-desc") or ""
        if (t == text) if exact else (text in t):
            x, y, top = center(n)
            if 150 < y < 2350 and (best is None or (y > best[1] if lowest else y < best[1])):
                best = (x, y)
    return best

def tap_text(text, scroll=0, exact=True, lowest=False):
    for i in range(scroll + 1):
        p = find(text, exact, lowest)
        if p:
            sh("shell", "input", "tap", str(p[0]), str(p[1])); time.sleep(1.5); return True
        sh("shell", "input", "swipe", "540", "1800", "540", "900", "400"); time.sleep(1)
    print(f"  !! not found: {text}"); return False

def nav(label):
    # bottom bar labels sit near the bottom of the screen
    root = dump()
    for n in root.iter("node"):
        if (n.get("text") or "") == label:
            x, y, _ = center(n)
            if y > 1900:
                sh("shell", "input", "tap", str(x), str(y)); time.sleep(1.5); return True
    print(f"  !! nav not found: {label}"); return False

def shot(lang, name):
    os.makedirs(f"{OUT}/{lang}", exist_ok=True)
    time.sleep(1.2)
    with open(f"{OUT}/{lang}/{name}.png", "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], check=True, capture_output=True).stdout)
    print(f"  {lang}/{name}.png")

def back(n=1):
    for _ in range(n):
        sh("shell", "input", "keyevent", "4"); time.sleep(1)

def main():
    apk = "app/build/outputs/apk/debug/app-universal-debug.apk"
    if not os.path.exists(apk):
        apk = [p for p in glob.glob("app/build/outputs/apk/debug/*.apk") if "x86_64" in p or "universal" in p][0]
    sh("install", "-r", "-g", apk)
    sh("shell", "settings", "put", "global", "sysui_demo_allowed", "1")
    for cmd in (["enter"], ["clock", "-e", "hhmm", "1000"], ["battery", "-e", "level", "100", "-e", "plugged", "false"],
                ["network", "-e", "wifi", "show", "-e", "level", "4"], ["notifications", "-e", "visible", "false"]):
        sh("shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", *cmd, check=False)
    only = sys.argv[1:] or list(LANGS)
    for lang in only:
        s = strings(LANGS[lang])
        print(lang)
        sh("shell", "am", "force-stop", PKG); sh("shell", "pm", "clear", PKG, check=False)
        sh("shell", "cmd", "locale", "set-app-locales", PKG, "--locales", lang)
        sh("shell", "am", "start", "-W", "-n", f"{PKG}/com.nibrascode.mathphysics.MainActivity"); time.sleep(4)
        for k in ["1", "2", "×", "7", "+", "9", "÷", "3", "="]:
            tap_text(k, lowest=True)
        shot(lang, "01_calculator")
        nav(s["nav_math"]); shot(lang, "02_math_tools")
        tap_text(s["td_title"]); tap_text(s["td_solids"]); shot(lang, "03_3d_solids")
        back(2)
        nav(s["nav_graph"]); shot(lang, "04_graph")
        nav(s["nav_physics"]); tap_text(s["topic_PROJECTILE"], scroll=4); tap_text(s["f_proj_range"]); shot(lang, "05_formula_solver")
        # Fresh start so the Physics list is scrolled to the top (the per-app locale persists).
        sh("shell", "am", "force-stop", PKG)
        sh("shell", "am", "start", "-W", "-n", f"{PKG}/com.nibrascode.mathphysics.MainActivity"); time.sleep(4)
        nav(s["nav_physics"]); tap_text(s["sim_title"]); tap_text(s["sim_projectile"]); time.sleep(3); shot(lang, "06_simulation")
    print(len(glob.glob(f"{OUT}/*/*.png")), "screenshots")

main()
