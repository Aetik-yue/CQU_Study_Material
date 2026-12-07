# -*- coding: utf-8 -*-
import ctypes
import os
import subprocess
import time
from ctypes import wintypes

from PIL import ImageGrab

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)
APP = os.path.join(ROOT, "rbac-cli")
OUT = os.path.join(BASE, "figs", "live")
os.makedirs(OUT, exist_ok=True)
u = ctypes.WinDLL("user32", use_last_error=True)
CB = ctypes.WINFUNCTYPE(wintypes.BOOL, wintypes.HWND, wintypes.LPARAM)


def find(keyword, timeout=30):
    end = time.time() + timeout
    while time.time() < end:
        found = []

        def cb(h, l):
            n = u.GetWindowTextLengthW(h)
            if n:
                b = ctypes.create_unicode_buffer(n + 1)
                u.GetWindowTextW(h, b, n + 1)
                if keyword.lower() in b.value.lower() and u.IsWindowVisible(h):
                    found.append((h, b.value))
            return True

        u.EnumWindows(CB(cb), 0)
        if found:
            return found[0]
        time.sleep(0.4)
    return None, None


def ps_send(text):
    script = r'''
$ws = New-Object -ComObject WScript.Shell
$ok = $ws.AppActivate('RBAC Permission Management System')
Start-Sleep -Milliseconds 500
''' + text
    subprocess.run(["powershell", "-NoProfile", "-Command", script], check=False,
                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


def shot(h, name):
    r = wintypes.RECT(); u.GetWindowRect(h, ctypes.byref(r))
    ImageGrab.grab(bbox=(r.left, r.top, r.right, r.bottom)).save(os.path.join(OUT, name + ".png"))
    print("shot", name, (r.left, r.top, r.right, r.bottom))


def main():
    p = subprocess.Popen(["cmd", "/c", "run.bat"], cwd=APP, creationflags=subprocess.CREATE_NEW_CONSOLE)
    h, title = find("RBAC Permission Management System")
    if not h:
        p.kill(); return
    u.ShowWindow(h, 9)
    time.sleep(3)
    shot(h, "p6_login")
    ps_send("$ws.SendKeys('admin'); $ws.SendKeys('{ENTER}'); Start-Sleep -Milliseconds 700;\n"
            "$ws.SendKeys('admin123'); $ws.SendKeys('{ENTER}'); Start-Sleep -Seconds 5;")
    shot(h, "p6_main")
    time.sleep(1)
    u.PostMessageW(h, 0x0010, 0, 0)
    try:
        p.wait(timeout=5)
    except Exception:
        p.kill()


if __name__ == "__main__":
    main()
