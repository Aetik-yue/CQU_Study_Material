# -*- coding: utf-8 -*-
"""会话B：任务提交后立即取消（紧凑时序），实拍取消确认与任务列表。"""
import sys
import time

sys.path.insert(0, ".")
sys.stdout.reconfigure(encoding="utf-8")
from live_console import LiveConsole  # noqa: E402

c = LiveConsole()
time.sleep(2)

c.send("admin\n", 1.5)     # 显式输入用户名（回填可能是 manager1）
c.send("admin123\n", 6)
c.shot("dbg_10_main")
c.send("w\n", 2)           # 业务中心
c.send("1\n", 2)           # 提交报表任务
c.send("取消任务实测\n", 1.2)
c.send("MONTHLY\n", 1.2)
c.send("2026-10\n", 1.2)
c.send("500\n", 1.2)
c.send("y\n", 0.5)         # 提交，立即去取消
c.send("4\n", 0.9)         # 取消任务
c.send("4\n", 0.9)         # 任务 ID = 4
c.send("y\n", 1.6)         # 确认
c.shot("live_30_task_cancel")
c.send("2\n", 2.5)         # 任务列表
c.shot("live_31_task_list_after")
c.close()
print("done")
