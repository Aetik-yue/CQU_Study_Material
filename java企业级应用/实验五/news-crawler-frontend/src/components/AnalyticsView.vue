<template>
  <div class="an">
    <!-- 数据简报：一句话结论 + 无卡片的数字带 -->
    <section class="brief">
      <p class="lede">
        <template v-if="top">
          已收录 <b>{{ stats.totalArticles }}</b> 篇新闻，
          其中<b :style="{ color: catColor(top.name) }">{{ top.name }}</b>最多，占 {{ topShare }}%
        </template>
        <template v-else>还没有数据，请先到「爬虫控制台」采集一次。</template>
      </p>
      <dl class="figs">
        <div>
          <dt>累计阅读</dt>
          <dd>{{ stats.totalViews ?? 0 }}</dd>
        </div>
        <div>
          <dt>累计点赞</dt>
          <dd>{{ stats.totalLikes ?? 0 }}</dd>
        </div>
        <div>
          <dt>已收藏</dt>
          <dd>{{ stats.totalStarred ?? 0 }}</dd>
        </div>
        <div>
          <dt>启用栏目</dt>
          <dd>{{ stats.activeSources ?? 0 }}</dd>
        </div>
      </dl>
    </section>

    <div class="grid">
      <section class="panel">
        <h3 class="p-title">栏目构成<em>各栏目已收录篇数</em></h3>
        <div ref="pieRef" class="box"></div>
      </section>
      <section class="panel wide">
        <h3 class="p-title">近 14 个发布日<em>每个发布日的新闻篇数</em></h3>
        <div ref="lineRef" class="box"></div>
      </section>
      <section class="panel full">
        <h3 class="p-title">高频关键词 Top 15<em>点击柱条，回到资讯页按该词检索</em></h3>
        <div ref="barRef" class="box tall"></div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount, watch, nextTick } from 'vue'
import * as echarts from 'echarts'
import { catColor, INK, CQU_BLUE } from '../theme'

const props = defineProps({ stats: { type: Object, default: () => ({}) } })
const emit = defineEmits(['search-keyword'])

const pieRef = ref(null)
const lineRef = ref(null)
const barRef = ref(null)
let pie, line, bar

const top = computed(() => props.stats.categoryDistribution?.[0] || null)
const topShare = computed(() => {
  const t = props.stats.totalArticles
  return top.value && t ? Math.round((top.value.value / t) * 100) : 0
})

const axisText = { color: '#5b6b76', fontSize: 12 }
const gridLine = { lineStyle: { color: '#e9edf0' } }

const render = () => {
  if (!pieRef.value || !lineRef.value || !barRef.value) return
  pie ||= echarts.init(pieRef.value)
  line ||= echarts.init(lineRef.value)
  if (!bar) {
    bar = echarts.init(barRef.value)
    bar.on('click', (p) => p.name && emit('search-keyword', p.name))
  }

  const cats = (props.stats.categoryDistribution || []).map((c) => ({
    ...c,
    itemStyle: { color: catColor(c.name) }
  }))
  pie.setOption({
    tooltip: { trigger: 'item', formatter: '{b}：{c} 篇（{d}%）' },
    legend: { orient: 'vertical', right: 8, top: 'middle', icon: 'roundRect', itemWidth: 10, itemHeight: 10, textStyle: { color: INK, fontSize: 13 } },
    series: [{
      type: 'pie',
      radius: ['52%', '78%'],
      center: ['38%', '50%'],
      itemStyle: { borderColor: '#fff', borderWidth: 3 },
      label: { show: true, position: 'center', formatter: () => `{n|${props.stats.totalArticles ?? 0}}\n{t|篇}`, rich: { n: { fontFamily: 'Barlow Condensed', fontSize: 40, fontWeight: 600, color: INK, lineHeight: 42 }, t: { fontSize: 13, color: '#93a0a8' } } },
      emphasis: { label: { show: true } },
      data: cats
    }]
  })

  const trend = props.stats.dailyTrend || []
  line.setOption({
    tooltip: { trigger: 'axis' },
    grid: { left: 36, right: 12, top: 16, bottom: 28 },
    xAxis: { type: 'category', data: trend.map((i) => i.date.slice(5)), axisLine: { lineStyle: { color: '#dce2e6' } }, axisTick: { show: false }, axisLabel: axisText },
    yAxis: { type: 'value', minInterval: 1, splitLine: gridLine, axisLabel: axisText },
    series: [{
      name: '发文数',
      type: 'bar',
      barWidth: '46%',
      data: trend.map((i) => i.count),
      itemStyle: { color: CQU_BLUE, borderRadius: [3, 3, 0, 0] }
    }]
  })

  const kws = [...(props.stats.topKeywords || [])].reverse()
  bar.setOption({
    tooltip: { trigger: 'axis', axisPointer: { type: 'none' } },
    grid: { left: 84, right: 28, top: 8, bottom: 24 },
    xAxis: { type: 'value', minInterval: 1, splitLine: gridLine, axisLabel: axisText },
    yAxis: { type: 'category', data: kws.map((k) => k.name), axisLine: { show: false }, axisTick: { show: false }, axisLabel: { color: INK, fontSize: 13, fontFamily: 'Noto Serif SC' } },
    series: [{
      name: '出现篇数',
      type: 'bar',
      barWidth: 12,
      data: kws.map((k) => k.value),
      itemStyle: { color: INK, borderRadius: [0, 3, 3, 0] },
      emphasis: { itemStyle: { color: CQU_BLUE } },
      label: { show: true, position: 'right', color: '#5b6b76', fontFamily: 'Barlow Condensed', fontSize: 14 }
    }]
  })
}

const resize = () => {
  pie?.resize()
  line?.resize()
  bar?.resize()
}

watch(() => props.stats, async () => { await nextTick(); render() }, { deep: true })

onMounted(async () => {
  await nextTick()
  render()
  window.addEventListener('resize', resize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  pie?.dispose(); line?.dispose(); bar?.dispose()
})
</script>

<style scoped>
.brief {
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(0, 1fr);
  gap: 40px;
  align-items: end;
  padding-bottom: 26px;
  border-bottom: 2px solid var(--ink);
  margin-bottom: 28px;
}

.lede {
  margin: 0;
  font-family: var(--serif);
  font-weight: 600;
  font-size: 24px;
  line-height: 1.7;
  color: var(--ink);
}

.lede b {
  font-weight: 900;
}

.figs {
  margin: 0;
  display: grid;
  grid-template-columns: repeat(4, 1fr);
}

.figs > div {
  padding: 0 0 0 16px;
  border-left: 1px solid var(--line);
}

.figs dt {
  font-size: 12px;
  letter-spacing: 0.08em;
  color: var(--ink-4);
}

.figs dd {
  margin: 2px 0 0;
  font-family: var(--num);
  font-weight: 600;
  font-size: 44px;
  line-height: 1.1;
  color: var(--ink);
}

.grid {
  display: grid;
  grid-template-columns: 1fr 1.5fr;
  gap: 24px;
}

.panel {
  background: var(--paper);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  padding: 20px 24px 12px;
}

.panel.full {
  grid-column: 1 / -1;
}

.p-title {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin: 0 0 8px;
  font-family: var(--serif);
  font-weight: 900;
  font-size: 18px;
}

.p-title em {
  font-style: normal;
  font-family: var(--sans);
  font-weight: 400;
  font-size: 12px;
  color: var(--ink-4);
}

.box {
  width: 100%;
  height: 300px;
}

.box.tall {
  height: 400px;
}

@media (max-width: 900px) {
  .brief,
  .grid {
    grid-template-columns: 1fr;
  }

  .lede {
    font-size: 21px;
  }
}
</style>
