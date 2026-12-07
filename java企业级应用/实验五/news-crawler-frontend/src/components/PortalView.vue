<template>
  <div class="portal">
    <!-- 栏目导航：颜色即栏目，与图表、数据源表一致 -->
    <div class="cats" role="tablist">
      <button
        v-for="c in categories"
        :key="c.label"
        role="tab"
        :aria-selected="isActive(c)"
        :class="['cat', { active: isActive(c) }]"
        :style="{ '--c': c.color }"
        @click="pick(c)"
      >
        <i v-if="c.color" class="chip"></i>{{ c.label }}
      </button>
    </div>

    <div class="tools">
      <el-input
        v-model="query.keyword"
        placeholder="搜索标题、摘要、关键词或供稿单位"
        clearable
        class="t-search"
        @keyup.enter="load(0)"
        @clear="load(0)"
      >
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>
      <el-date-picker
        v-model="dateRange"
        type="daterange"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        value-format="YYYY-MM-DD"
        class="t-date"
        @change="load(0)"
      />
      <el-select v-model="query.sortBy" class="t-sort" @change="load(0)">
        <el-option label="最新发布" value="latest" />
        <el-option label="阅读最多" value="hottest" />
        <el-option label="点赞最多" value="mostLiked" />
      </el-select>
      <el-button class="t-btn" @click="load(0)">检索</el-button>
      <el-button class="t-btn" @click="exportCsv">导出 CSV</el-button>
    </div>

    <div class="layout">
      <section v-loading="loading" class="feed" aria-live="polite">
        <!-- 头条 -->
        <article v-if="lead" class="lead" @click="open(lead.id)">
          <div class="lead-img" :style="{ '--c': catColor(lead.category) }">
            <img v-if="lead.coverImageUrl" :src="lead.coverImageUrl" :alt="lead.title" />
            <span v-else class="lead-ph">{{ lead.category }}</span>
          </div>
          <div class="lead-txt">
            <span class="cat-tag" :style="{ '--c': catColor(lead.category) }">{{ lead.category }}</span>
            <h2 class="lead-title">{{ lead.title }}</h2>
            <p class="lead-sum">{{ lead.summary }}</p>
            <div class="meta">
              <span>{{ lead.publishDate }}</span>
              <span>{{ lead.sourceDept }}</span>
              <span class="num-s">{{ lead.viewCount }} 阅读</span>
            </div>
          </div>
        </article>

        <!-- 列表：左侧日期栏，右侧标题与摘要，右端缩略图 -->
        <ul v-if="rest.length" class="rows">
          <li v-for="a in rest" :key="a.id" class="row" @click="open(a.id)">
            <div class="date" :style="{ '--c': catColor(a.category) }">
              <span class="d-day">{{ splitDate(a.publishDate).day }}</span>
              <span class="d-mon">{{ splitDate(a.publishDate).month }}</span>
            </div>

            <div class="r-body">
              <span class="cat-tag" :style="{ '--c': catColor(a.category) }">{{ a.category }}</span>
              <h3 class="r-title">{{ a.title }}</h3>
              <p class="r-sum">{{ a.summary }}</p>
              <div class="r-foot">
                <span class="meta-dept">{{ a.sourceDept }}</span>
                <span class="kws">
                  <button
                    v-for="k in splitKeywords(a.keywords).slice(0, 3)"
                    :key="k"
                    class="kw"
                    @click.stop="searchByKeyword(k)"
                  >{{ k }}</button>
                </span>
                <span class="acts" @click.stop>
                  <span class="num-s" title="阅读量">{{ a.viewCount }} 阅读</span>
                  <button class="act" :title="'点赞'" @click="like(a)">
                    <el-icon><Pointer /></el-icon>{{ a.likedCount }}
                  </button>
                  <button :class="['act', { on: a.starred }]" title="收藏" @click="star(a)">
                    <el-icon><StarFilled v-if="a.starred" /><Star v-else /></el-icon>
                  </button>
                </span>
              </div>
            </div>

            <div v-if="a.coverImageUrl" class="r-thumb">
              <img :src="a.coverImageUrl" :alt="a.title" loading="lazy" />
            </div>
          </li>
        </ul>

        <div v-if="!loading && !articles.length" class="empty">
          <p class="empty-t">没有找到符合条件的新闻</p>
          <p class="empty-s">试试放宽日期范围、清除关键词，或到「爬虫控制台」立即采集一次。</p>
          <el-button @click="reset">清除全部筛选</el-button>
        </div>

        <div v-if="total > query.size" class="pager">
          <el-pagination
            background
            layout="prev, pager, next"
            :total="total"
            :page-size="query.size"
            :current-page="query.page + 1"
            @current-change="(p) => load(p - 1)"
          />
        </div>
      </section>

      <aside class="side">
        <section class="block">
          <h4 class="b-title"><span>阅读榜</span><em>按累计阅读量</em></h4>
          <ol class="hot">
            <li v-for="(h, i) in hot" :key="h.id" @click="open(h.id)">
              <span :class="['rk', { top: i < 3 }]">{{ i + 1 }}</span>
              <div>
                <p class="h-t">{{ h.title }}</p>
                <p class="h-m">{{ h.category }} · {{ h.viewCount }} 阅读</p>
              </div>
            </li>
          </ol>
        </section>

        <section class="block">
          <h4 class="b-title"><span>热词</span><em>字号越大出现越多</em></h4>
          <div class="cloud">
            <button
              v-for="k in cloud"
              :key="k.name"
              class="cw"
              :style="{ fontSize: k.size + 'px', opacity: k.alpha }"
              @click="searchByKeyword(k.name)"
            >{{ k.name }}</button>
          </div>
        </section>
      </aside>
    </div>

    <ArticleReader
      v-model="drawer"
      :article="current"
      @like="like"
      @star="star"
    />
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { newsApi } from '../api'
import { CATEGORY_COLORS, catColor, splitDate, splitKeywords } from '../theme'
import ArticleReader from './ArticleReader.vue'

const props = defineProps({ stats: { type: Object, default: () => ({}) } })
const emit = defineEmits(['changed'])

const categories = [
  { label: '全部', value: '', color: null },
  ...Object.entries(CATEGORY_COLORS).map(([label, color]) => ({ label, value: label, color })),
  { label: '我的收藏', value: '__STAR__', color: '#E0A21B', star: true }
]

const loading = ref(false)
const articles = ref([])
const total = ref(0)
const hot = ref([])
const dateRange = ref(null)
const drawer = ref(false)
const current = ref(null)

const query = ref({ category: '', starredOnly: false, keyword: '', sortBy: 'latest', page: 0, size: 11 })

const lead = computed(() => (query.value.page === 0 ? articles.value[0] : null))
const rest = computed(() => (query.value.page === 0 ? articles.value.slice(1) : articles.value))

const cloud = computed(() => {
  const list = props.stats.topKeywords || []
  if (!list.length) return []
  const max = Math.max(...list.map((k) => k.value))
  const min = Math.min(...list.map((k) => k.value))
  return list.map((k) => {
    const r = max === min ? 0.5 : (k.value - min) / (max - min)
    return { name: k.name, size: Math.round(13 + r * 8), alpha: (0.62 + r * 0.38).toFixed(2) }
  })
})

const isActive = (c) =>
  c.star ? query.value.starredOnly : !query.value.starredOnly && query.value.category === c.value

const pick = (c) => {
  query.value.starredOnly = !!c.star
  query.value.category = c.star ? '' : c.value
  load(0)
}

const load = async (page = 0) => {
  query.value.page = page
  loading.value = true
  try {
    const q = query.value
    const data = await newsApi.list({
      category: q.category || undefined,
      starredOnly: q.starredOnly,
      keyword: q.keyword?.trim() || undefined,
      startDate: dateRange.value?.[0] || undefined,
      endDate: dateRange.value?.[1] || undefined,
      sortBy: q.sortBy,
      page: q.page,
      size: q.size
    })
    articles.value = data?.content || []
    total.value = data?.totalElements || 0
  } catch (e) {
    ElMessage.error(`新闻列表加载失败：${e.message}`)
  } finally {
    loading.value = false
  }
}

const loadHot = async () => {
  try {
    hot.value = (await newsApi.hot()) || []
  } catch (e) {
    /* 侧栏失败不影响主列表 */
  }
}

const reload = async () => {
  await Promise.all([load(0), loadHot()])
}

const reset = () => {
  query.value.keyword = ''
  query.value.category = ''
  query.value.starredOnly = false
  dateRange.value = null
  load(0)
}

const searchByKeyword = (kw) => {
  query.value.keyword = kw
  query.value.category = ''
  query.value.starredOnly = false
  load(0)
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

const syncRow = (id, patch) => {
  const row = articles.value.find((a) => a.id === id)
  if (row) Object.assign(row, patch)
  const h = hot.value.find((a) => a.id === id)
  if (h) Object.assign(h, patch)
  if (current.value?.id === id) Object.assign(current.value, patch)
}

const open = async (id) => {
  try {
    const d = await newsApi.detail(id)
    current.value = d
    drawer.value = true
    syncRow(id, { viewCount: d.viewCount })
    loadHot()
    emit('changed')
  } catch (e) {
    ElMessage.error(`打开新闻失败：${e.message}`)
  }
}

const like = async (a) => {
  try {
    const u = await newsApi.like(a.id)
    syncRow(a.id, { likedCount: u.likedCount })
    emit('changed')
  } catch (e) {
    ElMessage.error(`点赞失败：${e.message}`)
  }
}

const star = async (a) => {
  try {
    const u = await newsApi.toggleStar(a.id)
    syncRow(a.id, { starred: u.starred })
    ElMessage.success(u.starred ? '已收藏' : '已取消收藏')
    if (query.value.starredOnly) load(query.value.page)
    emit('changed')
  } catch (e) {
    ElMessage.error(`收藏失败：${e.message}`)
  }
}

const exportCsv = async () => {
  try {
    const blob = await newsApi.exportCsv({
      category: query.value.category || undefined,
      keyword: query.value.keyword?.trim() || undefined
    })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = 'cqu-news-export.csv'
    a.click()
    URL.revokeObjectURL(url)
    ElMessage.success('已导出当前筛选结果')
  } catch (e) {
    ElMessage.error(`导出失败：${e.message}`)
  }
}

defineExpose({ reload, searchByKeyword })

onMounted(reload)
</script>

<style scoped>
/* ---------- 栏目导航 ---------- */
.cats {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 6px;
  border-bottom: 1px solid var(--line);
  margin-bottom: 18px;
}

.cat {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  border: none;
  background: transparent;
  padding: 10px 14px 12px;
  font-size: 15px;
  color: var(--ink-3);
  cursor: pointer;
  transition: color 0.15s;
}

.cat .chip {
  width: 8px;
  height: 8px;
  border-radius: 2px;
  background: var(--c);
}

.cat:hover {
  color: var(--ink);
}

.cat.active {
  color: var(--ink);
  font-weight: 600;
}

.cat.active::after {
  content: '';
  position: absolute;
  left: 14px;
  right: 14px;
  bottom: -1px;
  height: 3px;
  background: var(--c, var(--ink));
  border-radius: 3px 3px 0 0;
}

/* ---------- 检索行 ---------- */
.tools {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 26px;
}

.t-search {
  width: 320px;
}

.t-date {
  width: 260px;
}

.t-sort {
  width: 120px;
}

.t-btn {
  border-color: var(--line);
}

/* ---------- 双栏 ---------- */
.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: 40px;
  align-items: start;
}

/* ---------- 头条 ---------- */
.lead {
  display: grid;
  grid-template-columns: 1.15fr 1fr;
  gap: 28px;
  padding-bottom: 28px;
  border-bottom: 2px solid var(--ink);
  cursor: pointer;
}

.lead-img {
  position: relative;
  aspect-ratio: 16 / 10;
  overflow: hidden;
  border-radius: var(--radius);
  background: var(--c, var(--ink-3));
}

.lead-img img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.5s ease;
}

.lead:hover .lead-img img {
  transform: scale(1.03);
}

.lead-ph {
  display: grid;
  place-items: center;
  height: 100%;
  font-family: var(--serif);
  font-weight: 900;
  font-size: 40px;
  color: rgba(255, 255, 255, 0.35);
  letter-spacing: 0.2em;
}

.lead-txt {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 12px;
}

.lead-title {
  margin: 0;
  font-family: var(--serif);
  font-weight: 900;
  font-size: 29px;
  line-height: 1.38;
  letter-spacing: 0.01em;
  color: var(--ink);
}

.lead:hover .lead-title {
  color: var(--cqu);
}

.lead-sum {
  margin: 0;
  font-size: 15px;
  line-height: 1.85;
  color: var(--ink-3);
  display: -webkit-box;
  -webkit-line-clamp: 4;
  line-clamp: 4;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.meta {
  display: flex;
  gap: 14px;
  font-size: 13px;
  color: var(--ink-4);
}

.num-s {
  font-variant-numeric: tabular-nums;
}

/* ---------- 列表行 ---------- */
.rows {
  list-style: none;
  margin: 0;
  padding: 0;
}

.row {
  display: grid;
  grid-template-columns: 62px minmax(0, 1fr) auto;
  gap: 22px;
  padding: 24px 0;
  border-bottom: 1px solid var(--line);
  cursor: pointer;
}

.date {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  padding-top: 2px;
  border-top: 3px solid var(--c);
}

.d-day {
  font-family: var(--num);
  font-weight: 600;
  font-size: 40px;
  line-height: 1.1;
  color: var(--ink);
  margin-top: 6px;
}

.d-mon {
  font-size: 12px;
  color: var(--ink-4);
  letter-spacing: 0.1em;
}

.r-body {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.r-title {
  margin: 0;
  font-family: var(--serif);
  font-weight: 600;
  font-size: 20px;
  line-height: 1.5;
  color: var(--ink);
  transition: color 0.15s;
}

.row:hover .r-title {
  color: var(--cqu);
}

.r-sum {
  margin: 0;
  font-size: 14px;
  line-height: 1.8;
  color: var(--ink-3);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.r-foot {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 16px;
  margin-top: 4px;
  font-size: 13px;
  color: var(--ink-4);
}

.meta-dept {
  max-width: 200px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.kws {
  display: flex;
  gap: 4px;
}

.kw {
  border: none;
  background: var(--fog);
  color: var(--ink-3);
  font-size: 12px;
  padding: 2px 8px;
  border-radius: 3px;
  cursor: pointer;
}

.kw:hover {
  background: var(--cqu-soft);
  color: var(--cqu);
}

.acts {
  margin-left: auto;
  display: inline-flex;
  align-items: center;
  gap: 10px;
}

.act {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: none;
  background: transparent;
  color: var(--ink-4);
  font-size: 13px;
  cursor: pointer;
  padding: 2px 4px;
}

.act:hover {
  color: var(--cqu);
}

.act.on {
  color: var(--ginkgo);
}

.r-thumb {
  width: 168px;
  height: 112px;
  overflow: hidden;
  border-radius: 4px;
  background: var(--fog-deep);
  align-self: center;
}

.r-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

/* ---------- 空状态 / 分页 ---------- */
.empty {
  padding: 56px 0;
  text-align: center;
}

.empty-t {
  margin: 0 0 6px;
  font-family: var(--serif);
  font-weight: 600;
  font-size: 20px;
}

.empty-s {
  margin: 0 0 18px;
  color: var(--ink-3);
  font-size: 14px;
}

.pager {
  display: flex;
  justify-content: center;
  padding-top: 28px;
}

/* ---------- 侧栏 ---------- */
.side {
  position: sticky;
  top: 16px;
  display: flex;
  flex-direction: column;
  gap: 30px;
}

.b-title {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin: 0 0 14px;
  padding-bottom: 10px;
  border-bottom: 2px solid var(--ink);
}

.b-title span {
  font-family: var(--serif);
  font-weight: 900;
  font-size: 18px;
}

.b-title em {
  font-style: normal;
  font-size: 12px;
  color: var(--ink-4);
}

.hot {
  list-style: none;
  margin: 0;
  padding: 0;
}

.hot li {
  display: flex;
  gap: 12px;
  padding: 11px 0;
  border-bottom: 1px solid var(--line-soft);
  cursor: pointer;
}

.rk {
  flex: none;
  width: 22px;
  font-family: var(--num);
  font-weight: 600;
  font-size: 22px;
  line-height: 1.2;
  color: var(--ink-4);
}

.rk.top {
  color: var(--rust);
}

.h-t {
  margin: 0;
  font-size: 14px;
  line-height: 1.55;
  color: var(--ink-2);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.hot li:hover .h-t {
  color: var(--cqu);
}

.h-m {
  margin: 3px 0 0;
  font-size: 12px;
  color: var(--ink-4);
}

.cloud {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 6px 14px;
}

.cw {
  border: none;
  background: transparent;
  padding: 0;
  font-family: var(--serif);
  font-weight: 600;
  color: var(--ink);
  cursor: pointer;
}

.cw:hover {
  color: var(--cqu);
  text-decoration: underline;
  text-underline-offset: 4px;
}

@media (max-width: 1040px) {
  .layout {
    grid-template-columns: 1fr;
  }

  .side {
    position: static;
  }
}

@media (max-width: 760px) {
  .lead {
    grid-template-columns: 1fr;
  }

  .lead-title {
    font-size: 24px;
  }

  .row {
    grid-template-columns: 48px minmax(0, 1fr);
  }

  .r-thumb {
    display: none;
  }

  .t-search,
  .t-date {
    width: 100%;
  }
}
</style>
