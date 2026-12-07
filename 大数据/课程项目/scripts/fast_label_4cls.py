# -*- coding: utf-8 -*-
"""
4 分类盲标极速键盘工具（纯 Python 标准库，零依赖，单文件发给队友即可用）

用法：
  1. 在项目根目录：
     同学 A 运行：python scripts/fast_label_4cls.py A
     同学 B 运行：python scripts/fast_label_4cls.py B
  2. 队友单独下载脚本与 blind_100_for_B.json 到同一桌面文件夹：
     python fast_label_4cls.py B
     或直接传文件名：python fast_label_4cls.py blind_100_for_B.json

快捷键（Windows 自动免回车单键秒切）：
  [0] 玩梗 / ASCII字符画 / 刷屏复读噪声
  [1] 云玩家 / 浅尝无理由情绪宣泄
  [2] 高价值建设性好评（具体正面论据）
  [3] 高时长真爱差评 / 可行动痛点反馈（Bug/优化/外挂/数值/本地化/运营）
  [b] 返回上一条修改（防手滑）
  [s] 跳过暂不标，先看下一条
  [q] 保存并退出（支持断点续标）
"""
import argparse
import json
import os
import sys
from typing import Any, Dict, List, Optional, Tuple

try:
    import msvcrt
    HAS_MSVCRT = True
except ImportError:
    HAS_MSVCRT = False


LABEL_NAMES = {
    0: "0 (玩梗/ASCII/刷屏噪声)",
    1: "1 (云玩家/无理由宣泄)",
    2: "2 (高价值建设性好评)",
    3: "3 (高时长真爱痛点差评)",
}


def setup_stdio() -> None:
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
        sys.stderr.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass


def resolve_blind_path(target: Optional[str]) -> Tuple[str, str]:
    """智能定位盲标 JSON 文件，兼容项目内运行及队友单文件同目录运行。"""
    script_dir = os.path.dirname(os.path.abspath(__file__))
    base_dir = os.path.dirname(script_dir) if os.path.basename(script_dir).lower() == "scripts" else script_dir

    if target and target.lower().endswith(".json") and os.path.exists(target):
        who = "B" if "_B" in os.path.basename(target).upper() else ("A" if "_A" in os.path.basename(target).upper() else "User")
        return os.path.abspath(target), who

    who = (target or "").strip().upper()
    while who not in ("A", "B"):
        who = input("请选择你的标注身份 (输入 A 或 B 并按回车): ").strip().upper()

    fname = f"blind_100_for_{who}.json"
    candidates = [
        os.path.join(os.getcwd(), fname),
        os.path.join(script_dir, fname),
        os.path.join(base_dir, "data", "blind_label", fname),
    ]
    for cand in candidates:
        if os.path.exists(cand):
            return os.path.abspath(cand), who

    raise FileNotFoundError(
        f"未找到盲标文件 {fname}。已查找路径：\n  " + "\n  ".join(candidates)
    )


def load_blind_doc(path: str) -> Tuple[Any, List[Dict[str, Any]]]:
    with open(path, "r", encoding="utf-8") as f:
        raw = json.load(f)
    if isinstance(raw, dict) and isinstance(raw.get("items"), list):
        return raw, raw["items"]
    if isinstance(raw, list):
        return raw, raw
    raise ValueError(f"无法识别的盲标 JSON 结构: {path}")


def atomic_save(path: str, raw_doc: Any) -> None:
    tmp_path = path + ".tmp"
    with open(tmp_path, "w", encoding="utf-8") as f:
        json.dump(raw_doc, f, ensure_ascii=False, indent=2)
    os.replace(tmp_path, path)


def find_next_unlabeled_idx(items: List[Dict[str, Any]], start: int = 0) -> int:
    total = len(items)
    for i in range(start, total):
        if items[i].get("human_label") not in (0, 1, 2, 3):
            return i
    for i in range(0, min(start, total)):
        if items[i].get("human_label") not in (0, 1, 2, 3):
            return i
    return total


def apply_label_action(items: List[Dict[str, Any]], idx: int, key: str) -> Tuple[int, bool, bool]:
    """
    处理单个按键动作，返回 (new_idx, changed, should_quit)。
    """
    total = len(items)
    if key in ("0", "1", "2", "3"):
        items[idx]["human_label"] = int(key)
        next_idx = idx + 1 if idx + 1 < total else find_next_unlabeled_idx(items, 0)
        return next_idx, True, False
    if key == "b":
        return max(0, idx - 1), False, False
    if key == "s":
        return (idx + 1) if (idx + 1 < total) else 0, False, False
    if key == "q":
        return idx, False, True
    return idx, False, False


def count_labels(items: List[Dict[str, Any]]) -> Dict[int, int]:
    counts = {0: 0, 1: 0, 2: 0, 3: 0}
    for it in items:
        lb = it.get("human_label")
        if lb in counts:
            counts[lb] += 1
    return counts


def read_key(force_enter: bool) -> str:
    if HAS_MSVCRT and not force_enter:
        ch = msvcrt.getwch()
        if ch in ("\x00", "\xe0"):  # 忽略功能键前缀
            _ = msvcrt.getwch()
            return ""
        if ch == "\x03":  # Ctrl+C
            return "q"
        return ch.lower()
    return input("按键 [0/1/2/3/b/s/q]: ").strip().lower()[:1]


def clear_screen() -> None:
    os.system("cls" if os.name == "nt" else "clear")


def render_card(item: Dict[str, Any], idx: int, total: int, done_cnt: int, who: str) -> None:
    cur_lb = item.get("human_label")
    lb_str = LABEL_NAMES.get(cur_lb, "未标注")
    bar_len = 28
    filled = int(bar_len * done_cnt / max(1, total))
    bar = "█" * filled + "░" * (bar_len - filled)

    voted = "👍 好评" if item.get("voted_up") else "👎 差评"
    refund = "  |  ⚠️ 已退款" if item.get("refunded") else ""
    pt_h = item.get("playtime_at_review_hours", 0)
    text = (item.get("review_text") or "").strip()
    if len(text) > 600:
        text = text[:600] + f"\n  ... [已截断，全文共 {len(item.get('review_text') or '')} 字符]"

    clear_screen()
    print("=" * 72)
    print(f"  Steam 4 分类极速盲标工具 [标注员: 同学 {who}]   进度: [{bar}] {done_cnt}/{total}")
    print("=" * 72)
    print(f"  序号: #{item.get('sample_id', idx + 1)} / {total}   |   当前标签: {lb_str}")
    print(f"  游戏: {item.get('game_name', '')} ({item.get('language', '')})   |   {voted}   |   评测时长: {pt_h}h{refund}")
    print("-" * 72)
    print(f"\n  {text}\n")
    print("-" * 72)
    print("  [0] 玩梗 / ASCII字符画 / 刷屏复读     [1] 云玩家 / 浅尝无理由情绪宣泄")
    print("  [2] 高价值建设性好评 (有具体论据)     [3] 高时长真爱差评 / 可行动痛点反馈")
    print("  [b] 上一条防手滑       [s] 跳过暂看下一条       [q] 保存并退出")
    print("=" * 72)


def main() -> None:
    setup_stdio()
    parser = argparse.ArgumentParser(description="Steam 100 条 4 分类盲标极速键盘工具")
    parser.add_argument("target", nargs="?", default=None, help="A / B 或盲标 JSON 文件路径")
    parser.add_argument("--enter", action="store_true", help="强制使用回车确认模式")
    args = parser.parse_args()

    try:
        path, who = resolve_blind_path(args.target)
    except Exception as exc:
        print(f"[ERR] {exc}")
        sys.exit(1)

    raw_doc, items = load_blind_doc(path)
    total = len(items)
    idx = find_next_unlabeled_idx(items, 0)

    while idx < total:
        done_cnt = sum(1 for r in items if r.get("human_label") in (0, 1, 2, 3))
        if done_cnt == total:
            break
        render_card(items[idx], idx, total, done_cnt, who)
        key = read_key(args.enter)
        next_idx, changed, should_quit = apply_label_action(items, idx, key)
        if changed:
            atomic_save(path, raw_doc)
        if should_quit:
            atomic_save(path, raw_doc)
            done_now = sum(1 for r in items if r.get("human_label") in (0, 1, 2, 3))
            print(f"\n[已保存] 当前已标注 {done_now}/{total} 条 -> {path}")
            return
        idx = next_idx

    atomic_save(path, raw_doc)
    counts = count_labels(items)
    clear_screen()
    print("=" * 72)
    print(f"  恭喜同学 {who}！全部 {total} 条盲标已完成并保存！")
    print(f"  [0 噪声/玩梗]={counts[0]}  [1 云玩家短评]={counts[1]}  [2 有效好评]={counts[2]}  [3 真爱痛点差评]={counts[3]}")
    print(f"  文件位置: {path}")
    print("  两人标完后把文件汇总并运行: python scripts/calc_kappa.py")
    print("=" * 72)


if __name__ == "__main__":
    main()
