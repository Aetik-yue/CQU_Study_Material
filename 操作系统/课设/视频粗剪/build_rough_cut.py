# -*- coding: utf-8 -*-
"""根据六段配音和课程截图生成 1080p 粗剪视频与估算 SRT。"""
from __future__ import annotations

import json
import re
import subprocess
from pathlib import Path

import fitz
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(r"E:\严浩睿的珍藏学习资料\操作系统\课设")
IMG_DIR = ROOT / "Overleaf报告模板" / "images"
OUT_DIR = ROOT / "视频粗剪"
FRAME_DIR = OUT_DIR / "frames"
AUDIO = ROOT / "配音成品" / "完整配音_约5分06秒.mp3"
MARKDOWN = ROOT / "5分钟讲解视频分镜与配音稿.md"
SRT = OUT_DIR / "subtitles_estimated.srt"
ASS = OUT_DIR / "subtitles_estimated.ass"
VIDEO = OUT_DIR / "课程设计讲解_粗剪版.mp4"

W, H = 1920, 1080
GAP = 0.35
AUDIO_DURATIONS = [27.064082, 37.894399, 87.042472, 91.568934, 49.392971, 11.419887]
SEGMENT_DURATIONS = [d + GAP for d in AUDIO_DURATIONS[:-1]] + [AUDIO_DURATIONS[-1]]

FRAME_DIR.mkdir(parents=True, exist_ok=True)


def font(size: int, bold: bool = False) -> ImageFont.FreeTypeFont:
    candidates = [
        r"C:\Windows\Fonts\msyhbd.ttc" if bold else r"C:\Windows\Fonts\msyh.ttc",
        r"C:\Windows\Fonts\simhei.ttf",
        r"C:\Windows\Fonts\arial.ttf",
    ]
    for p in candidates:
        if p and Path(p).exists():
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


def normalize_image(src: Path, dst: Path, max_w: int = 1840, max_h: int = 780) -> None:
    im = Image.open(src).convert("RGB")
    im.thumbnail((max_w, max_h), Image.Resampling.LANCZOS)
    canvas = Image.new("RGB", (W, H), (8, 12, 24))
    y = 28 + max(0, (max_h - im.height) // 2)
    canvas.paste(im, ((W - im.width) // 2, y))
    canvas.save(dst, quality=94)


def render_pdf_first_page(pdf: Path, dst: Path) -> None:
    doc = fitz.open(pdf)
    page = doc[0]
    pix = page.get_pixmap(matrix=fitz.Matrix(3.2, 3.2), alpha=False)
    pix.save(dst)
    doc.close()


def terminal_card(dst: Path, title: str, lines: list[str], accent=(86, 211, 255)) -> None:
    c = Image.new("RGB", (W, H), (10, 15, 30))
    d = ImageDraw.Draw(c)
    d.rounded_rectangle((70, 54, W - 70, 820), radius=28, fill=(17, 24, 45), outline=(45, 58, 92), width=2)
    d.ellipse((112, 102, 132, 122), fill=(255, 95, 86))
    d.ellipse((146, 102, 166, 122), fill=(255, 189, 46))
    d.ellipse((180, 102, 200, 122), fill=(39, 201, 63))
    d.text((112, 158), title, font=font(58, True), fill=(235, 244, 255))
    d.rounded_rectangle((112, 250, 260, 258), radius=4, fill=accent)
    y = 310
    for line in lines:
        color = (210, 225, 245) if not line.startswith("$") else (135, 230, 170)
        d.text((118, y), line, font=font(38), fill=color)
        y += 76
    c.save(dst, quality=94)


def two_column_card(dst: Path) -> None:
    c = Image.new("RGB", (W, H), (10, 15, 30))
    d = ImageDraw.Draw(c)
    d.text((112, 88), "两人分工", font=font(58, True), fill=(235, 244, 255))
    d.rounded_rectangle((112, 184, 300, 192), radius=4, fill=(86, 211, 255))
    columns = [
        (120, "严浩睿", [
            "QEMU virt 平台适配、DTB 解析",
            "lab1 / 2 / 4 / 5 复现与测频",
            "lab10 C1、C4 增强",
            "报告第 1、2 章",
            "3.1–3.5、3.9、3.11 节",
        ], (86, 211, 255)),
        (1010, "马沛霖", [
            "lab6 / 7 / 8 调度、同步与分页",
            "信号量修复、页表双源互验",
            "lab10 C2、C3、C5 增强",
            "报告 3.6–3.8、3.10 节",
            "第 4–5 章",
        ], (167, 139, 250)),
    ]
    for x, name, lines, color in columns:
        d.rounded_rectangle((x, 220, x + 790, 800), radius=24, fill=(17, 24, 45), outline=(45, 58, 92), width=2)
        d.text((x + 42, 258), name, font=font(46, True), fill=color)
        y = 350
        for line in lines:
            d.text((x + 42, y), line, font=font(33), fill=(218, 229, 246))
            y += 72
    c.save(dst, quality=94)


def build_frames() -> dict[str, Path]:
    render_pdf_first_page(IMG_DIR / "s12-architecture.pdf", FRAME_DIR / "s12-architecture.png")
    image_map = {
        "s18": "s18-qemu.png",
        "s07": "s07-lab1.png",
        "s08": "s08-lab2.png",
        "s09": "s09-lab4.png",
        "s10": "s10-lab5.png",
        "s11": "s11-lab6.png",
        "s13": "s13-lab7.png",
        "s14": "s14-lab8.png",
        "s19": "s19-debug.png",
        "s16": "s16-lab10.png",
        "s17": "s17-improvement.png",
        "s12": "s12-architecture.png",
    }
    paths: dict[str, Path] = {}
    for key, name in image_map.items():
        src = FRAME_DIR / name if key == "s12" else IMG_DIR / name
        dst = FRAME_DIR / f"{key}.png"
        normalize_image(src, dst)
        paths[key] = dst

    cards = {
        "overview": ("项目结构与测试闭环", [
            "work_uniproton 工作副本，原始仓库未改动",
            "$ scripts/01_env_and_baseline_lab1.sh",
            "$ scripts/09_verify_lab10.sh",
            "9 个顺序脚本 · 25 项测试 · 8 个实验",
            "lab10：C1–C5 增强",
        ]),
        "reproduce": ("自动化复现", [
            "按顺序执行 scripts/01～09",
            "各实验日志保存在 lab*/logs 目录",
            "对照 TESTS.md 中的 25 项结果",
            "lab10 可切换 ENHANCED=OFF / ON",
        ]),
        "boundary": ("实测边界与后续方向", [
            "QEMU 8.2.2 仿真，未做实板签名与烧录",
            "未进行 eMMC 烧录或 UART2 物理接线",
            "低地址恒等映射，未拆分 TTBR1 高半空间",
            "相对重装定时器；无完整用户态隔离与时间片轮转",
            "后续：实板验证、绝对截止时间定时",
        ]),
    }
    for key, (title, lines) in cards.items():
        dst = FRAME_DIR / f"card_{key}.png"
        terminal_card(dst, title, lines)
        paths[key] = dst

    division = FRAME_DIR / "card_division.png"
    two_column_card(division)
    paths["division"] = division
    return paths


def timeline(paths: dict[str, Path]) -> list[tuple[Path, float]]:
    p = paths
    plan = [
        [(p["overview"], 11.0), (p["s18"], SEGMENT_DURATIONS[0] - 11.0)],
        [(p["s18"], 17.0), (p["s12"], SEGMENT_DURATIONS[1] - 17.0)],
        [
            (p["s07"], 10.5), (p["s08"], 10.5), (p["s09"], 11.5),
            (p["s10"], 16.0), (p["s11"], 12.0), (p["s13"], 13.0),
            (p["s14"], SEGMENT_DURATIONS[2] - 73.5),
        ],
        [(p["s19"], 18.0), (p["s16"], 30.0), (p["s17"], SEGMENT_DURATIONS[3] - 48.0)],
        [(p["division"], 18.0), (p["boundary"], 17.0), (p["reproduce"], SEGMENT_DURATIONS[4] - 35.0)],
        [(p["s12"], SEGMENT_DURATIONS[5])],
    ]
    clips = [(path, duration) for segment in plan for path, duration in segment]
    total = sum(d for _, d in clips)
    if abs(total - sum(SEGMENT_DURATIONS)) > 0.02:
        raise RuntimeError(f"timeline duration mismatch: {total} vs {sum(SEGMENT_DURATIONS)}")
    (OUT_DIR / "timeline.json").write_text(
        json.dumps([{"file": str(f), "duration": d} for f, d in clips], ensure_ascii=False, indent=2),
        encoding="utf-8",
    )
    return clips


def read_oral_paragraphs() -> list[str]:
    text = MARKDOWN.read_text(encoding="utf-8")
    section = text.split("## 二、", 1)[1].split("## 三、", 1)[0]
    paras = []
    for line in section.splitlines():
        line = line.strip()
        if not line or line.startswith((">", "#", "---", "***", "```")):
            continue
        if len(re.findall(r"[\u4e00-\u9fff]", line)) < 10:
            continue
        paras.append(line.replace("\\_", "_"))
    if len(paras) != 6:
        raise RuntimeError(f"expected 6 oral paragraphs, got {len(paras)}")
    return paras


def weight(text: str) -> float:
    units = len(re.findall(r"[\u4e00-\u9fffA-Za-z0-9]", text))
    pauses = len(re.findall(r"[，、；：。？！]", text))
    return units + 0.45 * pauses


def display_text(text: str) -> str:
    replacements = {
        "四零一零零零零零": "0x40100000",
        "四零九零零零零零": "0x40900000",
        "零九零零零零零零": "0x09000000",
        "二九零零零零零零": "0x29000000",
        "五零零零零零零零": "0x50000000",
        "二零零零七零八": "0x2000708",
        "c 五一八三 d": "0xc5183d",
        "E L 一 h": "EL1h",
        "E L 二": "EL2",
        "G I C 第三版": "GICv3",
        "M M U": "MMU",
        "E O I": "EOI",
        "O S 成功码零": "OS_OK=0",
        "p s": "ps",
        "C 一到 C 五": "C1–C5",
        "C 一和 C 四": "C1、C4",
        "C 二、C 三、C 五": "C2、C3、C5",
        "B 一到 B 八": "B1–B8",
        "三十比三十": "30/30",
        "四十和六十五个 Tick": "+40/+65 Tick",
        "五十个 Tick": "50 Tick",
        "三十九个 Tick": "约 39 Tick",
        "二十五项测试": "25 项测试",
        "二十五个任务": "25 个任务",
        "十九字节": "19 B",
        "四十七字节": "47 B",
        "六百字节": "600 B",
        "五百一十一字节": "511 B",
        "五百毫秒": "500 ms",
        "一千赫兹": "1000 Hz",
        "四百三十三": "433",
        "负百分之十三点四": "-13.4%",
        "二百赫兹": "200 Hz",
        "九十四": "94",
        "负百分之六": "-6.0%",
        "三百一十字节": "310 B",
        "二百七十一字节": "271 B",
        "八点二点二": "8.2.2",
        "一千零二十": "1020",
        "九个": "9 个",
        "三十一": "31",
        "二十七": "27",
    }
    for old, new in sorted(replacements.items(), key=lambda x: -len(x[0])):
        text = text.replace(old, new)
    return text


def split_clauses(paragraph: str) -> list[str]:
    sentences = [s for s in re.findall(r"[^。！？；]+[。！？；]?", paragraph) if s.strip()]
    clauses: list[str] = []
    for sentence in sentences:
        parts = [p for p in re.findall(r"[^，、：]+[，、：]?", sentence) if p.strip()]
        group = ""
        for part in parts:
            if group and weight(group + part) > 36:
                clauses.append(group.strip())
                group = part
            else:
                group += part
        if group.strip():
            clauses.append(group.strip())
    return clauses


def srt_time(seconds: float) -> str:
    ms = int(round(seconds * 1000))
    h, ms = divmod(ms, 3600000)
    m, ms = divmod(ms, 60000)
    s, ms = divmod(ms, 1000)
    return f"{h:02d}:{m:02d}:{s:02d},{ms:03d}"


def ass_time(seconds: float) -> str:
    cs = int(round(seconds * 100))
    h, cs = divmod(cs, 360000)
    m, cs = divmod(cs, 6000)
    s, cs = divmod(cs, 100)
    return f"{h:d}:{m:02d}:{s:02d}.{cs:02d}"


def build_srt() -> None:
    paragraphs = read_oral_paragraphs()
    cues: list[tuple[float, float, str]] = []
    seg_start = 0.0
    for idx, para in enumerate(paragraphs):
        duration = AUDIO_DURATIONS[idx]
        clauses = split_clauses(para)
        weights = [max(1.0, weight(c)) for c in clauses]
        total_w = sum(weights)
        t = seg_start
        for clause, w in zip(clauses, weights):
            cd = duration * w / total_w
            start = t
            end = min(seg_start + duration, t + cd)
            if end - start < 0.55:
                end = min(seg_start + duration, start + 0.55)
            cues.append((start, end, display_text(clause)))
            t += cd
        seg_start += SEGMENT_DURATIONS[idx]

    lines = []
    for i, (start, end, text) in enumerate(cues, 1):
        lines.extend([str(i), f"{srt_time(start)} --> {srt_time(end)}", text, ""])
    SRT.write_text("\n".join(lines), encoding="utf-8")

    ass_header = """[Script Info]
ScriptType: v4.00+
PlayResX: 1920
PlayResY: 1080
WrapStyle: 0
ScaledBorderAndShadow: yes

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Default,Microsoft YaHei,38,&H00FFFFFF,&H000000FF,&H00101820,&H90000000,0,0,0,0,100,100,0,0,1,2.4,0.8,2,90,90,46,1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
"""
    ass_events = []
    for start, end, text in cues:
        safe = text.replace("{", "(").replace("}", ")").replace("\n", "\\N")
        ass_events.append(
            f"Dialogue: 0,{ass_time(start)},{ass_time(end)},Default,,0,0,0,,{safe}"
        )
    ASS.write_text(ass_header + "\n".join(ass_events) + "\n", encoding="utf-8-sig")


def render_video(clips: list[tuple[Path, float]]) -> None:
    cmd = ["ffmpeg", "-y"]
    for path, duration in clips:
        cmd += ["-loop", "1", "-t", f"{duration:.3f}", "-i", str(path)]
    cmd += ["-i", str(AUDIO)]
    n = len(clips)
    filters = []
    for i in range(n):
        filters.append(
            f"[{i}:v]fps=30,scale=1920:1080:force_original_aspect_ratio=decrease,"
            f"pad=1920:1080:(ow-iw)/2:(oh-ih)/2,setsar=1,format=yuv420p[v{i}]"
        )
    concat_in = "".join(f"[v{i}]" for i in range(n))
    filters.append(f"{concat_in}concat=n={n}:v=1:a=0[cv]")
    filters.append("[cv]subtitles=subtitles_estimated.ass[v]")
    cmd += [
        "-filter_complex", ";".join(filters),
        "-map", "[v]", "-map", f"{n}:a",
        "-c:v", "libx264", "-preset", "veryfast", "-crf", "20",
        "-c:a", "aac", "-b:a", "192k",
        "-movflags", "+faststart", "-shortest",
        str(VIDEO),
    ]
    subprocess.run(cmd, cwd=OUT_DIR, check=True)


def main() -> None:
    paths = build_frames()
    clips = timeline(paths)
    build_srt()
    render_video(clips)
    print(f"DONE: {VIDEO}")


if __name__ == "__main__":
    main()
