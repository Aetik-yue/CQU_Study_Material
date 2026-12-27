# -*- coding: utf-8 -*-
"""
4 分类与二分类映射双人盲标 Cohen's Kappa 质控脚本（纯 Python 标准库，零外部依赖）

用法：
  1. 真实计算双人盲标 Kappa：
     python scripts/calc_kappa.py
  2. 指定文件路径：
     python scripts/calc_kappa.py --file-a data/blind_label/blind_100_for_A.json --file-b data/blind_label/blind_100_for_B.json --weak-ref data/blind_label/blind_100_weak_ref.json
  3. 数学公式自测：
     python scripts/calc_kappa.py --self-test
"""
import argparse
import json
import os
import sys
from typing import Any, Dict, List, Optional, Tuple


def setup_stdio() -> None:
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
        sys.stderr.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass


def resolve_base_dir() -> str:
    script_dir = os.path.dirname(os.path.abspath(__file__))
    if os.path.basename(script_dir).lower() == "scripts":
        return os.path.dirname(script_dir)
    return script_dir


def resolve_path(p: str, base_dir: str) -> str:
    return p if os.path.isabs(p) else os.path.join(base_dir, p)


def load_items(filepath: str) -> List[Dict[str, Any]]:
    """读取盲标 JSON 文件并返回标准化样本列表。"""
    with open(filepath, "r", encoding="utf-8") as f:
        data = json.load(f)
    if isinstance(data, dict) and isinstance(data.get("items"), list):
        return data["items"]
    if isinstance(data, list):
        return data
    raise ValueError(f"无法识别的盲标 JSON 结构: {filepath}")


def compute_cohen_kappa(labels_a: List[int], labels_b: List[int], classes: List[int]) -> Dict[str, Any]:
    """计算双人标注的混淆矩阵、观测一致率 (p_o)、随机期望一致率 (p_e) 与 Cohen's Kappa 系数。"""
    n = len(labels_a)
    if n == 0 or n != len(labels_b):
        raise ValueError("标注列表为空或长度不一致")

    idx_map = {c: i for i, c in enumerate(classes)}
    k = len(classes)
    matrix = [[0] * k for _ in range(k)]
    for a, b in zip(labels_a, labels_b):
        if a not in idx_map or b not in idx_map:
            raise ValueError(f"发现非法类别标签: a={a}, b={b}, 允许={classes}")
        matrix[idx_map[a]][idx_map[b]] += 1

    agree = sum(matrix[i][i] for i in range(k))
    po = agree / float(n)
    row_sums = [sum(matrix[i]) for i in range(k)]
    col_sums = [sum(matrix[r][c] for r in range(k)) for c in range(k)]
    pe = sum(row_sums[i] * col_sums[i] for i in range(k)) / float(n * n)

    if abs(1.0 - pe) < 1e-12:
        kappa = 1.0 if abs(1.0 - po) < 1e-12 else 0.0
    else:
        kappa = (po - pe) / (1.0 - pe)

    return {
        "n": n,
        "classes": classes,
        "agreement_count": agree,
        "agreement_pct": round(100.0 * po, 2),
        "po": round(po, 4),
        "pe": round(pe, 4),
        "cohen_kappa": round(kappa, 4),
        "confusion_matrix": matrix,
    }


def run_self_test() -> None:
    # 测试 1：完全一致 -> kappa == 1.0
    a1 = [0, 1, 2, 3, 0, 1, 2, 3]
    res1 = compute_cohen_kappa(a1, a1, [0, 1, 2, 3])
    assert res1["cohen_kappa"] == 1.0, res1

    # 测试 2：手工可算 2x2 标准案例 (tp=20, fp=5, fn=10, tn=15 => N=50, po=0.70, pe=(25*30+25*20)/2500=0.50, kappa=0.40)
    a2 = [1] * 25 + [0] * 25
    b2 = [1] * 20 + [0] * 5 + [1] * 10 + [0] * 15
    res2 = compute_cohen_kappa(a2, b2, [0, 1])
    assert abs(res2["cohen_kappa"] - 0.4) < 1e-6, res2

    # 测试 3：4 分类含部分分歧映射验证
    a3 = [0, 0, 1, 1, 2, 2, 3, 3, 2, 3]
    b3 = [0, 1, 1, 1, 2, 3, 3, 3, 2, 3]
    res3 = compute_cohen_kappa(a3, b3, [0, 1, 2, 3])
    assert 0.5 < res3["cohen_kappa"] < 1.0, res3
    print(f"[SELF-TEST PASS] Kappa 数学检验全部通过！(test1={res1['cohen_kappa']}, test2={res2['cohen_kappa']}, test3={res3['cohen_kappa']})")


def print_matrix(title: str, res: Dict[str, Any]) -> None:
    print(f"\n--- {title} ---")
    print(f"  样本数 N={res['n']} | 一致率={res['agreement_pct']}% ({res['agreement_count']}/{res['n']}) | Cohen's Kappa={res['cohen_kappa']:.4f}")
    classes = res["classes"]
    header = "A\\B | " + " | ".join(f"{c:>4}" for c in classes)
    print("  " + header)
    print("  " + "-" * len(header))
    for c, row in zip(classes, res["confusion_matrix"]):
        print(f"  {c:>3} | " + " | ".join(f"{v:>4}" for v in row))


def main() -> None:
    setup_stdio()
    parser = argparse.ArgumentParser(description="计算双人盲标 4 分类与二分类映射 Cohen's Kappa")
    parser.add_argument("--file-a", default="data/blind_label/blind_100_for_A.json")
    parser.add_argument("--file-b", default="data/blind_label/blind_100_for_B.json")
    parser.add_argument("--weak-ref", default="data/blind_label/blind_100_weak_ref.json")
    parser.add_argument("--out-dir", default="data/blind_label")
    parser.add_argument("--self-test", action="store_true", help="运行公式单元测试")
    args = parser.parse_args()

    if args.self_test:
        run_self_test()
        return

    base_dir = resolve_base_dir()
    path_a = resolve_path(args.file_a, base_dir)
    path_b = resolve_path(args.file_b, base_dir)
    path_ref = resolve_path(args.weak_ref, base_dir)
    out_dir = resolve_path(args.out_dir, base_dir)

    items_a = load_items(path_a)
    items_b = load_items(path_b)
    map_a = {str(x["recommendationid"]): x for x in items_a}
    map_b = {str(x["recommendationid"]): x for x in items_b}

    done_a = sum(1 for x in items_a if x.get("human_label") is not None)
    done_b = sum(1 for x in items_b if x.get("human_label") is not None)
    print(f"[KAPPA] 盲标完成度: A={done_a}/{len(items_a)}, B={done_b}/{len(items_b)}")

    common_ids = [rid for rid in map_a if rid in map_b and map_a[rid].get("human_label") is not None and map_b[rid].get("human_label") is not None]
    if not common_ids:
        print("[INFO] 尚无双方均已标注的样本，待完成盲标后再次运行即可出 Kappa 与分歧清单。")
        return

    labels_a_4 = [int(map_a[rid]["human_label"]) for rid in common_ids]
    labels_b_4 = [int(map_b[rid]["human_label"]) for rid in common_ids]
    labels_a_2 = [1 if x in (2, 3) else 0 for x in labels_a_4]
    labels_b_2 = [1 if x in (2, 3) else 0 for x in labels_b_4]

    res_4 = compute_cohen_kappa(labels_a_4, labels_b_4, [0, 1, 2, 3])
    res_2 = compute_cohen_kappa(labels_a_2, labels_b_2, [0, 1])
    print_matrix("4 分类盲标一致性 (0=噪声, 1=云玩家, 2=有效好评, 3=高时长痛点差评)", res_4)
    print_matrix("二分类映射一致性 ({2,3}->1 有效评测 vs {0,1}->0 低价值噪声)", res_2)

    weak_acc_4: Optional[float] = None
    weak_acc_2: Optional[float] = None
    if os.path.exists(path_ref):
        with open(path_ref, "r", encoding="utf-8") as f:
            refs = {str(x["recommendationid"]): x for x in json.load(f)}
        agreed_ids = [rid for rid, a, b in zip(common_ids, labels_a_4, labels_b_4) if a == b and rid in refs]
        if agreed_ids:
            hit4 = sum(1 for rid in agreed_ids if int(map_a[rid]["human_label"]) == int(refs[rid]["weak_label_4cls"]))
            hit2 = sum(
                1
                for rid in agreed_ids
                if (1 if int(map_a[rid]["human_label"]) in (2, 3) else 0) == int(refs[rid]["weak_label_2cls"])
            )
            weak_acc_4 = round(100.0 * hit4 / len(agreed_ids), 2)
            weak_acc_2 = round(100.0 * hit2 / len(agreed_ids), 2)
            print(f"\n[WEAK-REF] 在双方一致的 {len(agreed_ids)} 条金标上，弱监督先验准确率: 4分类={weak_acc_4}% | 二分类={weak_acc_2}%")

    disagreements = []
    for rid in common_ids:
        la = int(map_a[rid]["human_label"])
        lb = int(map_b[rid]["human_label"])
        if la != lb:
            rec = map_a[rid]
            disagreements.append(
                {
                    "sample_id": rec.get("sample_id"),
                    "recommendationid": rid,
                    "game_name": rec.get("game_name"),
                    "language": rec.get("language"),
                    "voted_up": rec.get("voted_up"),
                    "playtime_at_review_hours": rec.get("playtime_at_review_hours"),
                    "label_A": la,
                    "label_B": lb,
                    "review_text": rec.get("review_text"),
                    "adjudicated_label": None,
                }
            )

    report = {
        "evaluated_count": len(common_ids),
        "progress_A": f"{done_a}/{len(items_a)}",
        "progress_B": f"{done_b}/{len(items_b)}",
        "four_class_kappa": res_4,
        "binary_mapped_kappa": res_2,
        "weak_prior_accuracy_on_agreed_pct": {"four_class": weak_acc_4, "binary": weak_acc_2},
        "disagreement_count": len(disagreements),
    }

    report_path = os.path.join(out_dir, "kappa_report.json")
    disagree_path = os.path.join(out_dir, "disagreement_cases.json")
    with open(report_path, "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)
    with open(disagree_path, "w", encoding="utf-8") as f:
        json.dump(disagreements, f, ensure_ascii=False, indent=2)
    print(f"\n[SAVED] 质控报告 -> {report_path} | 分歧复核清单 ({len(disagreements)} 条) -> {disagree_path}")


if __name__ == "__main__":
    main()
