# -*- coding: utf-8 -*-
"""通过命名管道驱动 run.bat 的真实控制台，并截取窗口画面。"""
import ctypes
import os
import subprocess
import time
from ctypes import wintypes

import win32file
import win32pipe
from PIL import ImageGrab

BASE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(BASE)
APP = os.path.join(ROOT, "rbac-cli")
OUT = os.path.join(BASE, "figs", "live")
os.makedirs(OUT, exist_ok=True)

u = ctypes.WinDLL("user32", use_last_error=True)
CB = ctypes.WINFUNCTYPE(wintypes.BOOL, wintypes.HWND, wintypes.LPARAM)


def close_old_windows():
    """关闭之前失败运行留下的同名控制台窗口，避免截图混入旧内容。"""
    def cb(h, l):
        n = u.GetWindowTextLengthW(h)
        if n:
            b = ctypes.create_unicode_buffer(n + 1)
            u.GetWindowTextW(h, b, n + 1)
            if "rbac permission management system" in b.value.lower():
                u.PostMessageW(h, 0x0010, 0, 0)
        return True
    u.EnumWindows(CB(cb), 0)
    time.sleep(1)


def find_window(keyword, timeout=40):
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


class LiveConsole:
    def __init__(self, batch_name="live_run.bat"):
        self.pipe_name = r"\\.\pipe\rbac_live_%d" % os.getpid()
        self.pipe = win32pipe.CreateNamedPipe(
            self.pipe_name,
            win32pipe.PIPE_ACCESS_OUTBOUND,
            win32pipe.PIPE_TYPE_BYTE | win32pipe.PIPE_WAIT,
            1, 65536, 65536, 0, None)
        close_old_windows()
        batch = os.path.join(BASE, batch_name)
        self.proc = subprocess.Popen(
            ["cmd", "/c", "start", "", "cmd", "/c", batch, self.pipe_name],
            cwd=APP, creationflags=subprocess.CREATE_NEW_CONSOLE)
        win32pipe.ConnectNamedPipe(self.pipe, None)
        self.hwnd, self.title = find_window("RBAC Permission Management System")
        if not self.hwnd:
            raise RuntimeError("RBAC console window not found")
        u.ShowWindow(self.hwnd, 9)
        u.MoveWindow(self.hwnd, 0, 0, 1600, 1250, True)
        u.SetWindowPos(self.hwnd, 0, 0, 0, 1600, 1250, 0x0040 | 0x0004)
        u.SetWindowPos(self.hwnd, -1, 0, 0, 0, 0, 0x0001 | 0x0002 | 0x0010)
        time.sleep(2)
        r = wintypes.RECT()
        u.GetWindowRect(self.hwnd, ctypes.byref(r))
        print("window rect", (r.left, r.top, r.right, r.bottom))

    def send(self, text, wait=1.0):
        win32file.WriteFile(self.pipe, text.encode("utf-8"))
        time.sleep(wait)

    def shot(self, name):
        r = wintypes.RECT()
        u.GetWindowRect(self.hwnd, ctypes.byref(r))
        img = ImageGrab.grab(bbox=(r.left, r.top, r.right, r.bottom))
        path = os.path.join(OUT, name + ".png")
        img.save(path)
        print("shot", name, img.size, path)
        return path

    def close(self):
        # 直接关闭管道（应用读到 EOF 会自行退出），避免在暂停提示上阻塞写入
        try:
            win32file.CloseHandle(self.pipe)
        except Exception:
            pass
        try:
            u.PostMessageW(self.hwnd, 0x0010, 0, 0)
        except Exception:
            pass
        time.sleep(1)
        try:
            self.proc.wait(timeout=5)
        except Exception:
            self.proc.kill()


def main():
    c = LiveConsole()
    print("window", c.hwnd, c.title)
    time.sleep(2)
    c.shot("pipe_console_login")
    c.send("admin\n")
    c.send("admin123\n", 5)
    c.shot("pipe_console_main")
    c.close()


if __name__ == "__main__":
    main()
