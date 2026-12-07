# -*- coding: utf-8 -*-
"""
Steam 多语区游戏评论：Stage 3 分布式 MLlib 四分类、5 组消融实验与可解释权重导出脚本
严格适配云端集群环境：Spark 2.4.4 + Hadoop 2.8.5 + Python 3.6.8 (Worker 1g, jieba 0.42.1, numpy 1.19.5)

核心亮点（严格对齐交接文档第 4.3 节与课件 8.1/8.3）：
1. 隔离 100 条盲标样本防数据泄露：从弱监督训练池彻底剔除盲标 recommendationid，并以双人全票一致样本作为独立 Gold 测试集；
2. 跨语区双轨分词：mapPartitions 懒加载 jieba 切分简中/繁中，轻量正则+停用词切分英文，适配日/韩语字符与 2-gram；
3. CountVectorizer(2500)+IDF 可逆词表 + ChiSqSelector(250) 防 1g Worker OOM；
4. 3 大 Spark 分布式模型对比：LogisticRegression vs RandomForestClassifier vs OneVsRest(GBTClassifier)；
5. 5 组递进防泄露消融实验（G1 全特征 → G2 去时长 → G3 无时长+无事后投票线上真实组 → G4 再去语区验证 language 净增益 → G5 纯文本）；
6. 导出 G5 Top-10 正负关键词与 G3 轻量推理 JSON 供 Stage 5 Flask API (<150ms) 无 SparkSession 部署。
"""

import argparse
import json
import math
import os
import re
import time


EN_STOPWORDS = set([
    "the", "and", "for", "that", "this", "with", "you", "are", "but", "not",
    "have", "was", "were", "they", "from", "can", "all", "just", "like", "out",
    "get", "one", "your", "when", "what", "will", "would", "there", "their",
    "its", "has", "had", "more", "about", "into", "some", "too", "very", "only",
    "even", "also", "because", "than", "much", "many", "really", "game", "games",
])

CJK_LANGS = set(["schinese", "tchinese"])
EN_TOKEN_RE = re.compile(r"[a-zA-Z]{2,}")


def load_blind_gold(file_a, file_b):
    """读取 A/B 双人盲标文件，返回 (all_blind_ids_set, gold_map_recid_to_label)。"""
    def _load_list(path):
        with open(path, "r", encoding="utf-8") as f:
            obj = json.load(f)
        if isinstance(obj, dict) and isinstance(obj.get("items"), list):
            return obj["items"]
        if isinstance(obj, list):
            return obj
        raise ValueError("Unsupported blind label structure: {0}".format(path))

    items_a = _load_list(file_a)
    items_b = _load_list(file_b)
    map_a = dict((str(x["recommendationid"]), x.get("human_label")) for x in items_a)
    map_b = dict((str(x["recommendationid"]), x.get("human_label")) for x in items_b)

    all_ids = set(map_a.keys()) | set(map_b.keys())
    gold_map = {}
    for rid in all_ids:
        la = map_a.get(rid)
        lb = map_b.get(rid)
        if la is not None and lb is not None and int(la) == int(lb):
            gold_map[rid] = int(la)
    return all_ids, gold_map


def tokenize_text_single(text, lang, jieba_mod=None):
    """单条评论跨语区双轨分词，供 mapPartitions 与单元测试复用。"""
    if not text:
        return []
    txt = text.strip()
    if not txt:
        return []

    if lang in CJK_LANGS and jieba_mod is not None:
        toks = []
        for w in jieba_mod.cut(txt):
            ws = w.strip().lower()
            if len(ws) >= 2 and not ws.isdigit():
                toks.append(ws)
        return toks[:80]

    if lang == "english":
        toks = []
        for m in EN_TOKEN_RE.findall(txt.lower()):
            if m not in EN_STOPWORDS:
                toks.append("en_" + m)
        return toks[:80]

    # 日文/韩文或兜底：取有效非空字符 2-gram + 英文词
    compact = re.sub(r"\s+", "", txt.lower())
    toks = []
    prefix = "jp_" if lang == "japanese" else ("kr_" if lang == "koreana" else "tx_")
    for i in range(0, max(len(compact) - 1, 0)):
        toks.append(prefix + compact[i:i + 2])
        if len(toks) >= 60:
            break
    for m in EN_TOKEN_RE.findall(txt.lower()):
        if m not in EN_STOPWORDS:
            toks.append("en_" + m)
    return toks[:80]


def tokenize_partition(rows_iter):
    """Spark RDD mapPartitions 懒加载 jieba，避免每行重复初始化词典。"""
    import jieba
    jieba.setLogLevel(20)
    for row in rows_iter:
        toks = tokenize_text_single(row["clean_review_text"], row["language"], jieba_mod=jieba)
        yield (str(row["recommendationid"]), toks)


def compute_binary_roc_auc(y_true_bin, y_score_bin):
    """纯 Python 梯形法则计算二分类 ROC-AUC（严格处理全 0/全 1 及并列得分）。"""
    n = len(y_true_bin)
    if n == 0 or len(y_score_bin) != n:
        return None
    n_pos = sum(1 for y in y_true_bin if y == 1)
    n_neg = n - n_pos
    if n_pos == 0 or n_neg == 0:
        return None

    pairs = sorted(zip(y_score_bin, y_true_bin), key=lambda x: x[0], reverse=True)
    tp = 0
    fp = 0
    prev_tp = 0
    prev_fp = 0
    auc = 0.0
    prev_score = None

    for score, label in pairs:
        if prev_score is not None and score != prev_score:
            auc += (fp - prev_fp) * (tp + prev_tp) / 2.0
            prev_tp = tp
            prev_fp = fp
        if label == 1:
            tp += 1
        else:
            fp += 1
        prev_score = score

    auc += (fp - prev_fp) * (tp + prev_tp) / 2.0
    return round(auc / float(n_pos * n_neg), 4)


def compute_multiclass_and_binary_metrics(y_true, y_pred, y_pos_score=None, classes=(0, 1, 2, 3)):
    """纯 Python 计算多分类 Accuracy / Macro-F1 / Weighted-F1 / 各类明细，以及 {2,3} vs {0,1} 二分类 AUC。"""
    n = len(y_true)
    if n == 0:
        return {"n": 0, "accuracy": 0.0, "macro_f1": 0.0, "weighted_f1": 0.0}

    correct = sum(1 for a, b in zip(y_true, y_pred) if int(a) == int(b))
    acc = float(correct) / float(n)

    per_class = {}
    f1_list = []
    weighted_sum = 0.0
    for c in classes:
        tp = sum(1 for a, b in zip(y_true, y_pred) if int(a) == c and int(b) == c)
        fp = sum(1 for a, b in zip(y_true, y_pred) if int(a) != c and int(b) == c)
        fn = sum(1 for a, b in zip(y_true, y_pred) if int(a) == c and int(b) != c)
        support = tp + fn
        prec = float(tp) / float(tp + fp) if (tp + fp) > 0 else 0.0
        rec = float(tp) / float(support) if support > 0 else 0.0
        f1 = (2.0 * prec * rec / (prec + rec)) if (prec + rec) > 0 else 0.0
        per_class[str(c)] = {
            "support": support,
            "precision": round(prec, 4),
            "recall": round(rec, 4),
            "f1": round(f1, 4),
        }
        f1_list.append(f1)
        weighted_sum += f1 * support

    # 二分类映射：{2,3} -> 1 (高价值), {0,1} -> 0 (噪声/浅评)
    y_true_b = [1 if int(y) in (2, 3) else 0 for y in y_true]
    y_pred_b = [1 if int(y) in (2, 3) else 0 for y in y_pred]
    bin_acc = float(sum(1 for a, b in zip(y_true_b, y_pred_b) if a == b)) / float(n)
    tp_b = sum(1 for a, b in zip(y_true_b, y_pred_b) if a == 1 and b == 1)
    fp_b = sum(1 for a, b in zip(y_true_b, y_pred_b) if a == 0 and b == 1)
    fn_b = sum(1 for a, b in zip(y_true_b, y_pred_b) if a == 1 and b == 0)
    p_b = float(tp_b) / float(tp_b + fp_b) if (tp_b + fp_b) > 0 else 0.0
    r_b = float(tp_b) / float(tp_b + fn_b) if (tp_b + fn_b) > 0 else 0.0
    f1_b = (2.0 * p_b * r_b / (p_b + r_b)) if (p_b + r_b) > 0 else 0.0
    auc_b = compute_binary_roc_auc(y_true_b, y_pos_score) if y_pos_score is not None else None

    return {
        "n": n,
        "accuracy": round(acc, 4),
        "macro_f1": round(sum(f1_list) / float(len(classes)), 4),
        "weighted_f1": round(weighted_sum / float(n), 4),
        "binary_accuracy": round(bin_acc, 4),
        "binary_f1": round(f1_b, 4),
        "binary_roc_auc": auc_b,
        "per_class": per_class,
    }


def _softmax_pos_prob(raw_vec):
    """当 OneVsRest 不提供 probability 列时，通过数值稳定 softmax 估算类 {2,3} 概率之和。"""
    vals = [float(v) for v in raw_vec]
    m = max(vals)
    exps = [math.exp(v - m) for v in vals]
    s = sum(exps)
    if s <= 0:
        return 0.5
    probs = [e / s for e in exps]
    return float(probs[2] + probs[3]) if len(probs) >= 4 else float(probs[-1])


def eval_spark_predictions(pred_df, label_col="label", score_override_map=None):
    """收集 Spark 预测结果并计算精确指标与单条均摊耗时。"""
    has_prob = "probability" in pred_df.columns
    has_raw = "rawPrediction" in pred_df.columns
    sel_cols = ["recommendationid", label_col, "prediction"]
    if has_prob:
        sel_cols.append("probability")
    elif has_raw:
        sel_cols.append("rawPrediction")

    t0 = time.time()
    rows = pred_df.select(*sel_cols).collect()
    elapsed_ms = (time.time() - t0) * 1000.0

    y_true = []
    y_pred = []
    y_scores = []
    for r in rows:
        rid = str(r["recommendationid"])
        y_true.append(int(r[label_col]))
        y_pred.append(int(r["prediction"]))
        if score_override_map is not None and rid in score_override_map:
            y_scores.append(float(score_override_map[rid]))
        elif has_prob and r["probability"] is not None:
            pv = r["probability"]
            y_scores.append(float(pv[2]) + float(pv[3]) if len(pv) >= 4 else float(pv[1]))
        elif has_raw and r["rawPrediction"] is not None:
            y_scores.append(_softmax_pos_prob(r["rawPrediction"]))
        else:
            y_scores.append(1.0 if int(r["prediction"]) in (2, 3) else 0.0)

    metrics = compute_multiclass_and_binary_metrics(y_true, y_pred, y_pos_score=y_scores)
    metrics["infer_total_ms"] = round(elapsed_ms, 2)
    metrics["infer_ms_per_sample"] = round(elapsed_ms / max(len(y_true), 1), 4)
    return metrics


def prepare_datasets(spark, dwd_path, all_blind_ids, gold_map, train_limit, seed):
    """加载 DWD，分离出无泄露盲标金标集与分层采样弱监督训练/测试池。"""
    from pyspark.sql import functions as F
    from pyspark.sql import types as T

    raw_dwd = spark.read.parquet(dwd_path).withColumn("appid", F.col("appid").cast("string"))

    # 语区 P50 长度，计算相对长度 rel_unit_len
    lang_p50_rows = raw_dwd.groupBy("language").agg(
        F.expr("percentile_approx(review_unit_len, 0.5)").alias("p50_len")
    ).collect()
    lang_p50_map = dict((r["language"], max(float(r["p50_len"] or 1.0), 1.0)) for r in lang_p50_rows)
    bc_p50 = spark.sparkContext.broadcast(lang_p50_map)

    p50_udf = F.udf(lambda lang, ulen: float(ulen or 0) / bc_p50.value.get(lang, 10.0), T.DoubleType())

    feat_base = (
        raw_dwd.withColumn("rel_unit_len", p50_udf(F.col("language"), F.col("review_unit_len")))
        .withColumn("author_num_reviews_d", F.col("author_num_reviews").cast("double"))
        .withColumn("steam_purchase_d", F.col("steam_purchase").cast("double"))
        .withColumn("received_for_free_d", F.col("received_for_free").cast("double"))
        .withColumn("ea_d", F.col("written_during_early_access").cast("double"))
        .withColumn("steam_deck_d", F.col("primarily_steam_deck").cast("double"))
        .withColumn("refunded_d", F.col("refunded").cast("double"))
        .withColumn("ascii_spam_d", F.col("is_ascii_art_or_spam").cast("double"))
        .withColumn("review_unit_len_d", F.col("review_unit_len").cast("double"))
        .withColumn("playtime_at_review_h", F.col("playtime_at_review").cast("double") / F.lit(60.0))
        .withColumn("playtime_forever_h", F.col("playtime_forever").cast("double") / F.lit(60.0))
        .withColumn("post_review_playtime_h", F.col("post_review_playtime").cast("double") / F.lit(60.0))
        .withColumn("votes_up_d", F.col("votes_up").cast("double"))
        .withColumn("votes_funny_d", F.col("votes_funny").cast("double"))
        .withColumn("weighted_vote_score_d", F.col("weighted_vote_score").cast("double"))
        .withColumn("comment_count_d", F.col("comment_count").cast("double"))
        .fillna(0.0, subset=[
            "rel_unit_len", "author_num_reviews_d", "steam_purchase_d", "received_for_free_d",
            "ea_d", "steam_deck_d", "refunded_d", "ascii_spam_d", "review_unit_len_d",
            "playtime_at_review_h", "playtime_forever_h", "post_review_playtime_h",
            "votes_up_d", "votes_funny_d", "weighted_vote_score_d", "comment_count_d",
        ])
    )

    blind_list = list(all_blind_ids)
    gold_items = [(str(k), int(v)) for k, v in gold_map.items()]
    gold_schema = T.StructType([
        T.StructField("recommendationid", T.StringType(), False),
        T.StructField("label", T.IntegerType(), False),
    ])
    gold_label_df = spark.createDataFrame(gold_items, schema=gold_schema)

    gold_df = (
        feat_base.filter(F.col("recommendationid").isin(list(gold_map.keys())))
        .drop("label")
        .join(gold_label_df, on="recommendationid", how="inner")
    )

    # 严格剔除全部 100 条盲标 ID 后构建 4 分类弱监督训练池
    pool_df = (
        feat_base.filter(~F.col("recommendationid").isin(blind_list))
        .withColumn(
            "label",
            F.when(
                F.col("is_ascii_art_or_spam")
                | ((F.col("votes_funny") >= 5) & (F.col("review_unit_len") <= 25))
                | ((F.col("votes_funny") >= 3) & (F.col("review_unit_len") <= 10)),
                F.lit(0),
            )
            .when(
                ((F.col("playtime_at_review") <= 120) | F.col("refunded")) & (F.col("review_unit_len") <= 15),
                F.lit(1),
            )
            .when(
                (~F.col("voted_up")) & (F.col("playtime_at_review") >= 1800) & (F.col("review_unit_len") >= 30),
                F.lit(3),
            )
            .when(
                F.col("voted_up") & (F.col("playtime_at_review") >= 600) & (F.col("review_unit_len") >= 40),
                F.lit(2),
            )
            .otherwise(F.lit(-1)),
        )
        .filter(F.col("label") >= 0)
    )

    cls_counts = dict((int(r["label"]), int(r["count"])) for r in pool_df.groupBy("label").count().collect())
    per_cls_cap = max(train_limit // 4, 1000)
    fractions = {}
    for c in (0, 1, 2, 3):
        cnt = cls_counts.get(c, 0)
        fractions[c] = min(1.0, float(per_cls_cap) / float(cnt)) if cnt > 0 else 0.0

    sampled_pool = pool_df.sampleBy("label", fractions=fractions, seed=seed)
    sampled_train, sampled_test = sampled_pool.randomSplit([0.8, 0.2], seed=seed)

    return sampled_train, sampled_test, gold_df, lang_p50_map, cls_counts


def attach_tokens(spark, df):
    """对输入 DataFrame 执行跨语区懒加载分词并回接。"""
    from pyspark.sql import types as T

    tok_rdd = df.select("recommendationid", "clean_review_text", "language").rdd.mapPartitions(tokenize_partition)
    tok_schema = T.StructType([
        T.StructField("recommendationid", T.StringType(), False),
        T.StructField("tokens", T.ArrayType(T.StringType()), False),
    ])
    tok_df = spark.createDataFrame(tok_rdd, schema=tok_schema)
    return df.join(tok_df, on="recommendationid", how="left")


def build_feature_stages(train_df, test_df, gold_df):
    """Fit CountVectorizer + IDF + StringIndexer + OneHotEncoderEstimator strictly on train_df."""
    from pyspark.ml.feature import CountVectorizer, IDF, OneHotEncoderEstimator, StringIndexer

    cv = CountVectorizer(inputCol="tokens", outputCol="tf", vocabSize=2500, minDF=5)
    cv_model = cv.fit(train_df)
    idf = IDF(inputCol="tf", outputCol="tfidf")
    idf_model = idf.fit(cv_model.transform(train_df))

    si = StringIndexer(inputCol="language", outputCol="lang_idx", handleInvalid="keep")
    si_model = si.fit(train_df)
    ohe = OneHotEncoderEstimator(inputCols=["lang_idx"], outputCols=["lang_vec"], dropLast=False)
    ohe_model = ohe.fit(si_model.transform(train_df))

    def _transform(d):
        return ohe_model.transform(si_model.transform(idf_model.transform(cv_model.transform(d))))

    return (
        _transform(train_df),
        _transform(test_df),
        _transform(gold_df),
        cv_model,
        idf_model,
        si_model,
    )


def main():
    from pyspark.ml.classification import GBTClassifier, LogisticRegression, OneVsRest, RandomForestClassifier
    from pyspark.ml.feature import ChiSqSelector, VectorAssembler
    from pyspark.sql import SparkSession
    from pyspark.sql import functions as F

    parser = argparse.ArgumentParser(description="Steam Reviews Stage 3 MLlib 5-Group Ablation")
    parser.add_argument("--dwd-path", default="hdfs://master:9000/steam/dwd/reviews_clean")
    parser.add_argument("--blind-a", default="data/blind_label/blind_100_for_A.json")
    parser.add_argument("--blind-b", default="data/blind_label/blind_100_for_B.json")
    parser.add_argument("--local-out-dir", default="/home/hadoop/steam_bigdata/output/mllib")
    parser.add_argument("--train-limit", type=int, default=48000)
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    if not os.path.exists(args.local_out_dir):
        os.makedirs(args.local_out_dir)

    all_blind_ids, gold_map = load_blind_gold(args.blind_a, args.blind_b)
    print("[INIT] Blind excluded IDs={0}, Unanimous human gold={1}".format(len(all_blind_ids), len(gold_map)))

    spark = (
        SparkSession.builder
        .appName("SteamReviews_MLlib_Ablation")
        .config("spark.sql.shuffle.partitions", "24")
        .config("spark.sql.sources.partitionColumnTypeInference.enabled", "false")
        .getOrCreate()
    )
    spark.sparkContext.setLogLevel("WARN")

    train_raw, test_raw, gold_raw, lang_p50_map, pool_counts = prepare_datasets(
        spark, args.dwd_path, all_blind_ids, gold_map, args.train_limit, args.seed
    )

    train_tok = attach_tokens(spark, train_raw).cache()
    test_tok = attach_tokens(spark, test_raw).cache()
    gold_tok = attach_tokens(spark, gold_raw).cache()

    train_f, test_f, gold_f, cv_model, idf_model, si_model = build_feature_stages(train_tok, test_tok, gold_tok)
    train_tok.unpersist()
    test_tok.unpersist()
    gold_tok.unpersist()

    # 显式定义 5 组特征模块（双重防泄露 + 语区验证）
    acct_cols = [
        "author_num_reviews_d", "steam_purchase_d", "received_for_free_d",
        "ea_d", "steam_deck_d", "refunded_d", "ascii_spam_d",
        "review_unit_len_d", "rel_unit_len",
    ]
    lang_cols = ["lang_vec"]
    playtime_cols = ["playtime_at_review_h", "playtime_forever_h", "post_review_playtime_h"]
    votes_cols = ["votes_up_d", "votes_funny_d", "weighted_vote_score_d", "comment_count_d"]

    ablation_groups = {
        "G1_full": ["tfidf"] + acct_cols + lang_cols + playtime_cols + votes_cols,
        "G2_no_playtime": ["tfidf"] + acct_cols + lang_cols + votes_cols,
        "G3_no_leak_with_lang": ["tfidf"] + acct_cols + lang_cols,
        "G4_no_leak_no_lang": ["tfidf"] + acct_cols,
        "G5_text_only": ["tfidf"],
    }

    # 为树模型（RF / GBT）用 ChiSqSelector 将高维稀疏 TF-IDF 降至 250 维防 1g Worker OOM
    # Spark 2.4.4 避坑：ChiSqSelector 会将输出向量错误标为 Nominal 元数据导致 RF/GBT 报 IllegalArgumentException，需剥离脏 metadata
    from pyspark.ml.linalg import VectorUDT
    strip_meta_udf = F.udf(lambda v: v, VectorUDT())
    chi = ChiSqSelector(numTopFeatures=250, featuresCol="tfidf", outputCol="tfidf_sel_raw", labelCol="label")
    chi_model = chi.fit(train_f)
    train_f = chi_model.transform(train_f).withColumn("tfidf_sel", strip_meta_udf(F.col("tfidf_sel_raw"))).drop("tfidf_sel_raw").cache()
    test_f = chi_model.transform(test_f).withColumn("tfidf_sel", strip_meta_udf(F.col("tfidf_sel_raw"))).drop("tfidf_sel_raw").cache()
    gold_f = chi_model.transform(gold_f).withColumn("tfidf_sel", strip_meta_udf(F.col("tfidf_sel_raw"))).drop("tfidf_sel_raw").cache()
    train_count = train_f.count()
    test_count = test_f.count()
    gold_count = gold_f.count()
    print("[DATA] train={0}, weak_test={1}, human_gold={2}".format(train_count, test_count, gold_count))

    experiment_results = []
    lr_g3_model = None
    lr_g5_model = None

    # 1. LogisticRegression 跑齐 G1~G5 全 5 组消融
    for grp_name in ["G1_full", "G2_no_playtime", "G3_no_leak_with_lang", "G4_no_leak_no_lang", "G5_text_only"]:
        cols = ablation_groups[grp_name]
        asm = VectorAssembler(inputCols=cols, outputCol="features")
        tr = asm.transform(train_f).select("recommendationid", "label", "features")
        te = asm.transform(test_f).select("recommendationid", "label", "features")
        gd = asm.transform(gold_f).select("recommendationid", "label", "features")

        t0 = time.time()
        lr = LogisticRegression(featuresCol="features", labelCol="label", maxIter=40, regParam=0.05, family="multinomial")
        model = lr.fit(tr)
        train_sec = round(time.time() - t0, 2)

        m_test = eval_spark_predictions(model.transform(te))
        m_gold = eval_spark_predictions(model.transform(gd))
        rec = {
            "model": "SparkMLlib_LogisticRegression",
            "group": grp_name,
            "train_seconds": train_sec,
            "weak_test": m_test,
            "gold_human": m_gold,
        }
        experiment_results.append(rec)
        print("[LR {0}] weak_F1={1} gold_F1={2} gold_AUC={3}".format(
            grp_name, m_test["macro_f1"], m_gold["macro_f1"], m_gold["binary_roc_auc"]
        ))
        if grp_name == "G3_no_leak_with_lang":
            lr_g3_model = model
        elif grp_name == "G5_text_only":
            lr_g5_model = model

    # 2. RandomForest & GBT(OneVsRest) 在 G1_full 与 G3_no_leak_with_lang 上对比（使用 ChiSq 250 维文本）
    tree_groups = {
        "G1_full": ["tfidf_sel"] + acct_cols + lang_cols + playtime_cols + votes_cols,
        "G3_no_leak_with_lang": ["tfidf_sel"] + acct_cols + lang_cols,
    }
    for grp_name in ["G1_full", "G3_no_leak_with_lang"]:
        cols = tree_groups[grp_name]
        asm = VectorAssembler(inputCols=cols, outputCol="features")
        tr = asm.transform(train_f).select("recommendationid", "label", "features").withColumn(
            "label_bin", F.when(F.col("label").isin(2, 3), F.lit(1.0)).otherwise(F.lit(0.0))
        ).cache()
        te = asm.transform(test_f).select("recommendationid", "label", "features").withColumn(
            "label_bin", F.when(F.col("label").isin(2, 3), F.lit(1.0)).otherwise(F.lit(0.0))
        )
        gd = asm.transform(gold_f).select("recommendationid", "label", "features").withColumn(
            "label_bin", F.when(F.col("label").isin(2, 3), F.lit(1.0)).otherwise(F.lit(0.0))
        )

        # RandomForest
        t0 = time.time()
        rf = RandomForestClassifier(featuresCol="features", labelCol="label", numTrees=40, maxDepth=8, seed=args.seed)
        rf_model = rf.fit(tr)
        rf_sec = round(time.time() - t0, 2)
        experiment_results.append({
            "model": "SparkMLlib_RandomForest_ChiSq250",
            "group": grp_name,
            "train_seconds": rf_sec,
            "weak_test": eval_spark_predictions(rf_model.transform(te)),
            "gold_human": eval_spark_predictions(rf_model.transform(gd)),
        })

        # GBTClassifier (Spark 2.4.4 OneVsRest 断言要求 HasRawPredictionCol，改为等价手写 4 路 OvR GBT)
        t0 = time.time()
        ovr_models = []
        for cls_id in (0, 1, 2, 3):
            tr_c = tr.withColumn("ovr_y", F.when(F.col("label") == cls_id, F.lit(1.0)).otherwise(F.lit(0.0)))
            gbt_c = GBTClassifier(featuresCol="features", labelCol="ovr_y", maxDepth=4, maxIter=15, seed=args.seed)
            ovr_models.append((cls_id, gbt_c.fit(tr_c)))

        bin_gbt = GBTClassifier(featuresCol="features", labelCol="label_bin", maxDepth=4, maxIter=15, seed=args.seed)
        bin_gbt_model = bin_gbt.fit(tr)
        gbt_sec = round(time.time() - t0, 2)

        def _eval_ovr_gbt(df_in):
            t_inf = time.time()
            # 收集真实标签
            base_rows = df_in.select("recommendationid", "label").collect()
            true_map = dict((str(r["recommendationid"]), int(r["label"])) for r in base_rows)
            prob_by_id = dict((rid, [0.0, 0.0, 0.0, 0.0]) for rid in true_map.keys())
            for cls_id, m_c in ovr_models:
                for r in m_c.transform(df_in).select("recommendationid", "probability").collect():
                    rid = str(r["recommendationid"])
                    if rid in prob_by_id and r["probability"] is not None:
                        prob_by_id[rid][cls_id] = float(r["probability"][1])
            bin_scores = {}
            for r in bin_gbt_model.transform(df_in).select("recommendationid", "probability").collect():
                bin_scores[str(r["recommendationid"])] = float(r["probability"][1])
            elapsed_ms = (time.time() - t_inf) * 1000.0

            y_true, y_pred, y_scores = [], [], []
            for rid, yt in true_map.items():
                probs = prob_by_id[rid]
                yp = max(range(4), key=lambda k: probs[k])
                y_true.append(yt)
                y_pred.append(yp)
                y_scores.append(bin_scores.get(rid, probs[2] + probs[3]))
            m = compute_multiclass_and_binary_metrics(y_true, y_pred, y_pos_score=y_scores)
            m["infer_total_ms"] = round(elapsed_ms, 2)
            m["infer_ms_per_sample"] = round(elapsed_ms / max(len(y_true), 1), 4)
            return m

        experiment_results.append({
            "model": "SparkMLlib_GBT_OneVsRest_ChiSq250",
            "group": grp_name,
            "train_seconds": gbt_sec,
            "weak_test": _eval_ovr_gbt(te),
            "gold_human": _eval_ovr_gbt(gd),
        })
        print("[RF+GBT {0}] RF_sec={1} GBT_sec={2}".format(grp_name, rf_sec, gbt_sec))
        tr.unpersist()

    train_f.unpersist()
    test_f.unpersist()
    gold_f.unpersist()

    # 导出 G5 Top-10 正负区分词权重
    vocab = list(cv_model.vocabulary)
    top_keywords = {}
    if lr_g5_model is not None:
        coef_arr = lr_g5_model.coefficientMatrix.toArray()
        class_desc = {
            "0": "0_玩梗_ASCII_刷屏噪声",
            "1": "1_云玩家_浅尝宣泄",
            "2": "2_高价值建设性好评",
            "3": "3_高时长真爱痛点差评",
        }
        for c_idx in range(coef_arr.shape[0]):
            weights = coef_arr[c_idx]
            pairs = [(vocab[i], round(float(weights[i]), 5)) for i in range(min(len(vocab), len(weights)))]
            pairs_pos = sorted(pairs, key=lambda x: x[1], reverse=True)[:15]
            pairs_neg = sorted(pairs, key=lambda x: x[1])[:10]
            top_keywords[class_desc.get(str(c_idx), str(c_idx))] = {
                "top_positive": [{"word": w, "weight": wt} for w, wt in pairs_pos],
                "top_negative": [{"word": w, "weight": wt} for w, wt in pairs_neg],
            }

    with open(os.path.join(args.local_out_dir, "top_keywords_by_class.json"), "w", encoding="utf-8") as f:
        json.dump(top_keywords, f, ensure_ascii=False, indent=2)

    # 导出 G3 轻量模型参数，供 Stage 5 Flask (/api/predict) 零 SparkSession 秒级推理
    if lr_g3_model is not None:
        flask_pkg = {
            "model_name": "SparkMLlib_LR_G3_no_leak_with_lang",
            "vocab": vocab,
            "idf": [round(float(x), 6) for x in idf_model.idf.toArray().tolist()],
            "lang_labels": list(si_model.labels),
            "lang_p50_map": lang_p50_map,
            "acct_cols": acct_cols,
            "num_classes": int(lr_g3_model.numClasses),
            "num_features": int(lr_g3_model.numFeatures),
            "coef_matrix": [[round(float(v), 6) for v in row] for row in lr_g3_model.coefficientMatrix.toArray().tolist()],
            "intercepts": [round(float(v), 6) for v in lr_g3_model.interceptVector.toArray().tolist()],
        }
        with open(os.path.join(args.local_out_dir, "flask_lr_g3_model.json"), "w", encoding="utf-8") as f:
            json.dump(flask_pkg, f, ensure_ascii=False)

    # 提取 G3 vs G4 语区维度净增益
    lr_by_grp = dict((r["group"], r) for r in experiment_results if r["model"] == "SparkMLlib_LogisticRegression")
    lang_gain = {}
    if "G3_no_leak_with_lang" in lr_by_grp and "G4_no_leak_no_lang" in lr_by_grp:
        g3 = lr_by_grp["G3_no_leak_with_lang"]
        g4 = lr_by_grp["G4_no_leak_no_lang"]
        lang_gain = {
            "weak_macro_f1_delta": round(g3["weak_test"]["macro_f1"] - g4["weak_test"]["macro_f1"], 4),
            "gold_macro_f1_delta": round(g3["gold_human"]["macro_f1"] - g4["gold_human"]["macro_f1"], 4),
            "gold_accuracy_delta": round(g3["gold_human"]["accuracy"] - g4["gold_human"]["accuracy"], 4),
        }

    report = {
        "dataset": {
            "weak_pool_class_counts": pool_counts,
            "train_rows": train_count,
            "weak_test_rows": test_count,
            "human_gold_rows": gold_count,
            "blind_excluded_ids": len(all_blind_ids),
        },
        "lang_gain_G3_minus_G4": lang_gain,
        "experiments": experiment_results,
    }
    out_report = os.path.join(args.local_out_dir, "mllib_ablation_report.json")
    with open(out_report, "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)

    print("=== MLlib ABLATION REPORT SAVED TO: {0} ===".format(out_report))
    print("G3 vs G4 language gain:", json.dumps(lang_gain, ensure_ascii=False))
    spark.stop()


if __name__ == "__main__":
    main()
