# -*- coding: utf-8 -*-
"""用真实运行截图生成演示视频（H.264 MP4，≤20MB）。"""
import io
import os
import shutil
import subprocess
import sys

from PIL import Image, ImageDraw, ImageFont

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")

BASE = os.path.dirname(os.path.abspath(__file__))
SCREENS = os.path.join(BASE, "figs", "live")
TMP = os.path.join(BASE, "figs", "video")
OUT = os.path.join(os.path.dirname(BASE), "20240395严浩睿2-基于命令行的权限管理系统.mp4")
os.makedirs(TMP, exist_ok=True)

W, H = 1280, 720
BG = (12, 15, 21)
BAR = (30, 36, 48)
ACCENT = (86, 156, 214)
TEXT = (235, 241, 248)
MUTED = (160, 172, 188)
F_BIG = ImageFont.truetype("C:/Windows/Fonts/msyh.ttc", 52)
F_MID = ImageFont.truetype("C:/Windows/Fonts/msyh.ttc", 30)
F_CAP = ImageFont.truetype("C:/Windows/Fonts/msyh.ttc", 24)
F_SMALL = ImageFont.truetype("C:/Windows/Fonts/msyh.ttc", 18)


def title_card(title, subtitle, lines):
    img = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 10, H], fill=ACCENT)
    y = 120
    d.text((90, y), title, font=F_BIG, fill=TEXT)
    y += 90
    d.text((90, y), subtitle, font=F_MID, fill=ACCENT)
    y += 70
    for line in lines:
        d.text((90, y), line, font=F_CAP, fill=MUTED)
        y += 46
    d.text((90, H - 60), "《Java企业级应用》实验二 · 20240395 严浩睿", font=F_SMALL, fill=MUTED)
    return img


def slide(png, caption, index):
    img = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, W, 64], fill=BAR)
    d.rectangle([0, 0, 6, 64], fill=ACCENT)
    d.text((24, 16), caption, font=F_CAP, fill=TEXT)

    shot = Image.open(os.path.join(SCREENS, png)).convert("RGB")
    max_w, max_h = W - 100, H - 64 - 80
    ratio = min(max_w / shot.width, max_h / shot.height)
    nw, nh = int(shot.width * ratio), int(shot.height * ratio)
    shot = shot.resize((nw, nh), Image.LANCZOS)
    x = (W - nw) // 2
    y = 64 + (max_h - nh) // 2
    img.paste(shot, (x, y))
    d.rectangle([x - 1, y - 1, x + nw, y + nh], outline=(70, 80, 96))
    d.text((24, H - 44), f"演示 {index:02d} / 13", font=F_SMALL, fill=MUTED)
    return img


def main():
    slides = [
        (title_card("基于命令行的 RBAC 权限管理系统",
                    "实验二 · 功能演示",
                    ["用户 / 角色 / 权限 / 资源 · 动态菜单 · 方法级鉴权",
                     "审计日志 · 数据权限 · 虚拟业务 · 线程异步长任务"]), 3.0),
        (slide("live_01_main.png", "主菜单仪表盘：动态菜单 + 审计/任务概览", 1), 4.0),
        (slide("live_03_user_list.png", "用户列表：分页 / 关键字 / 状态查询", 2), 4.0),
        (slide("live_05_user_summary.png", "新增用户：引导表 + 逐项填写 + 摘要确认", 3), 4.0),
        (slide("live_08_role_workbench.png", "角色工作台：角色继承 / 权限分配 / 数据范围", 4), 4.0),
        (slide("live_10_permission_tree.png", "权限树：MENU / OPERATION / RESOURCE", 5), 4.0),
        (slide("live_12_resource_list.png", "资源管理：资源列表与访问校验", 6), 4.0),
        (slide("live_14_authz_denied.png", "方法级鉴权：manager1 越权调用被拦截", 7), 4.0),
        (slide("live_16_audit_list.png", "审计日志：多条件查询与分页", 8), 4.0),
        (slide("live_17_audit_export.png", "审计导出：CSV（UTF-8 BOM）", 9), 4.0),
        (slide("live_21_task_running.png", "虚拟业务：提交后立即返回，后台任务执行中", 10), 4.0),
        (slide("live_22_task_success.png", "任务成功：进度 100%，结果摘要", 11), 4.0),
        (slide("live_23_task_result.png", "结果返回：CSV 摘要与前 12 行预览", 12), 4.0),
        (slide("live_24_task_file.png", "文件存储模式：任务记录写入本地文件", 13), 4.0),
        (title_card("38/38 端到端脚本通过",
                    "388 个绘制块对齐 · 感谢观看",
                    ["用户管理 · 角色继承 · 权限校验 · 审计导出",
                     "业务任务 · 数据权限 · JDBC/文件双存储"]), 3.0),
    ]

    list_lines = []
    for i, (img, duration) in enumerate(slides, 1):
        path = os.path.join(TMP, "slide%02d.png" % i)
        img.save(path)
        list_lines.append("file '%s'" % path.replace("\\", "/"))
        list_lines.append("duration %.1f" % duration)
    # concat demuxer 要求最后一项重复一次
    list_lines.append("file '%s'" % os.path.join(TMP, "slide%02d.png" % len(slides)).replace("\\", "/"))
    list_path = os.path.join(TMP, "slides.txt")
    with io.open(list_path, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(list_lines))

    cmd = [
        "ffmpeg", "-y", "-f", "concat", "-safe", "0", "-i", list_path,
        "-vf", "fps=25,scale=1280:720:force_original_aspect_ratio=decrease,"
               "pad=1280:720:(ow-iw)/2:(oh-ih)/2,format=yuv420p",
        "-c:v", "libx264", "-preset", "medium", "-crf", "24",
        "-movflags", "+faststart", OUT,
    ]
    subprocess.run(cmd, check=True)
    print("已生成:", OUT, os.path.getsize(OUT) // 1024, "KB")


if __name__ == "__main__":
    main()
