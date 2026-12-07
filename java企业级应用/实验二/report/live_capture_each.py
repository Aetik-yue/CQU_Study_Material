# -*- coding: utf-8 -*-
"""每个功能单独启动一次真实 run.bat，避免长脚本输入错位；逐屏截图。"""
import os
import time

from live_console import LiveConsole


def run(name, actions):
    print("====", name)
    c = LiveConsole()
    time.sleep(1.5)
    c.shot("live_00_login")
    c.send("admin\n")
    c.send("admin123\n", 5)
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
    run("user_list", [
        ("send", "1\n", 1.2),
        ("send", "1\n", 1.2),
        ("send", "\n", 0.9),
        ("send", "\n", 2.0),
        ("shot", "live_03_user_list"),
    ])
    run("user_form", [
        ("send", "1\n", 1.2),
        ("send", "2\n", 2.0),
        ("shot", "live_04_user_form"),
        ("send", "liveuser01\n", 1.0),
        ("send", "Test@12345\n", 1.0),
        ("send", "Live User\n", 1.0),
        ("send", "live@example.com\n", 1.0),
        ("send", "13800001111\n", 3.0),
        ("shot", "live_05_user_summary"),
    ])
    run("role_list", [
        ("send", "2\n", 1.2),
        ("send", "1\n", 2.0),
        ("shot", "live_07_role_list"),
    ])
    run("role_workbench", [
        ("send", "2\n", 1.2),
        ("send", "1\n", 2.0),
        ("send", "1\n", 2.0),
        ("shot", "live_08_role_workbench"),
    ])
    run("permission_tree", [
        ("send", "3\n", 1.2),
        ("send", "1\n", 1.5),
        ("send", "\n", 3.5),
        ("shot", "live_10_permission_tree"),
    ])
    run("resource_list", [
        ("send", "4\n", 1.2),
        ("send", "1\n", 2.5),
        ("shot", "live_12_resource_list"),
    ])
    run("authz_denied", [
        ("send", "5\n", 1.2),
        ("send", "5\n", 5.0),
        ("shot", "live_14_authz_denied"),
    ])
    run("audit_list", [
        ("send", "6\n", 1.2),
        ("send", "1\n", 1.2),
        ("send", "\n", 0.9),
        ("send", "\n", 0.9),
        ("send", "\n", 0.9),
        ("send", "\n", 0.9),
        ("send", "\n", 3.0),
        ("shot", "live_16_audit_list"),
    ])
    run("audit_export", [
        ("send", "6\n", 1.2),
        ("send", "1\n", 1.2),
        ("send", "\n", 0.9),
        ("send", "\n", 0.9),
        ("send", "\n", 0.9),
        ("send", "\n", 0.9),
        ("send", "\n", 2.0),
        ("send", "b\n", 1.2),
        ("send", "6\n", 4.0),
        ("shot", "live_17_audit_export"),
    ])
    run("business", [
        ("send", "w\n", 1.2),
        ("send", "1\n", 1.5),
        ("send", "Live Task\n", 1.0),
        ("send", "MONTHLY\n", 1.0),
        ("send", "2026-10\n", 1.0),
        ("send", "100\n", 2.0),
        ("shot", "live_20_task_summary"),
        ("send", "y\n", 1.5),
        ("send", "2\n", 2.0),
        ("shot", "live_21_task_running"),
        ("sleep", 5.0),
        ("send", "w\n", 1.5),
        ("send", "b\n", 1.2),
        ("send", "2\n", 2.0),
        ("shot", "live_22_task_success"),
        ("send", "b\n", 1.2),
        ("send", "3\n", 1.2),
        ("send", "1\n", 4.0),
        ("shot", "live_23_task_result"),
    ])


if __name__ == "__main__":
    main()
