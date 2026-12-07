# -*- coding: utf-8 -*-
"""补采资源列表、manager1 越权拦截、文件存储模式三张真实截图。"""
import time

from live_console import LiveConsole


def run(name, actions, user="admin", password="admin123", batch="live_run.bat"):
    print("====", name)
    c = LiveConsole(batch_name=batch)
    time.sleep(1.5)
    c.send(user + "\n")
    c.send(password + "\n", 5)
    for action in actions:
        kind = action[0]
        if kind == "send":
            c.send(action[1], action[2] if len(action) > 2 else 1.0)
        elif kind == "sleep":
            time.sleep(action[1])
        elif kind == "shot":
            c.shot(action[1])
    c.close()
    time.sleep(1)


def main():
    run("resource_list", [
        ("send", "4\n", 1.2),
        ("send", "1\n", 3.0),
        ("shot", "live_12_resource_list"),
        ("send", "\n", 1.0),
    ])
    run("authz_denied_manager", [
        ("send", "2\n", 1.2),   # manager1 主菜单：2 = 权限校验演示
        ("send", "5\n", 5.0),   # 5 = 模拟越权调用
        ("shot", "live_14_authz_denied"),
    ], user="manager1", password="123456")
    run("file_mode", [
        ("send", "w\n", 1.2),
        ("send", "1\n", 1.5),
        ("send", "File Task\n", 1.0),
        ("send", "MONTHLY\n", 1.0),
        ("send", "2026-10\n", 1.0),
        ("send", "50\n", 2.0),
        ("send", "y\n", 1.5),
        ("send", "2\n", 2.0),
        ("sleep", 5.0),
        ("send", "w\n", 1.5),
        ("send", "b\n", 1.2),
        ("send", "2\n", 2.0),
        ("shot", "live_24_task_file"),
    ], batch="live_run_file.bat")


if __name__ == "__main__":
    main()
