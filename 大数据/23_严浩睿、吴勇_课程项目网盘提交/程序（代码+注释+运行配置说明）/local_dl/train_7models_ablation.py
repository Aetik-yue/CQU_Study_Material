# -*- coding: utf-8 -*-
"""
Steam 多语区游戏评论：Stage 4 本地 RTX 4060 跨范式多模型 5 组消融 & 贝叶斯口碑回填脚本
运行环境：本地 Python 3.11+（PyTorch 2.6 + CUDA 12.4 + LightGBM + scikit-learn）

功能（严格对齐交接文档 4.3 节与计划表 S4.1）：
1. 复现 Spark 六维清洗口径加载 371,097 条合并评论 + 游戏/CCU 维表（保留 ~367,646 条有效数据）；
2. 从弱监督训练池彻底隔离 100 条盲标 ID，以 86 条双人一致样本作为绝对零泄露 Human Gold 测试集；
3. 跑通 6 大跨范式基座（Sklearn LR / RandomForest / LightGBM / PyTorch TextCNN-TabFusion / BiGRU-Att-TabFusion / Transformer-TabFusion，预留 --macbert-model 扩展）× 5 组递进消融（G1 全特征 → G2 去时长 → G3 无时长无事后投票线上真实组 → G4 再去语区验证 language 增益 → G5 纯文本）；
4. 用训练好的零泄露 G3 TextCNN 模型在 RTX 4060 GPU 上全量推理 36.7 万条评论，输出 P_valid 回填贝叶斯置信脱水评分至 output/local_dl/debiased_backfill_overview.json。
"""

import argparse
import gzip
import json
import math
import pathlib
import pickle
import re
import time
import warnings

import jieba
import lightgbm as lgb
import numpy as np
import pandas as pd
import torch
import torch.nn as nn
from scipy.sparse import csr_matrix, hstack
from sklearn.decomposition import TruncatedSVD
from sklearn.ensemble import RandomForestClassifier
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, f1_score, precision_recall_fscore_support, roc_auc_score
from sklearn.model_selection import train_test_split
from sklearn.preprocessing import StandardScaler
from torch.utils.data import DataLoader, TensorDataset

warnings.filterwarnings("ignore", category=UserWarning)
jieba.setLogLevel(20)

# 动态解析项目根目录，确保代码迁移至任意路径均可直接运行
ROOT = pathlib.Path(__file__).resolve().parent.parent

VALID_LANGS = ["schinese", "english", "japanese", "koreana", "tchinese"]
CJK_LANGS = {"schinese", "tchinese", "japanese", "koreana"}
ZH_LANGS = {"schinese", "tchinese"}

BRAILLE_BOX_RE = re.compile(r"[\u2800-\u28ff\u2500-\u257f]")
REPEAT_SPAM_RE = re.compile(r"(.)\1{9,}")
PUNCT_SPACE_RE = re.compile(
    r"[\s\.,!?;:\"'`~@#\$%\^&\*\(\)\-_\+=\[\]\{\}\\|<>/，。！？；：“”‘’、（）《》【】—…·\u2800-\u28ff\u2500-\u257f]+"
)
EN_TOKEN_RE = re.compile(r"[a-zA-Z]{2,}")
EN_STOPWORDS = {
    "the", "and", "for", "that", "this", "with", "you", "are", "but", "not",
    "have", "was", "were", "they", "from", "can", "all", "just", "like", "out",
    "get", "one", "your", "when", "what", "will", "would", "there", "their",
    "its", "has", "had", "more", "about", "into", "some", "too", "very", "only",
    "even", "also", "because", "than", "much", "many", "really", "game", "games",
}

ACCT_COLS = [
    "author_num_reviews_log", "steam_purchase", "received_for_free",
    "written_during_early_access", "primarily_steam_deck", "refunded",
    "is_ascii_art_or_spam", "review_unit_len_log", "rel_unit_len",
]
LANG_COLS = [f"lang_{l}" for l in VALID_LANGS]
PLAYTIME_COLS = ["hours_at_review_log", "hours_forever_log", "post_hours_log"]
VOTE_COLS = ["votes_up_log", "votes_funny_log", "weighted_vote_score", "comment_count_log"]

ABLATION_CONFIG = {
    "G1_full": {"text": True, "acct": True, "lang": True, "playtime": True, "votes": True},
    "G2_no_playtime": {"text": True, "acct": True, "lang": True, "playtime": False, "votes": True},
    "G3_no_leak_with_lang": {"text": True, "acct": True, "lang": True, "playtime": False, "votes": False},
    "G4_no_leak_no_lang": {"text": True, "acct": True, "lang": False, "playtime": False, "votes": False},
    "G5_text_only": {"text": True, "acct": False, "lang": False, "playtime": False, "votes": False},
}


def seed_everything(seed=42):
    """固定 NumPy 与 PyTorch（含 CUDA）随机种子，确保多模型消融实验可复现。"""
    np.random.seed(seed)
    torch.manual_seed(seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(seed)


def load_blind_gold(path_a, path_b):
    """读取 A/B 双人背靠背盲标文件，提取全部盲标 ID（用于训练集隔离）与双人一致黄金集。"""
    def _load(p):
        obj = json.loads(pathlib.Path(p).read_text(encoding="utf-8"))
        return obj["items"] if isinstance(obj, dict) and "items" in obj else obj

    ma = {str(x["recommendationid"]): x.get("human_label") for x in _load(path_a)}
    mb = {str(x["recommendationid"]): x.get("human_label") for x in _load(path_b)}
    all_ids = set(ma.keys()) | set(mb.keys())
    gold_map = {}
    for rid in all_ids:
        la, lb = ma.get(rid), mb.get(rid)
        if la is not None and lb is not None and int(la) == int(lb):
            gold_map[rid] = int(la)
    return all_ids, gold_map


def clean_and_load_all(reviews_path, games_path, ccu_path):
    """按 spark_clean_qc.py 严格同款口径加载全量 37 万条 JSONL 并构建衍生特征。"""
    t0 = time.time()
    games_meta = {}
    with open(games_path, "r", encoding="utf-8") as f:
        for line in f:
            g = json.loads(line)
            games_meta[str(g["appid"])] = g

    ccu_meta = {}
    if pathlib.Path(ccu_path).exists():
        with open(ccu_path, "r", encoding="utf-8") as f:
            for line in f:
                c = json.loads(line)
                ccu_meta[str(c["appid"])] = int(c["player_count"])

    records = []
    opener = gzip.open if str(reviews_path).endswith(".gz") else open
    with opener(reviews_path, "rt", encoding="utf-8") as f:
        for line in f:
            r = json.loads(line)
            lang = r.get("language") or "unknown"
            if lang not in VALID_LANGS:
                continue
            ts_created = int(r.get("timestamp_created") or 0)
            pt_forever = int(r.get("playtime_forever") or 0)
            if ts_created <= 0 or pt_forever < 0:
                continue
            raw_pt_rev = r.get("playtime_at_review")
            pt_at_rev = int(raw_pt_rev) if raw_pt_rev is not None else pt_forever
            if pt_at_rev < 0:
                continue
            pt_forever = max(pt_forever, pt_at_rev)
            post_pt = max(0, pt_forever - pt_at_rev)

            txt = r.get("review_text") or ""
            art_hits = len(BRAILLE_BOX_RE.findall(txt))
            is_spam = (art_hits >= 3) or bool(REPEAT_SPAM_RE.search(txt))
            clean_txt = re.sub(r"\s+", " ", BRAILLE_BOX_RE.sub(" ", txt)).strip()
            if lang in CJK_LANGS:
                eff = PUNCT_SPACE_RE.sub("", clean_txt)
                ulen = len(eff)
            else:
                ulen = len(clean_txt.split()) if clean_txt else 0
            if ulen <= 0:
                continue

            last_played = int(r.get("author_last_played") or 0)
            churned = (post_pt <= 30) and (last_played > 0) and (last_played <= ts_created + 7 * 86400)
            try:
                wvs = float(r.get("weighted_vote_score") or 0.0)
            except Exception:
                wvs = 0.0

            records.append({
                "recommendationid": str(r["recommendationid"]),
                "appid": str(r["appid"]),
                "game_name": r.get("game_name") or "",
                "game_group": r.get("game_group") or "",
                "language": lang,
                "voted_up": bool(r.get("voted_up", False)),
                "clean_review_text": clean_txt,
                "is_ascii_art_or_spam": int(is_spam),
                "review_unit_len": int(ulen),
                "playtime_at_review": pt_at_rev,
                "playtime_forever": pt_forever,
                "post_review_playtime": post_pt,
                "is_churned": int(churned),
                "author_num_reviews": int(r.get("author_num_reviews") or 0),
                "steam_purchase": int(bool(r.get("steam_purchase", False))),
                "received_for_free": int(bool(r.get("received_for_free", False))),
                "written_during_early_access": int(bool(r.get("written_during_early_access", False))),
                "primarily_steam_deck": int(bool(r.get("primarily_steam_deck", False))),
                "refunded": int(bool(r.get("refunded", False))),
                "votes_up": int(r.get("votes_up") or 0),
                "votes_funny": int(r.get("votes_funny") or 0),
                "weighted_vote_score": wvs,
                "comment_count": int(r.get("comment_count") or 0),
            })

    df = pd.DataFrame(records)
    # 按语区 P50 长度归一化
    p50_map = df.groupby("language")["review_unit_len"].median().clip(lower=1.0).to_dict()
    df["rel_unit_len"] = df["review_unit_len"] / df["language"].map(p50_map)

    # 衍生结构化数值列
    df["hours_at_review"] = df["playtime_at_review"] / 60.0
    df["author_num_reviews_log"] = np.log1p(df["author_num_reviews"].clip(lower=0))
    df["review_unit_len_log"] = np.log1p(df["review_unit_len"].clip(lower=0))
    df["hours_at_review_log"] = np.log1p(df["hours_at_review"].clip(lower=0))
    df["hours_forever_log"] = np.log1p((df["playtime_forever"] / 60.0).clip(lower=0))
    df["post_hours_log"] = np.log1p((df["post_review_playtime"] / 60.0).clip(lower=0))
    df["votes_up_log"] = np.log1p(df["votes_up"].clip(lower=0))
    df["votes_funny_log"] = np.log1p(df["votes_funny"].clip(lower=0))
    df["comment_count_log"] = np.log1p(df["comment_count"].clip(lower=0))
    for l in VALID_LANGS:
        df[f"lang_{l}"] = (df["language"] == l).astype(np.float32)

    print(f"[LOAD] Cleaned rows={len(df):,} in {time.time() - t0:.2f}s | p50_map={p50_map}")
    return df, p50_map, games_meta, ccu_meta


def assign_weak_labels(df):
    """4 分类弱先验标注口径（严格一致）。"""
    c0 = (
        (df["is_ascii_art_or_spam"] == 1)
        | ((df["votes_funny"] >= 5) & (df["review_unit_len"] <= 25))
        | ((df["votes_funny"] >= 3) & (df["review_unit_len"] <= 10))
    )
    c1 = ((df["playtime_at_review"] <= 120) | (df["refunded"] == 1)) & (df["review_unit_len"] <= 15)
    c3 = (~df["voted_up"]) & (df["playtime_at_review"] >= 1800) & (df["review_unit_len"] >= 30)
    c2 = df["voted_up"] & (df["playtime_at_review"] >= 600) & (df["review_unit_len"] >= 40)

    labels = np.full(len(df), -1, dtype=np.int64)
    labels[c2.values] = 2
    labels[c3.values] = 3
    labels[c1.values] = 1
    labels[c0.values] = 0
    return labels


def tokenize_dual_track(text, lang):
    """双轨多语区轻量分词：中繁走 jieba 词级切分，英文走正则词干+去停用词，日韩走 2-gram 滑窗+英文补充。"""
    if not text:
        return []
    if lang in ZH_LANGS:
        return [w.strip().lower() for w in jieba.cut(text) if len(w.strip()) >= 2 and not w.strip().isdigit()][:96]
    if lang == "english":
        return ["en_" + m for m in EN_TOKEN_RE.findall(text.lower()) if m not in EN_STOPWORDS][:96]
    compact = re.sub(r"\s+", "", text.lower())
    prefix = "jp_" if lang == "japanese" else "kr_"
    toks = [prefix + compact[i:i + 2] for i in range(max(len(compact) - 1, 0))][:64]
    toks.extend("en_" + m for m in EN_TOKEN_RE.findall(text.lower()) if m not in EN_STOPWORDS)
    return toks[:96]


def encode_token_lists(texts, langs):
    """批量将（文本，语区）序列转换为 token 列表集合。"""
    return [tokenize_dual_track(t, l) for t, l in zip(texts, langs)]


def build_seq_vocab(token_lists, max_vocab=15000, min_freq=3):
    """基于训练集词频构建序列词表（0=<PAD>, 1=<UNK>），过滤低频噪声词。"""
    freq = {}
    for toks in token_lists:
        for w in toks:
            freq[w] = freq.get(w, 0) + 1
    sorted_words = sorted([kv for kv in freq.items() if kv[1] >= min_freq], key=lambda x: x[1], reverse=True)
    vocab = {"<PAD>": 0, "<UNK>": 1}
    for w, _ in sorted_words[:max_vocab - 2]:
        vocab[w] = len(vocab)
    return vocab


def tokens_to_seq_array(token_lists, vocab, max_len=128):
    """将变长 token 列表截断/填充为定长索引矩阵 (N, max_len)，供深度学习模型输入。"""
    arr = np.zeros((len(token_lists), max_len), dtype=np.int64)
    for i, toks in enumerate(token_lists):
        for j, w in enumerate(toks[:max_len]):
            arr[i, j] = vocab.get(w, 1)
    return arr


def get_tab_cols(grp_name):
    """根据消融实验组别（G1–G5）返回允许使用的结构化特征列，严格控制防泄露边界。"""
    cfg = ABLATION_CONFIG[grp_name]
    cols = []
    if cfg["acct"]:
        cols.extend(ACCT_COLS)
    if cfg["lang"]:
        cols.extend(LANG_COLS)
    if cfg["playtime"]:
        cols.extend(PLAYTIME_COLS)
    if cfg["votes"]:
        cols.extend(VOTE_COLS)
    return cols


def evaluate_predictions(y_true, y_pred, probs):
    """统一计算四分类指标（Acc / Macro-F1 / Weighted-F1 / 各类 F1）与有效评测二分类指标（Acc / F1 / ROC-AUC）。"""
    acc = float(accuracy_score(y_true, y_pred))
    macro_f1 = float(f1_score(y_true, y_pred, average="macro", zero_division=0))
    weighted_f1 = float(f1_score(y_true, y_pred, average="weighted", zero_division=0))
    _, _, f1_per, _ = precision_recall_fscore_support(y_true, y_pred, labels=[0, 1, 2, 3], zero_division=0)

    yt_b = np.isin(y_true, [2, 3]).astype(int)
    yp_b = np.isin(y_pred, [2, 3]).astype(int)
    pos_score = probs[:, 2] + probs[:, 3]
    bin_acc = float(accuracy_score(yt_b, yp_b))
    bin_f1 = float(f1_score(yt_b, yp_b, zero_division=0))
    try:
        bin_auc = float(roc_auc_score(yt_b, pos_score))
    except Exception:
        bin_auc = None

    return {
        "n": int(len(y_true)),
        "accuracy": round(acc, 4),
        "macro_f1": round(macro_f1, 4),
        "weighted_f1": round(weighted_f1, 4),
        "binary_accuracy": round(bin_acc, 4),
        "binary_f1": round(bin_f1, 4),
        "binary_roc_auc": round(bin_auc, 4) if bin_auc is not None else None,
        "per_class_f1": {str(c): round(float(f1_per[c]), 4) for c in range(4)},
    }


# -------------------- PyTorch Multi-Modal Text+Tabular Architectures --------------------

class TextCNNEncoder(nn.Module):
    """多尺度一维卷积文本编码器（kernel_sizes=2/3/4 + 最大池化），高效捕获短语级情感与吐槽模式。"""

    def __init__(self, vocab_size, embed_dim=128, num_filters=96, kernel_sizes=(2, 3, 4), pad_idx=0):
        super().__init__()
        self.embed = nn.Embedding(vocab_size, embed_dim, padding_idx=pad_idx)
        self.convs = nn.ModuleList([nn.Conv1d(embed_dim, num_filters, k) for k in kernel_sizes])
        self.out_dim = num_filters * len(kernel_sizes)

    def forward(self, seq_x):
        x = self.embed(seq_x).transpose(1, 2)  # (B, E, L)
        pooled = [torch.relu(conv(x)).max(dim=2).values for conv in self.convs]
        return torch.cat(pooled, dim=1)


class BiGRUAttentionEncoder(nn.Module):
    """双向 GRU + 掩码自注意力文本编码器，聚焦长评论中关键转折与核心痛点句。"""

    def __init__(self, vocab_size, embed_dim=128, hidden_dim=96, pad_idx=0):
        super().__init__()
        self.embed = nn.Embedding(vocab_size, embed_dim, padding_idx=pad_idx)
        self.gru = nn.GRU(embed_dim, hidden_dim, batch_first=True, bidirectional=True)
        self.att_proj = nn.Linear(hidden_dim * 2, 1)
        self.out_dim = hidden_dim * 2

    def forward(self, seq_x):
        mask = (seq_x != 0)
        x = self.embed(seq_x)
        out, _ = self.gru(x)  # (B, L, 2H)
        scores = self.att_proj(torch.tanh(out)).squeeze(-1)
        scores = scores.masked_fill(~mask, -1e4)
        weights = torch.softmax(scores, dim=1).unsqueeze(-1)
        return (out * weights).sum(dim=1)


class TransformerTabEncoder(nn.Module):
    """双层轻量化 Transformer 文本编码器（可学习位置编码 + 有效位均值池化）。"""

    def __init__(self, vocab_size, embed_dim=128, max_len=128, pad_idx=0):
        super().__init__()
        self.embed = nn.Embedding(vocab_size, embed_dim, padding_idx=pad_idx)
        self.pos_emb = nn.Embedding(max_len, embed_dim)
        enc_layer = nn.TransformerEncoderLayer(
            d_model=embed_dim, nhead=4, dim_feedforward=256, dropout=0.2, batch_first=True, activation="gelu"
        )
        self.encoder = nn.TransformerEncoder(enc_layer, num_layers=2)
        self.out_dim = embed_dim

    def forward(self, seq_x):
        bsz, seq_len = seq_x.shape
        pos = torch.arange(seq_len, device=seq_x.device).unsqueeze(0).expand(bsz, seq_len)
        pad_mask = (seq_x == 0)
        x = self.embed(seq_x) + self.pos_emb(pos)
        out = self.encoder(x, src_key_padding_mask=pad_mask)
        valid = (~pad_mask).float().unsqueeze(-1)
        denom = valid.sum(dim=1).clamp(min=1.0)
        return (out * valid).sum(dim=1) / denom


class NeuralTabFusionModel(nn.Module):
    """文本深度编码器与结构化表格特征 MLP 晚融合（Late Fusion）四分类架构。"""

    def __init__(self, text_encoder, tab_dim, num_classes=4, dropout=0.3):
        super().__init__()
        self.text_encoder = text_encoder
        self.tab_dim = tab_dim
        if tab_dim > 0:
            self.tab_mlp = nn.Sequential(
                nn.Linear(tab_dim, 64),
                nn.BatchNorm1d(64),
                nn.GELU(),
                nn.Dropout(0.15),
            )
            fusion_dim = text_encoder.out_dim + 64
        else:
            self.tab_mlp = None
            fusion_dim = text_encoder.out_dim

        self.head = nn.Sequential(
            nn.Dropout(dropout),
            nn.Linear(fusion_dim, 128),
            nn.GELU(),
            nn.Dropout(dropout * 0.5),
            nn.Linear(128, num_classes),
        )

    def forward(self, seq_x, tab_x):
        t_feat = self.text_encoder(seq_x)
        if self.tab_mlp is not None:
            s_feat = self.tab_mlp(tab_x)
            comb = torch.cat([t_feat, s_feat], dim=1)
        else:
            comb = t_feat
        return self.head(comb)


@torch.no_grad()
def predict_torch_batched(model, seq_arr, tab_arr, device, batch_size=512, use_bf16=False):
    """分批执行 PyTorch GPU/CPU 推理（可选 BF16 混合精度加速），返回四分类概率矩阵。"""
    model.eval()
    probs_list = []
    n = len(seq_arr)
    for start in range(0, n, batch_size):
        end = min(start + batch_size, n)
        bx = torch.from_numpy(seq_arr[start:end]).to(device, non_blocking=True)
        bt = torch.from_numpy(tab_arr[start:end]).to(device, non_blocking=True) if tab_arr is not None else torch.zeros((end - start, 1), device=device)
        if use_bf16 and device.type == "cuda":
            with torch.amp.autocast("cuda", dtype=torch.bfloat16):
                logits = model(bx, bt)
        else:
            logits = model(bx, bt)
        probs_list.append(torch.softmax(logits.float(), dim=1).cpu().numpy())
    return np.vstack(probs_list)


def train_and_eval_torch_model(
    arch_name,
    encoder_builder,
    vocab_size,
    seq_tr, tab_tr, y_tr,
    seq_te, tab_te, y_te,
    seq_gd, tab_gd, y_gd,
    device,
    epochs=6,
    batch_size=256,
    lr=1.8e-3,
):
    tab_dim = tab_tr.shape[1] if tab_tr is not None else 0
    encoder = encoder_builder(vocab_size)
    model = NeuralTabFusionModel(encoder, tab_dim=tab_dim).to(device)
    use_bf16 = device.type == "cuda" and torch.cuda.is_bf16_supported()

    if tab_dim > 0:
        ds = TensorDataset(torch.from_numpy(seq_tr), torch.from_numpy(tab_tr), torch.from_numpy(y_tr))
    else:
        ds = TensorDataset(torch.from_numpy(seq_tr), torch.zeros((len(y_tr), 1), dtype=torch.float32), torch.from_numpy(y_tr))
    loader = DataLoader(ds, batch_size=batch_size, shuffle=True, pin_memory=(device.type == "cuda"))

    optimizer = torch.optim.AdamW(model.parameters(), lr=lr, weight_decay=1e-4)
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, T_max=epochs)
    criterion = nn.CrossEntropyLoss()

    t0 = time.time()
    model.train()
    for _ in range(epochs):
        for bx, bt, by in loader:
            bx = bx.to(device, non_blocking=True)
            bt = bt.to(device, non_blocking=True)
            by = by.to(device, non_blocking=True)
            optimizer.zero_grad(set_to_none=True)
            if use_bf16:
                with torch.amp.autocast("cuda", dtype=torch.bfloat16):
                    logits = model(bx, bt)
                    loss = criterion(logits, by)
            else:
                logits = model(bx, bt)
                loss = criterion(logits, by)
            loss.backward()
            torch.nn.utils.clip_grad_norm_(model.parameters(), 2.0)
            optimizer.step()
        scheduler.step()
    if device.type == "cuda":
        torch.cuda.synchronize()
    train_sec = round(time.time() - t0, 2)

    ti = time.time()
    p_te = predict_torch_batched(model, seq_te, tab_te, device, use_bf16=use_bf16)
    if device.type == "cuda":
        torch.cuda.synchronize()
    infer_ms = round((time.time() - ti) * 1000.0 / max(len(y_te), 1), 4)

    p_gd = predict_torch_batched(model, seq_gd, tab_gd, device, use_bf16=use_bf16)

    m_te = evaluate_predictions(y_te, p_te.argmax(axis=1), p_te)
    m_te["infer_ms_per_sample"] = infer_ms
    m_gd = evaluate_predictions(y_gd, p_gd.argmax(axis=1), p_gd)

    return model, {
        "model": arch_name,
        "train_seconds": train_sec,
        "weak_test": m_te,
        "gold_human": m_gd,
    }


def compute_bayesian_backfill(df, p_valid_arr, games_meta, ccu_meta):
    """使用零泄露 G3 TextCNN GPU 推理输出的真实 P_valid(x_i) 精确回填 29 款游戏贝叶斯脱水评分。"""
    work = df[["appid", "game_name", "game_group", "language", "voted_up", "hours_at_review",
               "steam_purchase", "received_for_free", "is_ascii_art_or_spam", "refunded",
               "playtime_at_review", "is_churned"]].copy()
    work["p_valid"] = np.clip(p_valid_arr, 0.05, 0.99)
    alpha = np.where(work["received_for_free"].values == 1, 0.55,
            np.where(work["steam_purchase"].values == 1, 1.0, 0.75))
    beta = np.where(work["is_ascii_art_or_spam"].values == 1, 0.10, 1.0)
    time_factor = np.maximum(np.log2(1.0 + np.minimum(work["hours_at_review"].values, 500.0)), 0.25)
    y_val = work["voted_up"].values.astype(np.float64)

    work["w_i"] = work["p_valid"].values * time_factor * alpha * beta
    work["wy_i"] = work["w_i"] * y_val
    work["is_hc_neg"] = ((work["playtime_at_review"].values >= 1800) & (~work["voted_up"].values)).astype(np.int64)

    mu_0 = float(y_val.mean())
    m_prior = 20.0

    # 按游戏聚合
    gl = work.groupby(["appid", "language"], as_index=False).agg(
        cnt=("voted_up", "count"),
        sum_w=("w_i", "sum"),
        sum_wy=("wy_i", "sum"),
    )
    gl["deb_pos"] = (10.0 * mu_0 + gl["sum_wy"]) / (10.0 + gl["sum_w"])
    balanced = gl[gl["cnt"] >= 30].groupby("appid")["deb_pos"].mean().to_dict()

    g_agg = work.groupby("appid", as_index=False).agg(
        game_name=("game_name", "first"),
        game_group=("game_group", "first"),
        total_reviews=("voted_up", "count"),
        raw_pos_rate=("voted_up", "mean"),
        sum_w=("w_i", "sum"),
        sum_wy=("wy_i", "sum"),
        hardcore_neg_count=("is_hc_neg", "sum"),
        refunded_count=("refunded", "sum"),
        churn_rate=("is_churned", "mean"),
    )

    rows = []
    for _, r in g_agg.iterrows():
        aid = str(r["appid"])
        meta = games_meta.get(aid, {})
        raw_p = float(r["raw_pos_rate"])
        deb_p = float((m_prior * mu_0 + r["sum_wy"]) / (m_prior + r["sum_w"]))
        mc = meta.get("metacritic_score")
        gap_mc = round(deb_p * 100.0 - int(mc), 2) if mc is not None and int(mc) > 0 else None
        bal_p = float(balanced.get(aid, deb_p))
        rows.append({
            "appid": aid,
            "game_name": meta.get("name") or r["game_name"],
            "game_group": meta.get("game_group") or r["game_group"],
            "total_reviews": int(r["total_reviews"]),
            "raw_pos_rate": round(raw_p, 4),
            "debiased_pos_rate": round(deb_p, 4),
            "balanced_cross_lang_pos_rate": round(bal_p, 4),
            "metacritic_score": int(mc) if mc is not None else None,
            "gap_debiased_vs_raw": round(deb_p - raw_p, 4),
            "gap_player_vs_mc": gap_mc,
            "hardcore_neg_count": int(r["hardcore_neg_count"]),
            "refunded_count": int(r["refunded_count"]),
            "churn_rate": round(float(r["churn_rate"]), 4),
            "ccu_snapshot": ccu_meta.get(aid),
            "is_free": 1 if meta.get("is_free") else 0,
            "price_cny": meta.get("price_final_cny"),
            "game_genres": ",".join(meta.get("genres") or [])[:250],
            "is_model_backfilled": 1,
        })

    rows.sort(key=lambda x: abs(x["gap_debiased_vs_raw"]), reverse=True)
    return rows, round(mu_0, 4)


def identity_fn(x):
    return x


def main():
    parser = argparse.ArgumentParser(description="Steam Reviews Stage 4 RTX 4060 6+Model Ablation & Backfill")
    parser.add_argument("--reviews-path", default=str(ROOT / "data" / "merged" / "ods_reviews_all.jsonl"))
    parser.add_argument("--games-path", default=str(ROOT / "data" / "merged" / "dim_games_all.jsonl"))
    parser.add_argument("--ccu-path", default=str(ROOT / "data" / "merged" / "dim_ccu_all.jsonl"))
    parser.add_argument("--blind-a", default=str(ROOT / "data" / "blind_label" / "blind_100_for_A.json"))
    parser.add_argument("--blind-b", default=str(ROOT / "data" / "blind_label" / "blind_100_for_B.json"))
    parser.add_argument("--out-dir", default=str(ROOT / "output" / "local_dl"))
    parser.add_argument("--ckpt-dir", default=str(ROOT / "local_dl" / "checkpoints"))
    parser.add_argument("--train-limit", type=int, default=48000)
    parser.add_argument("--epochs", type=int, default=6)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--macbert-model", default="", help="可选：本地/HF预训练模型名，如 hfl/chinese-macbert-base")
    args = parser.parse_args()

    seed_everything(args.seed)
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    print(f"[DEVICE] {device}" + (f" ({torch.cuda.get_device_name(0)})" if device.type == "cuda" else ""))

    out_dir = pathlib.Path(args.out_dir)
    ckpt_dir = pathlib.Path(args.ckpt_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    ckpt_dir.mkdir(parents=True, exist_ok=True)

    all_blind_ids, gold_map = load_blind_gold(args.blind_a, args.blind_b)
    df, p50_map, games_meta, ccu_meta = clean_and_load_all(args.reviews_path, args.games_path, args.ccu_path)

    # 1. 分离零泄露盲标金标集 vs 弱监督池
    gold_df = df[df["recommendationid"].isin(gold_map.keys())].copy()
    gold_df["label"] = gold_df["recommendationid"].map(gold_map).astype(np.int64)

    pool_df = df[~df["recommendationid"].isin(all_blind_ids)].copy()
    pool_df["label"] = assign_weak_labels(pool_df)
    pool_df = pool_df[pool_df["label"] >= 0].copy()

    per_cls = max(args.train_limit // 4, 1000)
    sampled_parts = []
    for c in (0, 1, 2, 3):
        sub = pool_df[pool_df["label"] == c]
        if len(sub) > per_cls:
            sub = sub.sample(n=per_cls, random_state=args.seed)
        sampled_parts.append(sub)
    sampled_df = pd.concat(sampled_parts, ignore_index=True)

    train_df, test_df = train_test_split(
        sampled_df, test_size=0.2, stratify=sampled_df["label"], random_state=args.seed
    )
    train_df = train_df.reset_index(drop=True)
    test_df = test_df.reset_index(drop=True)
    gold_df = gold_df.reset_index(drop=True)

    print(f"[SPLIT] train={len(train_df):,}, weak_test={len(test_df):,}, gold_human={len(gold_df)} (blind_excluded={len(all_blind_ids)})")

    # 2. 分词与严格 Fit-on-Train 特征编码
    t_tok = time.time()
    tok_tr = encode_token_lists(train_df["clean_review_text"].tolist(), train_df["language"].tolist())
    tok_te = encode_token_lists(test_df["clean_review_text"].tolist(), test_df["language"].tolist())
    tok_gd = encode_token_lists(gold_df["clean_review_text"].tolist(), gold_df["language"].tolist())
    print(f"[TOK] Tokenized train/test/gold in {time.time() - t_tok:.2f}s")

    tfidf = TfidfVectorizer(
        tokenizer=identity_fn, preprocessor=identity_fn, token_pattern=None,
        max_features=4000, min_df=5, sublinear_tf=True,
    )
    X_txt_tr = tfidf.fit_transform(tok_tr)
    X_txt_te = tfidf.transform(tok_te)
    X_txt_gd = tfidf.transform(tok_gd)

    svd = TruncatedSVD(n_components=128, random_state=args.seed)
    X_svd_tr = svd.fit_transform(X_txt_tr).astype(np.float32)
    X_svd_te = svd.transform(X_txt_te).astype(np.float32)
    X_svd_gd = svd.transform(X_txt_gd).astype(np.float32)

    seq_vocab = build_seq_vocab(tok_tr, max_vocab=15000, min_freq=3)
    seq_tr = tokens_to_seq_array(tok_tr, seq_vocab, max_len=128)
    seq_te = tokens_to_seq_array(tok_te, seq_vocab, max_len=128)
    seq_gd = tokens_to_seq_array(tok_gd, seq_vocab, max_len=128)

    y_tr = train_df["label"].values.astype(np.int64)
    y_te = test_df["label"].values.astype(np.int64)
    y_gd = gold_df["label"].values.astype(np.int64)

    # 结构化数值特征按需取子集与标准化
    all_tab_cols = ACCT_COLS + LANG_COLS + PLAYTIME_COLS + VOTE_COLS
    scaler_full = StandardScaler()
    scaler_full.fit(train_df[all_tab_cols].values.astype(np.float32))
    col_idx = {c: i for i, c in enumerate(all_tab_cols)}

    def _get_scaled_tab(split_df, cols):
        if not cols:
            return None
        raw_full = scaler_full.transform(split_df[all_tab_cols].values.astype(np.float32))
        idxs = [col_idx[c] for c in cols]
        return np.ascontiguousarray(raw_full[:, idxs], dtype=np.float32)

    experiments = []
    lgbm_g3_bundle = None
    textcnn_g3_state = None
    textcnn_g3_tab_cols = None

    # 3. Sklearn LogisticRegression (G1, G3, G4, G5)
    for grp in ["G1_full", "G3_no_leak_with_lang", "G4_no_leak_no_lang", "G5_text_only"]:
        cols = get_tab_cols(grp)
        t_tr = _get_scaled_tab(train_df, cols)
        t_te = _get_scaled_tab(test_df, cols)
        t_gd = _get_scaled_tab(gold_df, cols)
        Xtr = hstack([X_txt_tr, csr_matrix(t_tr)]) if t_tr is not None else X_txt_tr
        Xte = hstack([X_txt_te, csr_matrix(t_te)]) if t_te is not None else X_txt_te
        Xgd = hstack([X_txt_gd, csr_matrix(t_gd)]) if t_gd is not None else X_txt_gd

        t0 = time.time()
        clf = LogisticRegression(max_iter=600, C=1.5)
        clf.fit(Xtr, y_tr)
        tr_sec = round(time.time() - t0, 2)
        ti = time.time()
        p_te = clf.predict_proba(Xte)
        inf_ms = round((time.time() - ti) * 1000.0 / len(y_te), 4)
        p_gd = clf.predict_proba(Xgd)
        m_te = evaluate_predictions(y_te, p_te.argmax(axis=1), p_te)
        m_te["infer_ms_per_sample"] = inf_ms
        m_gd = evaluate_predictions(y_gd, p_gd.argmax(axis=1), p_gd)
        experiments.append({"model": "Sklearn_LogisticRegression", "group": grp, "train_seconds": tr_sec, "weak_test": m_te, "gold_human": m_gd})
        print(f"[LR {grp}] weak_F1={m_te['macro_f1']} gold_F1={m_gd['macro_f1']} gold_AUC={m_gd['binary_roc_auc']}")

    # 4. Sklearn RandomForest (G1, G3 on SVD128 + structured)
    for grp in ["G1_full", "G3_no_leak_with_lang"]:
        cols = get_tab_cols(grp)
        t_tr, t_te, t_gd = _get_scaled_tab(train_df, cols), _get_scaled_tab(test_df, cols), _get_scaled_tab(gold_df, cols)
        Xtr = np.hstack([X_svd_tr, t_tr]) if t_tr is not None else X_svd_tr
        Xte = np.hstack([X_svd_te, t_te]) if t_te is not None else X_svd_te
        Xgd = np.hstack([X_svd_gd, t_gd]) if t_gd is not None else X_svd_gd

        t0 = time.time()
        rf = RandomForestClassifier(n_estimators=160, max_depth=16, n_jobs=-1, random_state=args.seed)
        rf.fit(Xtr, y_tr)
        tr_sec = round(time.time() - t0, 2)
        ti = time.time()
        p_te = rf.predict_proba(Xte)
        inf_ms = round((time.time() - ti) * 1000.0 / len(y_te), 4)
        p_gd = rf.predict_proba(Xgd)
        m_te = evaluate_predictions(y_te, p_te.argmax(axis=1), p_te)
        m_te["infer_ms_per_sample"] = inf_ms
        m_gd = evaluate_predictions(y_gd, p_gd.argmax(axis=1), p_gd)
        experiments.append({"model": "Sklearn_RandomForest_SVD128", "group": grp, "train_seconds": tr_sec, "weak_test": m_te, "gold_human": m_gd})
        print(f"[RF {grp}] weak_F1={m_te['macro_f1']} gold_F1={m_gd['macro_f1']} gold_AUC={m_gd['binary_roc_auc']}")

    # 5. LightGBM (ALL 5 groups G1~G5)
    for grp in ["G1_full", "G2_no_playtime", "G3_no_leak_with_lang", "G4_no_leak_no_lang", "G5_text_only"]:
        cols = get_tab_cols(grp)
        t_tr, t_te, t_gd = _get_scaled_tab(train_df, cols), _get_scaled_tab(test_df, cols), _get_scaled_tab(gold_df, cols)
        Xtr = np.hstack([X_svd_tr, t_tr]) if t_tr is not None else X_svd_tr
        Xte = np.hstack([X_svd_te, t_te]) if t_te is not None else X_svd_te
        Xgd = np.hstack([X_svd_gd, t_gd]) if t_gd is not None else X_svd_gd

        t0 = time.time()
        gbm = lgb.LGBMClassifier(
            objective="multiclass", num_class=4, n_estimators=250, learning_rate=0.06,
            num_leaves=31, subsample_for_bin=50000, n_jobs=-1, random_state=args.seed, verbose=-1
        )
        gbm.fit(Xtr, y_tr)
        tr_sec = round(time.time() - t0, 2)
        ti = time.time()
        p_te = gbm.predict_proba(Xte)
        inf_ms = round((time.time() - ti) * 1000.0 / len(y_te), 4)
        p_gd = gbm.predict_proba(Xgd)
        m_te = evaluate_predictions(y_te, p_te.argmax(axis=1), p_te)
        m_te["infer_ms_per_sample"] = inf_ms
        m_gd = evaluate_predictions(y_gd, p_gd.argmax(axis=1), p_gd)
        experiments.append({"model": "LightGBM", "group": grp, "train_seconds": tr_sec, "weak_test": m_te, "gold_human": m_gd})
        print(f"[LGBM {grp}] weak_F1={m_te['macro_f1']} gold_F1={m_gd['macro_f1']} gold_AUC={m_gd['binary_roc_auc']}")
        if grp == "G3_no_leak_with_lang":
            lgbm_g3_bundle = {"model": gbm, "tfidf": tfidf, "svd": svd, "scaler": scaler_full, "all_tab_cols": all_tab_cols, "tab_cols": cols, "p50_map": p50_map}

    # 6. PyTorch RTX 4060 Models: TextCNN (G1~G5), BiGRU-Attention (G1, G3, G4, G5), Transformer-Encoder (G1, G3)
    neural_runs = [
        ("PyTorch_TextCNN_TabFusion", lambda vs: TextCNNEncoder(vs), ["G1_full", "G2_no_playtime", "G3_no_leak_with_lang", "G4_no_leak_no_lang", "G5_text_only"]),
        ("PyTorch_BiGRU_Attention_TabFusion", lambda vs: BiGRUAttentionEncoder(vs), ["G1_full", "G3_no_leak_with_lang", "G4_no_leak_no_lang", "G5_text_only"]),
        ("PyTorch_Transformer_TabFusion", lambda vs: TransformerTabEncoder(vs), ["G1_full", "G3_no_leak_with_lang"]),
    ]

    for arch_name, builder, grp_list in neural_runs:
        for grp in grp_list:
            cols = get_tab_cols(grp)
            t_tr, t_te, t_gd = _get_scaled_tab(train_df, cols), _get_scaled_tab(test_df, cols), _get_scaled_tab(gold_df, cols)
            mdl, res = train_and_eval_torch_model(
                arch_name, builder, len(seq_vocab),
                seq_tr, t_tr, y_tr, seq_te, t_te, y_te, seq_gd, t_gd, y_gd,
                device=device, epochs=args.epochs, batch_size=256,
            )
            res["group"] = grp
            experiments.append(res)
            print(f"[{arch_name} {grp}] weak_F1={res['weak_test']['macro_f1']} gold_F1={res['gold_human']['macro_f1']} gold_AUC={res['gold_human']['binary_roc_auc']}")
            if arch_name == "PyTorch_TextCNN_TabFusion" and grp == "G3_no_leak_with_lang":
                textcnn_g3_state = {k: v.cpu() for k, v in mdl.state_dict().items()}
                textcnn_g3_tab_cols = cols
            del mdl
            if device.type == "cuda":
                torch.cuda.empty_cache()

    # 保存 G3 模型本地检查点
    if lgbm_g3_bundle is not None:
        with open(ckpt_dir / "lgbm_g3_bundle.pkl", "wb") as f:
            pickle.dump(lgbm_g3_bundle, f)
    if textcnn_g3_state is not None:
        torch.save({
            "state_dict": textcnn_g3_state,
            "vocab": seq_vocab,
            "tab_cols": textcnn_g3_tab_cols,
            "all_tab_cols": all_tab_cols,
            "scaler_mean": scaler_full.mean_,
            "scaler_scale": scaler_full.scale_,
            "p50_map": p50_map,
        }, ckpt_dir / "textcnn_g3_bundle.pt")

    # 7. 使用最优实时零泄露模型 PyTorch_TextCNN_TabFusion (G3) 对全量 36.7 万条评论 GPU 推理并回填贝叶斯评分
    print("[BACKFILL] Running batched GPU inference over all cleaned reviews...")
    t_inf0 = time.time()
    all_toks = encode_token_lists(df["clean_review_text"].tolist(), df["language"].tolist())
    all_seq = tokens_to_seq_array(all_toks, seq_vocab, max_len=128)
    all_tab = _get_scaled_tab(df, textcnn_g3_tab_cols)

    infer_model = NeuralTabFusionModel(TextCNNEncoder(len(seq_vocab)), tab_dim=len(textcnn_g3_tab_cols)).to(device)
    infer_model.load_state_dict({k: v.to(device) for k, v in textcnn_g3_state.items()})
    use_bf16 = device.type == "cuda" and torch.cuda.is_bf16_supported()
    all_probs = predict_torch_batched(infer_model, all_seq, all_tab, device, batch_size=1024, use_bf16=use_bf16)
    p_valid_all = all_probs[:, 2] + all_probs[:, 3]
    print(f"[BACKFILL] Scored {len(df):,} reviews in {time.time() - t_inf0:.2f}s on {device}")

    backfill_rows, mu_0 = compute_bayesian_backfill(df, p_valid_all, games_meta, ccu_meta)
    (out_dir / "debiased_backfill_overview.json").write_text(
        json.dumps(backfill_rows, ensure_ascii=False, indent=2), encoding="utf-8"
    )

    # 汇总 G3 vs G4 跨语区净增益
    lang_gains = {}
    by_model_grp = {(r["model"], r["group"]): r for r in experiments}
    for m_name in ["Sklearn_LogisticRegression", "LightGBM", "PyTorch_TextCNN_TabFusion", "PyTorch_BiGRU_Attention_TabFusion"]:
        g3 = by_model_grp.get((m_name, "G3_no_leak_with_lang"))
        g4 = by_model_grp.get((m_name, "G4_no_leak_no_lang"))
        if g3 and g4:
            lang_gains[m_name] = {
                "weak_macro_f1_delta": round(g3["weak_test"]["macro_f1"] - g4["weak_test"]["macro_f1"], 4),
                "gold_macro_f1_delta": round(g3["gold_human"]["macro_f1"] - g4["gold_human"]["macro_f1"], 4),
                "gold_acc_delta": round(g3["gold_human"]["accuracy"] - g4["gold_human"]["accuracy"], 4),
            }

    report = {
        "device": str(device),
        "gpu_name": torch.cuda.get_device_name(0) if device.type == "cuda" else "cpu",
        "dataset": {
            "total_cleaned": int(len(df)),
            "train_rows": int(len(train_df)),
            "weak_test_rows": int(len(test_df)),
            "gold_human_rows": int(len(gold_df)),
            "blind_excluded_ids": int(len(all_blind_ids)),
            "mu_0": mu_0,
        },
        "lang_gains_G3_minus_G4": lang_gains,
        "experiments": experiments,
    }
    (out_dir / "ablation_7models_report.json").write_text(
        json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    print(f"[DONE] Saved reports to {out_dir}")


if __name__ == "__main__":
    main()
