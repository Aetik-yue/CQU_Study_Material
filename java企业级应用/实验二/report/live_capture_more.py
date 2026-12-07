# -*- coding: utf-8 -*-
"""会话A：实拍任务取消、表单校验回填、登录锁定（真实运行截图）。"""
import sys
import time

sys.path.insert(0, ".")
sys.stdout.reconfigure(encoding="utf-8")
from live_console import LiveConsole  # noqa: E402

c = LiveConsole()
time.sleep(2)

# --- 登录 admin ---
c.send("\n", 1.5)          # 用户名回车使用 admin
c.send("admin123\n", 6)    # 密码 + 转场
c.shot("dbg_02_main")

# --- 业务中心：提交并取消任务 ---
c.send("w\n", 2)
c.send("1\n", 2)
c.send("取消任务测试\n", 1.5)
c.send("MONTHLY\n", 1.5)
c.send("2026-10\n", 1.5)
c.send("300\n", 1.5)
c.send("y\n", 3)
c.shot("dbg_03_submitted")
c.send("4\n", 2)           # 取消任务
c.send("1\n", 2)           # 任务 ID
c.send("y\n", 2.5)         # 确认
c.shot("dbg_04_after_cancel")
c.send("2\n", 2.5)         # 任务列表
c.shot("live_25_task_cancel")
c.send("b\n", 1.5)
c.send("0\n", 2)           # 返回主菜单

# --- 用户管理：新增用户表单，邮箱非法触发校验回填 ---
c.send("1\n", 2)
c.send("2\n", 2)           # 新增用户
c.send("testcap01\n", 1.5)
c.send("Test@123\n", 1.5)
c.send("实验截图\n", 1.5)
c.send("bad-email\n", 1.5)
c.send("13811112222\n", 1.5)
c.shot("dbg_05_form_summary")
c.send("y\n", 2)           # 提交 → 邮箱校验失败
c.shot("live_26_form_refill")
c.send("qq@example.com\n", 1.5)
c.send("b\n", 1.5)         # 摘要处取消，不创建
c.shot("dbg_06_after_form")
c.send("0\n", 2)

# --- 切换账号 → user1 连续 5 次错误密码触发锁定 ---
c.send("9\n", 2)
c.shot("dbg_07_login")
for i in range(1, 6):
    c.send(f"user1\n", 1.2)
    c.send(f"badpass{i}\n", 1.8)
c.shot("live_27_lockout")
c.shot("dbg_08_lockout2")

c.close()
print("done")
