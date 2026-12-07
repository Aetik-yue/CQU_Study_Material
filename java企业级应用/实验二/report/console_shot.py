# -*- coding: utf-8 -*-
"""在真实控制台窗口运行命令并截图（回归汇总 / MySQL 核验）。"""
import ctypes
import os
import subprocess
import sys
import time
from ctypes import wintypes

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.stdout.reconfigure(encoding="utf-8")
from live_console import close_old_windows  # noqa: E402
from PIL import ImageGrab  # noqa: E402

u = ctypes.WinDLL("user32", use_last_error=True)
BASE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(BASE, "figs", "live")
MYSQL = r"C:\Users\yanha\.tools\mysql-8.4.11-winx64\bin\mysql.exe"


def shot_console(title_keyword, inner_cmd, out_name, wait=14):
    cmdline = f'cmd /c start "{title_keyword}" cmd /k "chcp 65001 >nul && {inner_cmd}"'
    subprocess.Popen(cmdline, cwd=os.path.join(BASE, "..", "rbac-cli"),
                     creationflags=subprocess.CREATE_NEW_CONSOLE)
    time.sleep(1)
    end = time.time() + 30
    hwnd = None
    while time.time() < end and hwnd is None:
        found = []

        def cb(h, l):
            n = u.GetWindowTextLengthW(h)
            if n:
                b = ctypes.create_unicode_buffer(n + 1)
                u.GetWindowTextW(h, b, n + 1)
                if title_keyword.lower() in b.value.lower() and u.IsWindowVisible(h):
                    found.append(h)
            return True

        CB = ctypes.WINFUNCTYPE(wintypes.BOOL, wintypes.HWND, wintypes.LPARAM)
        u.EnumWindows(CB(cb), 0)
        hwnd = found[0] if found else None
        if hwnd is None:
            time.sleep(0.4)
    if not hwnd:
        raise RuntimeError("window not found: " + title_keyword)
    u.MoveWindow(hwnd, 0, 0, 1600, 1250, True)
    u.SetWindowPos(hwnd, -1, 0, 0, 0, 0, 0x0001 | 0x0002 | 0x0010)
    time.sleep(wait)
    r = wintypes.RECT()
    u.GetWindowRect(hwnd, ctypes.byref(r))
    img = ImageGrab.grab(bbox=(r.left, r.top, r.right, r.bottom))
    path = os.path.join(OUT, out_name + ".png")
    img.save(path)
    print("shot", out_name, img.size)
    u.PostMessageW(hwnd, 0x0010, 0, 0)  # WM_CLOSE
    time.sleep(0.8)
    return path


if __name__ == "__main__":
    close_old_windows()
    shot_console(
        "REG-SUMMARY",
        "python -X utf8 test\\_reg_summary.py",
        "live_28_regression", wait=16)
    shot_console(
        "DB-CHECK",
        f'"{MYSQL}" -uroot -proot -t rbac_db -e '
        f'"SELECT \'users\' AS item, COUNT(*) AS cnt FROM sys_user '
        f'UNION ALL SELECT \'roles\', COUNT(*) FROM sys_role '
        f'UNION ALL SELECT \'permissions\', COUNT(*) FROM sys_permission '
        f'UNION ALL SELECT \'resources\', COUNT(*) FROM sys_resource '
        f'UNION ALL SELECT \'audit_logs\', COUNT(*) FROM sys_audit_log; '
        f'SELECT id, task_no, task_name, requester_name, status, progress FROM sys_biz_task ORDER BY id;"',
        "live_29_mysql", wait=10)
