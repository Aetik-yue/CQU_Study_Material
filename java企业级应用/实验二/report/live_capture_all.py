# -*- coding: utf-8 -*-
"""真实运行 run.bat（同一 jar + 真实控制台），逐项操作并截取功能画面。"""
import time

from live_console import LiveConsole


def main():
    c = LiveConsole()
    time.sleep(2)
    c.shot("live_00_login")

    c.send("admin\n")
    c.send("admin123\n", 5)
    c.shot("live_01_main")

    # 用户管理：菜单、列表、表单
    c.send("1\n", 1.2)
    c.shot("live_02_user_menu")
    c.send("1\n", 1.2)
    c.send("\n", 0.8)   # 关键字：全部
    c.send("\n", 1.5)   # 状态：全部
    c.shot("live_03_user_list")
    c.send("b\n", 1.0)
    c.send("2\n", 1.5)
    c.shot("live_04_user_form")
    for value in ("liveuser01", "Test@12345", "Live User", "live@example.com", "13800001111"):
        c.send(value + "\n", 1.2)
    time.sleep(3.0)
    c.shot("live_05_user_summary")
    c.send("b\n", 1.0)
    c.send("0\n", 1.0)

    # 角色管理：菜单、列表、工作台
    c.send("2\n", 1.2)
    c.shot("live_06_role_menu")
    c.send("1\n", 1.5)
    c.shot("live_07_role_list")
    c.send("1\n", 1.5)
    c.shot("live_08_role_workbench")
    c.send("b\n", 1.0)
    c.send("b\n", 1.0)
    c.send("0\n", 1.0)

    # 权限管理：权限树
    c.send("3\n", 1.2)
    c.shot("live_09_permission_menu")
    c.send("1\n", 1.2)
    c.send("\n", 3.0)   # 类型过滤：全部
    c.shot("live_10_permission_tree")
    c.send("\n", 1.5)   # 关闭权限树暂停
    c.send("0\n", 1.0)

    # 资源管理：列表
    c.send("4\n", 1.2)
    c.shot("live_11_resource_menu")
    c.send("1\n", 1.5)
    c.shot("live_12_resource_list")
    c.send("b\n", 1.0)
    c.send("0\n", 1.0)

    # 权限校验演示：越权拦截
    c.send("5\n", 1.2)
    c.shot("live_13_authz_menu")
    c.send("5\n", 4.0)
    c.shot("live_14_authz_denied")
    c.send("\n", 1.0)   # 关闭越权演示暂停
    c.send("b\n", 1.0)

    # 审计日志：多条件查询 + 导出
    c.send("6\n", 1.2)
    c.shot("live_15_audit_menu")
    c.send("1\n", 1.2)
    for _ in range(5):
        c.send("\n", 0.8)
    c.shot("live_16_audit_list")
    c.send("b\n", 1.0)
    c.send("6\n", 4.0)
    c.shot("live_17_audit_export")
    c.send("\n", 1.0)   # 关闭导出结果暂停
    c.send("0\n", 1.0)

    # 业务中心：提交、执行中、成功、结果
    c.send("w\n", 1.2)
    c.shot("live_18_business_menu")
    c.send("1\n", 1.5)
    c.shot("live_19_task_form")
    for value in ("Live Task", "MONTHLY", "2026-10", "100"):
        c.send(value + "\n", 0.7)
    c.shot("live_20_task_summary")
    c.send("y\n", 1.2)
    c.send("2\n", 1.2)
    c.shot("live_21_task_running")
    time.sleep(4.5)
    c.send("w\n", 1.2)
    c.send("b\n", 1.0)      # 回业务中心，避免列表叠加
    c.send("2\n", 1.5)      # 重新进入列表，整屏清屏后显示成功
    c.shot("live_22_task_success")
    c.send("b\n", 1.0)
    c.send("3\n", 1.2)
    c.send("4\n", 3.0)
    c.shot("live_23_task_result")
    c.send("\n", 1.0)       # 关闭结果详情暂停
    c.send("b\n", 1.0)
    c.send("0\n", 1.0)

    c.shot("live_24_final_main")
    c.close()
    print("all live screenshots captured")


if __name__ == "__main__":
    main()
