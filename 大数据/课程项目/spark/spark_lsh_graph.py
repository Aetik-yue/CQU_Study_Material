# -*- coding: utf-8 -*-
"""
Steam 多语区游戏评论：Stage 3 分布式水军团伙挖掘 (MinHashLSH) 与二部图 PageRank 脚本
严格适配云端集群环境：Spark 2.4.4 + Hadoop 2.8.5 + Python 3.6.8 (Worker 1g)

功能模块：
1. 模块 A（MinHashLSH + 连通分量）：过滤短文本与空向量（防 Spark 2.4.4 零向量崩溃），挖掘同作/跨作复读刷屏模板簇；
2. 模块 B（PySpark RDD 幂迭代 PageRank）：在“脱敏作者—游戏”二部图上挖掘跨作活跃鉴赏家与高频差评节点；
3. 模块 C（嘴硬真香党统计）：量化负评后继续游玩 50h+ 玩家分布；
4. 输出 JSON（含 ECharts 图谱与 Stage 4 水军惩罚因子字典），并支持 --write-mysql 写入第 9 张表 spam_cluster_and_graph。
"""

import argparse
import json
import os
import time


def extract_shingles(text):
    """为规范化后的评论构造去重字符 3-gram Shingles（长度<=5 时退化为 2-gram），上限 100 个。"""
    if not text:
        return []
    s = text.strip()
    n = len(s)
    if n < 5:
        return []
    k = 2 if n <= 5 else 3
    seen = set()
    res = []
    for i in range(0, n - k + 1):
        g = s[i:i + k]
        if g not in seen:
            seen.add(g)
            res.append(g)
            if len(res) >= 100:
                break
    return res


def union_find_components(node_ids, edges):
    """纯 Python 并查集求解相似图连通分量。edges 元素为 (u, v)。"""
    parent = dict((nid, nid) for nid in node_ids)

    def find(x):
        while parent[x] != x:
            parent[x] = parent[parent[x]]
            x = parent[x]
        return x

    def union(a, b):
        ra = find(a)
        rb = find(b)
        if ra != rb:
            if ra < rb:
                parent[rb] = ra
            else:
                parent[ra] = rb

    for u, v in edges:
        if u in parent and v in parent:
            union(u, v)

    comps = {}
    for nid in node_ids:
        root = find(nid)
        comps.setdefault(root, []).append(nid)
    return list(comps.values())


def run_lsh_clusters(spark, dwd_df, max_candidates=15000, jaccard_threshold=0.75):
    """
    分布式 MinHashLSH + 连通分量聚类：
    先按规范化正文聚合精确复读模板，再在候选模板上做 MinHashLSH 近重复合并，兼顾 1g Worker 稳定性与跨作识别率。
    """
    from pyspark.ml.feature import CountVectorizer, MinHashLSH
    from pyspark.sql import functions as F
    from pyspark.sql import types as T

    # 1. 过滤有效长度，规范化去标点空格文本
    base_df = (
        dwd_df.filter(
            (F.length(F.col("clean_review_text")) >= 5) & (F.col("review_unit_len") >= 3)
        )
        .withColumn(
            "norm_text",
            F.regexp_replace(F.lower(F.col("clean_review_text")), u"[\\s\\p{P}\\p{S}]+", "")
        )
        .filter(F.length(F.col("norm_text")) >= 5)
    )

    tpl_df = (
        base_df.groupBy("norm_text")
        .agg(
            F.count("*").alias("exact_cnt"),
            F.countDistinct("appid").alias("cross_games"),
            F.countDistinct("author_steamid_hash").alias("unique_authors"),
            F.sum(F.when(~F.col("voted_up"), 1).otherwise(0)).alias("neg_cnt"),
            F.max(F.col("is_ascii_art_or_spam").cast("int")).alias("any_ascii"),
            F.first("clean_review_text").alias("sample_text"),
            F.collect_set("game_name").alias("game_set"),
        )
        .filter(
            (F.col("exact_cnt") >= 2)
            | (F.col("any_ascii") == 1)
            | ((F.length("norm_text") >= 5) & (F.length("norm_text") <= 120))
        )
        .orderBy(F.desc("exact_cnt"), F.desc("cross_games"), F.desc("unique_authors"))
        .limit(max_candidates)
    )

    # 收集候选模板摘要到 Driver（上限 max_candidates 行，内存仅数 MB）
    cand_rows = tpl_df.collect()
    if not cand_rows:
        return [], {}

    cand_map = {}
    cand_inputs = []
    for idx, r in enumerate(cand_rows):
        cid = int(idx)
        norm_txt = r["norm_text"]
        cand_map[cid] = {
            "norm_text": norm_txt,
            "exact_cnt": int(r["exact_cnt"]),
            "cross_games": int(r["cross_games"]),
            "unique_authors": int(r["unique_authors"]),
            "neg_cnt": int(r["neg_cnt"]),
            "any_ascii": int(r["any_ascii"] or 0),
            "sample_text": r["sample_text"] or "",
            "game_set": list(r["game_set"] or []),
        }
        cand_inputs.append((cid, norm_txt))

    cand_schema = T.StructType([
        T.StructField("cand_id", T.IntegerType(), False),
        T.StructField("norm_text", T.StringType(), False),
    ])
    cand_spark_df = spark.createDataFrame(cand_inputs, schema=cand_schema).repartition(8)

    shingle_udf = F.udf(extract_shingles, T.ArrayType(T.StringType()))
    shingled_df = cand_spark_df.withColumn("shingles", shingle_udf(F.col("norm_text")))

    cv = CountVectorizer(inputCol="shingles", outputCol="features", vocabSize=6000, minDF=2, binary=True)
    cv_model = cv.fit(shingled_df)
    vec_df = cv_model.transform(shingled_df)

    # 关键避坑：Spark 2.4.4 MinHashLSH 若遇 numNonzeros == 0 会直接抛 IllegalArgumentException 崩溃
    nnz_udf = F.udf(lambda v: int(v.numNonzeros() if callable(v.numNonzeros) else v.numNonzeros), T.IntegerType())
    vec_nonzero = vec_df.withColumn("nnz", nnz_udf(F.col("features"))).filter(F.col("nnz") > 0).cache()

    edge_pairs = []
    edge_sims = {}
    if vec_nonzero.count() >= 2:
        dist_cutoff = max(0.01, min(0.99, 1.0 - jaccard_threshold))
        lsh = MinHashLSH(inputCol="features", outputCol="hashes", numHashTables=5, seed=42)
        lsh_model = lsh.fit(vec_nonzero)
        sim_df = (
            lsh_model.approxSimilarityJoin(vec_nonzero, vec_nonzero, dist_cutoff, distCol="jaccard_dist")
            .filter(F.col("datasetA.cand_id") < F.col("datasetB.cand_id"))
            .select(
                F.col("datasetA.cand_id").alias("a_id"),
                F.col("datasetB.cand_id").alias("b_id"),
                F.col("jaccard_dist").alias("dist"),
            )
        )
        for er in sim_df.collect():
            a_id = int(er["a_id"])
            b_id = int(er["b_id"])
            sim_v = 1.0 - float(er["dist"])
            edge_pairs.append((a_id, b_id))
            edge_sims.setdefault(a_id, []).append(sim_v)
            edge_sims.setdefault(b_id, []).append(sim_v)
    vec_nonzero.unpersist()

    components = union_find_components(list(cand_map.keys()), edge_pairs)

    clusters = []
    penalty_map = {}
    for comp_idx, comp_nodes in enumerate(components):
        total_cnt = sum(cand_map[nid]["exact_cnt"] for nid in comp_nodes)
        if total_cnt < 2:
            continue
        total_neg = sum(cand_map[nid]["neg_cnt"] for nid in comp_nodes)
        total_authors = sum(cand_map[nid]["unique_authors"] for nid in comp_nodes)
        games_union = set()
        sim_vals = []
        rep_nid = max(comp_nodes, key=lambda nid: cand_map[nid]["exact_cnt"])
        for nid in comp_nodes:
            for g in cand_map[nid]["game_set"]:
                games_union.add(g)
            sim_vals.extend(edge_sims.get(nid, []))
            penalty_map[cand_map[nid]["norm_text"]] = 0.15

        cross_cnt = max(len(games_union), max(cand_map[nid]["cross_games"] for nid in comp_nodes))
        avg_jaccard = (sum(sim_vals) / float(len(sim_vals))) if sim_vals else 1.0
        rep = cand_map[rep_nid]
        sample_clean = rep["sample_text"].replace("\r", " ").replace("\n", " ").strip()
        clusters.append({
            "variants_count": len(comp_nodes),
            "cluster_size": int(total_cnt),
            "cross_game_count": int(cross_cnt),
            "unique_authors": int(total_authors),
            "neg_ratio": round(float(total_neg) / max(total_cnt, 1), 4),
            "avg_jaccard": round(avg_jaccard, 6),
            "sample_text": sample_clean[:900],
            "games": sorted(list(games_union))[:12],
        })

    clusters.sort(key=lambda c: (1 if c["cross_game_count"] >= 2 else 0, c["cluster_size"]), reverse=True)
    top_clusters = []
    for rank_idx, c in enumerate(clusters[:80], 1):
        eid = "lsh_cluster_{0:03d}".format(rank_idx)
        label_prefix = "[跨作x{0}] ".format(c["cross_game_count"]) if c["cross_game_count"] >= 2 else "[单作刷屏] "
        label = (label_prefix + c["sample_text"])[:240]
        top_clusters.append({
            "record_type": "lsh_cluster",
            "entity_id": eid,
            "entity_label": label,
            "cluster_size": c["cluster_size"],
            "cross_game_count": c["cross_game_count"],
            "score_value": c["avg_jaccard"],
            "neg_ratio": c["neg_ratio"],
            "sample_text": c["sample_text"],
            "meta_json": json.dumps({
                "variants_count": c["variants_count"],
                "unique_authors_est": c["unique_authors"],
                "games": c["games"],
            }, ensure_ascii=False),
        })

    return top_clusters, penalty_map


def run_bipartite_pagerank(dwd_df, iterations=10, damping=0.85, top_k_authors=30):
    """
    在“脱敏作者—游戏 AppID”二部图上用 PySpark RDD 手写幂迭代 PageRank（零 graphframes 依赖）。
    """
    from pyspark.sql import functions as F

    cross_df = dwd_df.filter(
        (F.col("author_steamid_hash") != "") & (F.col("author_cross_game_cnt") >= 2)
    ).select(
        "author_steamid_hash", "appid", "game_name", "voted_up", "playtime_at_review"
    )

    edges_rdd = (
        cross_df.select("author_steamid_hash", "appid")
        .distinct()
        .rdd
        .flatMap(lambda r: [
            ("u:" + r["author_steamid_hash"], "g:" + r["appid"]),
            ("g:" + r["appid"], "u:" + r["author_steamid_hash"]),
        ])
    )
    links = edges_rdd.distinct().groupByKey().mapValues(list).cache()
    n_nodes = links.count()
    if n_nodes == 0:
        links.unpersist()
        return [], [], {"nodes": [], "edges": []}

    ranks = links.mapValues(lambda _: 1.0 / float(n_nodes))
    base_mass = (1.0 - damping) / float(n_nodes)

    for _ in range(iterations):
        contribs = links.join(ranks).flatMap(
            lambda kv: [(dst, kv[1][1] / float(len(kv[1][0]))) for dst in kv[1][0]]
        ).reduceByKey(lambda a, b: a + b)
        next_ranks = links.leftOuterJoin(contribs).mapValues(
            lambda pair: base_mass + damping * (pair[1] if pair[1] is not None else 0.0)
        ).cache()
        # 触发轻量物化并释放旧缓存，避免迭代血统过长
        next_ranks.count()
        ranks.unpersist()
        ranks = next_ranks

    all_ranks = ranks.collect()
    ranks.unpersist()
    links.unpersist()

    author_ranks = sorted([kv for kv in all_ranks if kv[0].startswith("u:")], key=lambda x: x[1], reverse=True)
    game_ranks = sorted([kv for kv in all_ranks if kv[0].startswith("g:")], key=lambda x: x[1], reverse=True)

    top_author_hashes = [k[2:] for k, _ in author_ranks[:top_k_authors]]
    pr_map = dict(all_ranks)

    # 收集 Top 作者及全量游戏摘要统计，用于展示鉴赏家/黑粉属性与导出交互关系图
    a_stats_rows = (
        cross_df.filter(F.col("author_steamid_hash").isin(top_author_hashes))
        .groupBy("author_steamid_hash")
        .agg(
            F.count("*").alias("total_reviews"),
            F.countDistinct("appid").alias("cross_games"),
            F.avg(F.when(~F.col("voted_up"), 1.0).otherwise(0.0)).alias("neg_ratio"),
            F.avg(F.col("playtime_at_review") / 60.0).alias("avg_hours"),
            F.collect_list(F.struct("appid", "game_name", "voted_up", "playtime_at_review")).alias("edge_items"),
        )
        .collect()
    ) if top_author_hashes else []
    a_stats_map = dict((r["author_steamid_hash"], r) for r in a_stats_rows)

    g_stats_rows = (
        dwd_df.groupBy("appid")
        .agg(
            F.max("game_name").alias("game_name"),
            F.count("*").alias("total_reviews"),
            F.countDistinct(F.when(F.col("author_cross_game_cnt") >= 2, F.col("author_steamid_hash"))).alias("cross_authors"),
            F.avg(F.when(~F.col("voted_up"), 1.0).otherwise(0.0)).alias("neg_ratio"),
        )
        .collect()
    )
    g_stats_map = dict((r["appid"], r) for r in g_stats_rows)

    pr_rows = []
    graph_nodes = []
    graph_edges = []
    seen_nodes = set()

    for rank_idx, (nid, score) in enumerate(author_ranks[:top_k_authors], 1):
        ahash = nid[2:]
        st = a_stats_map.get(ahash)
        if not st:
            continue
        neg_r = float(st["neg_ratio"] or 0.0)
        avg_h = float(st["avg_hours"] or 0.0)
        cross_g = int(st["cross_games"] or 0)
        tot_r = int(st["total_reviews"] or 0)
        role_tag = "跨作职业黑粉" if neg_r >= 0.75 else ("跨作深度鉴赏家" if avg_h >= 50.0 else "多作活跃玩家")
        games_list = sorted(list(set(it["game_name"] for it in st["edge_items"] if it["game_name"])))
        pr_rows.append({
            "record_type": "pagerank_author",
            "entity_id": ahash[:120],
            "entity_label": "{0} #{1} ({2}...|{3:.0f}h)".format(role_tag, rank_idx, ahash[:8], avg_h),
            "cluster_size": tot_r,
            "cross_game_count": cross_g,
            "score_value": round(float(score) * 10000.0, 6),
            "neg_ratio": round(neg_r, 4),
            "sample_text": "评价游戏：{0}".format(", ".join(games_list[:8]))[:900],
            "meta_json": json.dumps({
                "role": role_tag,
                "raw_pagerank": float(score),
                "avg_hours": round(avg_h, 2),
                "games": games_list[:10],
            }, ensure_ascii=False),
        })

        if nid not in seen_nodes:
            seen_nodes.add(nid)
            graph_nodes.append({
                "id": nid,
                "name": "{0}({1})".format(ahash[:6], role_tag),
                "category": "author",
                "role": role_tag,
                "value": round(float(score) * 10000.0, 4),
                "neg_ratio": round(neg_r, 4),
            })
        for it in st["edge_items"]:
            gid = "g:" + str(it["appid"])
            graph_edges.append({
                "source": nid,
                "target": gid,
                "voted_up": bool(it["voted_up"]),
                "hours": round(float(it["playtime_at_review"] or 0) / 60.0, 1),
            })

    for gid_key, score in game_ranks:
        aid = gid_key[2:]
        gst = g_stats_map.get(aid)
        if not gst:
            continue
        gname = gst["game_name"] or aid
        pr_rows.append({
            "record_type": "pagerank_game",
            "entity_id": aid,
            "entity_label": gname[:240],
            "cluster_size": int(gst["total_reviews"]),
            "cross_game_count": int(gst["cross_authors"]),
            "score_value": round(float(score) * 10000.0, 6),
            "neg_ratio": round(float(gst["neg_ratio"] or 0.0), 4),
            "sample_text": "跨作互联活跃玩家 {0} 人".format(int(gst["cross_authors"])),
            "meta_json": json.dumps({"raw_pagerank": float(score)}, ensure_ascii=False),
        })
        if gid_key not in seen_nodes:
            seen_nodes.add(gid_key)
            graph_nodes.append({
                "id": gid_key,
                "name": gname,
                "category": "game",
                "value": round(float(score) * 10000.0, 4),
                "neg_ratio": round(float(gst["neg_ratio"] or 0.0), 4),
            })

    return pr_rows, [], {"nodes": graph_nodes, "edges": graph_edges, "total_bipartite_nodes": n_nodes}


def compute_tsundere_stats(dwd_df):
    """计算第 9 张表附加统计：嘴硬真香党（打完差评后继续游玩 >0 与 >=50h 占比）。"""
    from pyspark.sql import functions as F

    neg_df = dwd_df.filter(~F.col("voted_up"))
    rows = []

    def _agg(sub, is_all=False):
        grp = [] if is_all else ["appid"]
        agg_df = sub.groupBy(*grp).agg(
            F.max("game_name").alias("game_name"),
            F.count("*").alias("neg_total"),
            F.sum(F.when(F.col("post_review_playtime") > 0, 1).otherwise(0)).alias("cont_cnt"),
            F.sum(F.when(F.col("post_review_playtime") >= 3000, 1).otherwise(0)).alias("plus50_cnt"),
            F.avg(F.col("post_review_playtime") / 60.0).alias("avg_post_h"),
        )
        for r in agg_df.collect():
            neg_tot = int(r["neg_total"])
            p50_cnt = int(r["plus50_cnt"] or 0)
            c_cnt = int(r["cont_cnt"] or 0)
            aid = "ALL" if is_all else r["appid"]
            gname = "全站负评汇总" if is_all else (r["game_name"] or aid)
            rows.append({
                "record_type": "tsundere_stat",
                "entity_id": aid,
                "entity_label": "{0} (50h+ 真香率 {1:.1f}%)".format(gname[:180], p50_cnt * 100.0 / max(neg_tot, 1)),
                "cluster_size": neg_tot,
                "cross_game_count": p50_cnt,
                "score_value": round(float(r["avg_post_h"] or 0.0), 6),
                "neg_ratio": round(float(p50_cnt) / max(neg_tot, 1), 4),
                "sample_text": "总差评 {0} | 评后继续玩 {1} | 评后继续玩 50h+ {2}".format(neg_tot, c_cnt, p50_cnt),
                "meta_json": json.dumps({
                    "neg_total": neg_tot,
                    "continued_gt0_count": c_cnt,
                    "continued_plus50h_count": p50_cnt,
                    "continued_plus50h_rate": round(float(p50_cnt) / max(neg_tot, 1), 4),
                    "avg_post_hours": round(float(r["avg_post_h"] or 0.0), 2),
                }, ensure_ascii=False),
            })

    _agg(neg_df, is_all=True)
    _agg(neg_df, is_all=False)
    rows.sort(key=lambda x: x["cross_game_count"], reverse=True)
    return rows


def upsert_mysql_table9(rows, host, port, user, password, db_name):
    import pymysql

    if not rows:
        return
    conn = pymysql.connect(
        host=host,
        port=port,
        user=user,
        password=password,
        database=db_name,
        charset="utf8mb4",
        autocommit=False,
    )
    try:
        cols = [
            "record_type", "entity_id", "entity_label", "cluster_size",
            "cross_game_count", "score_value", "neg_ratio", "sample_text", "meta_json",
        ]
        col_sql = ", ".join("`{0}`".format(c) for c in cols)
        ph_sql = ", ".join(["%s"] * len(cols))
        upd_sql = ", ".join("`{0}`=VALUES(`{0}`)".format(c) for c in cols)
        sql = "INSERT INTO `spam_cluster_and_graph` ({0}) VALUES ({1}) ON DUPLICATE KEY UPDATE {2}".format(
            col_sql, ph_sql, upd_sql
        )
        payload = [tuple(r[c] for c in cols) for r in rows]
        with conn.cursor() as cur:
            for i in range(0, len(payload), 1000):
                cur.executemany(sql, payload[i:i + 1000])
            conn.commit()
        print("[MySQL OK] spam_cluster_and_graph: upserted {0} rows".format(len(rows)))
    finally:
        conn.close()


def main():
    from pyspark.sql import SparkSession
    from pyspark.sql import functions as F

    parser = argparse.ArgumentParser(description="Steam Reviews Stage 3 MinHashLSH & RDD PageRank")
    parser.add_argument("--dwd-path", default="hdfs://master:9000/steam/dwd/reviews_clean")
    parser.add_argument("--local-out-dir", default="/home/hadoop/steam_bigdata/output/lsh_graph")
    parser.add_argument("--lsh-max-candidates", type=int, default=15000)
    parser.add_argument("--jaccard-threshold", type=float, default=0.75)
    parser.add_argument("--pagerank-iters", type=int, default=10)
    parser.add_argument("--write-mysql", action="store_true")
    parser.add_argument("--mysql-host", default="127.0.0.1")
    parser.add_argument("--mysql-port", type=int, default=3306)
    parser.add_argument("--mysql-user", default="root")
    parser.add_argument("--mysql-password", default="")
    parser.add_argument("--mysql-db", default="steam_analytics")
    args = parser.parse_args()

    if not os.path.exists(args.local_out_dir):
        os.makedirs(args.local_out_dir)

    t0 = time.time()
    spark = (
        SparkSession.builder
        .appName("SteamReviews_LSH_Graph")
        .config("spark.sql.shuffle.partitions", "24")
        .config("spark.sql.sources.partitionColumnTypeInference.enabled", "false")
        .getOrCreate()
    )
    spark.sparkContext.setLogLevel("WARN")

    dwd_df = spark.read.parquet(args.dwd_path).withColumn("appid", F.col("appid").cast("string"))

    lsh_rows, penalty_map = run_lsh_clusters(
        spark, dwd_df, max_candidates=args.lsh_max_candidates, jaccard_threshold=args.jaccard_threshold
    )
    pr_rows, _, graph_export = run_bipartite_pagerank(
        dwd_df, iterations=args.pagerank_iters
    )
    tsundere_rows = compute_tsundere_stats(dwd_df)

    all_rows = lsh_rows + pr_rows + tsundere_rows
    elapsed = round(time.time() - t0, 2)

    out_table = os.path.join(args.local_out_dir, "table_spam_cluster_and_graph.json")
    with open(out_table, "w", encoding="utf-8") as f:
        json.dump(all_rows, f, ensure_ascii=False, indent=2)

    out_graph = os.path.join(args.local_out_dir, "graph_export.json")
    with open(out_graph, "w", encoding="utf-8") as f:
        json.dump(graph_export, f, ensure_ascii=False, indent=2)

    out_pen = os.path.join(args.local_out_dir, "spam_text_penalty.json")
    with open(out_pen, "w", encoding="utf-8") as f:
        json.dump(penalty_map, f, ensure_ascii=False)

    summary = {
        "elapsed_seconds": elapsed,
        "lsh_cluster_rows": len(lsh_rows),
        "pagerank_rows": len(pr_rows),
        "tsundere_rows": len(tsundere_rows),
        "penalty_norm_texts": len(penalty_map),
        "bipartite_nodes": graph_export.get("total_bipartite_nodes", 0),
        "exported_graph_edges": len(graph_export.get("edges", [])),
    }
    with open(os.path.join(args.local_out_dir, "lsh_graph_summary.json"), "w", encoding="utf-8") as f:
        json.dump(summary, f, ensure_ascii=False, indent=2)

    print("=== LSH + PageRank SUMMARY ===")
    print(json.dumps(summary, ensure_ascii=False, indent=2))

    if args.write_mysql:
        upsert_mysql_table9(
            all_rows, args.mysql_host, args.mysql_port, args.mysql_user, args.mysql_password, args.mysql_db
        )

    spark.stop()


if __name__ == "__main__":
    main()
