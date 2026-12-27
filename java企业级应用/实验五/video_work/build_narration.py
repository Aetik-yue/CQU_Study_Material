# -*- coding: utf-8 -*-
"""把 9 段配音按采样点精确拼成 narration.wav，并输出 timeline.json。"""
import json
import pathlib
import wave

BASE = pathlib.Path(__file__).resolve().parent
AUDIO = BASE / "audio"
SR, BYTES = 44100, 4

LEAD_IN = 1.0
TAIL_OUT = 1.5

# (段号, 段名, 段后停顿秒数, 字幕显示文本)
SEGS = [
    (1, "开场", 0.6,
     "各位老师好，我是 2024 级计算机科学与技术三班的严浩睿，学号 20240395。"
     "这次演示的是我的实验五项目：基于网络爬虫的新闻网站。"),
    (2, "项目定位", 0.8,
     "这个系统叫 CQU NewsPulse，是一个面向校园师生的新闻智能聚合与检索平台。"
     "它从重庆大学新闻网的五个官方专栏定时抓取新闻，解析成结构化数据存进数据库，再通过前端展示出来。"
     "目前库里一共收录了 49 篇新闻，最近一次采集是 12 月 1 号晚上七点半。"),
    (3, "门户A", 0.8,
     "首页是按报刊样式编排的。左边是头条和日期栏，右边是阅读榜，最下面是热词云。"
     "上方这排是栏目筛选。点「重大要闻」，列表就只留这一个栏目的新闻，15 篇。"
     "搜索框支持标题、摘要、关键词和供稿单位联合检索，旁边还能限定日期区间，"
     "排序可以按最新发布、阅读量或者点赞数切换。"),
    (4, "门户B", 1.0,
     "点开任意一篇，会进入沉浸式阅读视图。标题放大，正文按三栏字号排版，右上角可以切换字号。"
     "底部能跳转原文，也能点赞和收藏，收藏的文章会进「我的收藏」。"
     "右下角的热词云按词频生成，字号越大出现越多。"
     "点任意一个词，比如「十五五」，页面会自动回到资讯页，并按这个词做全文检索。"),
    (5, "数据分析", 1.0,
     "第二个模块是数据分析看板。顶部是整体概览：49 篇新闻，重大要闻占 31%，"
     "累计阅读 5 次，累计点赞 4 次，已收藏 1 篇，启用栏目 5 个。"
     "下面三张图都是 ECharts 画的。环形图是栏目构成，四个栏目的篇数分布一目了然。"
     "柱状图是最近 14 个发布日每天的新闻数量，能看出 11 月 17 号是发布高峰，一天 4 篇。"
     "最下面是高频关键词 Top 15，横轴是出现频次。点任意一根柱条，同样会跳回资讯页执行检索。"),
    (6, "爬虫A", 0.8,
     "第三个模块是爬虫调度控制台。爬虫和改配置这类写操作都要校验管理令牌，"
     "这里显示已配置，可以执行采集。数据源列表里是五个校内专栏。"
     "注意上面这行提示：只允许 news.cqu.edu.cn 和 www.cqu.edu.cn，其余域名会被拒绝。"
     "这是为了防 SSRF 攻击，爬虫不能被利用去探测校内其他服务。"),
    (7, "爬虫B", 1.0,
     "新增数据源的时候，除了填地址，还要过 SSRF 校验，包括域名白名单和内网 IP 拦截。"
     "最下面是采集审计日志，记录最近 30 次任务。"
     "看这一行：发现 15 条，新增 0，跳过 15。跳过 15 是因为这些链接之前已经抓过了。"
     "系统在入库前会先对规范化后的 URL 算 64 位 SHA-256，"
     "库里已经有相同摘要的记录就直接跳过，不重复存。"),
    (8, "技术亮点", 1.0,
     "技术上这个项目用了五种设计模式：模板方法、策略、工厂、观察者和拦截器。"
     "后端是 Spring Boot 3.3.5 加 Java 21，前端是 Vue 3 加 Vite。"),
    (9, "结尾", 0.0,
     "以上就是实验五的全部内容。这个系统实现了从网页定时抓取、HTML 结构化解析、"
     "跨栏目去重入库，到前端聚合阅读、可视化分析和爬虫审计的完整闭环。谢谢老师。"),
]


def read_wav(path):
    with wave.open(str(path), "rb") as w:
        assert w.getframerate() == SR, f"{path} 采样率 {w.getframerate()}"
        assert w.getnchannels() == 2, f"{path} 声道 {w.getnchannels()}"
        assert w.getsampwidth() == 2, f"{path} 位深 {w.getsampwidth()}"
        return w.readframes(w.getnframes())


def sil(sec):
    return b"\x00" * int(round(sec * SR)) * BYTES


def main():
    chunks, timeline = [], []
    t = 0

    chunks.append(sil(LEAD_IN))
    t += int(round(LEAD_IN * SR))

    for seg, name, gap, display in SEGS:
        data = read_wav(AUDIO / f"seg{seg:02d}.wav")
        n = len(data) // BYTES
        start = t / SR
        chunks.append(data)
        t += n
        end = t / SR
        timeline.append({
            "seg": seg, "name": name, "start": round(start, 3), "end": round(end, 3),
            "duration": round(end - start, 3), "display": display,
        })
        if gap > 0:
            chunks.append(sil(gap))
            t += int(round(gap * SR))

    chunks.append(sil(TAIL_OUT))
    t += int(round(TAIL_OUT * SR))

    out = BASE / "narration.wav"
    with wave.open(str(out), "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        for c in chunks:
            w.writeframes(c)

    total = t / SR
    (BASE / "timeline.json").write_text(
        json.dumps({"total": round(total, 3), "segments": timeline},
                   ensure_ascii=False, indent=2), encoding="utf-8")

    print(f"拼接完成 {total:.3f} 秒 = {total/60:.2f} 分钟")
    for s in timeline:
        print(f"  seg{s['seg']:02d} {s['name']:<8} {s['start']:8.3f} -> {s['end']:8.3f}  ({s['duration']:6.3f}s)")


if __name__ == "__main__":
    main()
