<template>
  <div class="shell">
    <!-- 刊头 -->
    <header class="masthead">
      <MastheadContours />
      <div class="masthead-inner">
        <div class="mast-top">
          <a class="wordmark" href="#" @click.prevent="go('portal')">
            <span class="wm-cn">重大新闻</span>
            <span class="wm-en">NEWSPULSE · CQU</span>
          </a>

          <nav class="tabs" aria-label="主导航">
            <button
              v-for="t in tabs"
              :key="t.key"
              :class="['tab', { active: activeTab === t.key }]"
              :aria-current="activeTab === t.key ? 'page' : undefined"
              @click="go(t.key)"
            >
              {{ t.label }}
            </button>
          </nav>
        </div>

        <div class="mast-strip">
          <span>{{ today }}</span>
          <span class="sep" aria-hidden="true"></span>
          <span>来自重庆大学新闻网 {{ stats.activeSources ?? '—' }} 个栏目</span>
          <span class="sep" aria-hidden="true"></span>
          <span>已收录 <b class="num">{{ stats.totalArticles ?? '—' }}</b> 篇</span>
          <span class="sep" aria-hidden="true"></span>
          <span class="live">
            <i :class="['dot', { busy: crawling }]"></i>
            {{ crawling ? '正在采集…' : lastCrawlText }}
          </span>
        </div>
      </div>
    </header>

    <main class="page">
      <PortalView
        v-show="activeTab === 'portal'"
        ref="portalRef"
        :stats="stats"
        @changed="refreshMeta"
      />
      <AnalyticsView
        v-if="activeTab === 'analytics'"
        :stats="stats"
        @search-keyword="searchFromAnalytics"
      />
      <CrawlerConsole
        v-if="activeTab === 'console'"
        @crawled="onCrawled"
        @running="(v) => (crawling = v)"
      />
    </main>

    <footer class="foot">
      新闻内容版权归重庆大学新闻网所有 · 本站仅用于《Java企业级应用》课程实验 · 每 30 分钟自动同步一次
    </footer>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { newsApi, crawlerApi } from './api'
import { todayLabel } from './theme'
import MastheadContours from './components/MastheadContours.vue'
import PortalView from './components/PortalView.vue'
import AnalyticsView from './components/AnalyticsView.vue'
import CrawlerConsole from './components/CrawlerConsole.vue'

const tabs = [
  { key: 'portal', label: '校园资讯' },
  { key: 'analytics', label: '数据分析' },
  { key: 'console', label: '爬虫控制台' }
]

const activeTab = ref('portal')
const stats = ref({})
const lastCrawlAt = ref(null)
const crawling = ref(false)
const portalRef = ref(null)
const today = todayLabel()

const lastCrawlText = computed(() => {
  if (!lastCrawlAt.value) return '尚未采集'
  const t = String(lastCrawlAt.value).replace('T', ' ')
  return `最近采集 ${t.slice(5, 16)}`
})

const go = (key) => {
  activeTab.value = key
  window.scrollTo({ top: 0 })
}

const refreshMeta = async () => {
  try {
    const [st, logs] = await Promise.all([newsApi.stats(), crawlerApi.logs()])
    stats.value = st || {}
    lastCrawlAt.value = logs?.[0]?.startedAt || null
  } catch (e) {
    // 刊头信息加载失败不打断阅读
  }
}

const onCrawled = async () => {
  await refreshMeta()
  portalRef.value?.reload()
}

const searchFromAnalytics = (kw) => {
  go('portal')
  portalRef.value?.searchByKeyword(kw)
}

onMounted(refreshMeta)
</script>

<style scoped>
.shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

/* ---------- 刊头 ---------- */
.masthead {
  position: relative;
  overflow: hidden;
  background: var(--ink);
  color: #e8eef2;
}

.masthead-inner {
  position: relative;
  max-width: 1280px;
  margin: 0 auto;
  padding: 26px 32px 0;
}

.mast-top {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  flex-wrap: wrap;
}

.wordmark {
  display: flex;
  align-items: baseline;
  gap: 14px;
  color: inherit;
  text-decoration: none;
}

.wm-cn {
  font-family: var(--serif);
  font-weight: 900;
  font-size: 38px;
  letter-spacing: 0.08em;
  line-height: 1;
  color: #ffffff;
}

.wm-en {
  font-family: var(--num);
  font-weight: 500;
  font-size: 14px;
  letter-spacing: 0.32em;
  color: var(--ginkgo);
}

.tabs {
  display: flex;
  gap: 4px;
}

.tab {
  position: relative;
  border: none;
  background: transparent;
  color: #a9b7c2;
  font-size: 15px;
  padding: 10px 16px 14px;
  cursor: pointer;
  transition: color 0.2s;
}

.tab:hover {
  color: #ffffff;
}

.tab.active {
  color: #ffffff;
  font-weight: 600;
}

.tab.active::after {
  content: '';
  position: absolute;
  left: 16px;
  right: 16px;
  bottom: 0;
  height: 3px;
  background: var(--ginkgo);
  border-radius: 3px 3px 0 0;
}

.mast-strip {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 14px;
  margin-top: 18px;
  padding: 11px 0 12px;
  border-top: 1px solid rgba(255, 255, 255, 0.12);
  font-size: 13px;
  color: #a9b7c2;
}

.mast-strip .num {
  font-family: var(--num);
  font-weight: 600;
  font-size: 16px;
  color: #ffffff;
  letter-spacing: 0.02em;
}

.sep {
  width: 1px;
  height: 11px;
  background: rgba(255, 255, 255, 0.2);
}

.live {
  display: inline-flex;
  align-items: center;
  gap: 7px;
}

.dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #6fbf95;
  box-shadow: 0 0 0 3px rgba(111, 191, 149, 0.18);
}

.dot.busy {
  background: var(--ginkgo);
  box-shadow: 0 0 0 3px rgba(224, 162, 27, 0.22);
  animation: pulse 1.1s ease-in-out infinite;
}

@keyframes pulse {
  50% {
    opacity: 0.35;
  }
}

/* ---------- 主体 ---------- */
.page {
  flex: 1;
  width: 100%;
  max-width: 1280px;
  margin: 0 auto;
  padding: 28px 32px 48px;
}

.foot {
  text-align: center;
  font-size: 12px;
  color: var(--ink-4);
  padding: 20px 16px 28px;
  border-top: 1px solid var(--line);
}

@media (max-width: 760px) {
  .masthead-inner,
  .page {
    padding-left: 16px;
    padding-right: 16px;
  }

  .wm-cn {
    font-size: 30px;
  }

  .tab {
    padding: 10px 10px 12px;
    font-size: 14px;
  }

  .tab.active::after {
    left: 10px;
    right: 10px;
  }
}
</style>
