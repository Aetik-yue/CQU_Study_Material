<template>
  <div class="cn">
    <!-- 操作条 -->
    <section class="bar">
      <div class="auth">
        <label for="tok">管理令牌</label>
        <el-input
          id="tok"
          v-model="adminToken"
          placeholder="X-Admin-Token"
          show-password
          class="tok"
          @change="saveToken"
        />
        <el-button text type="primary" @click="fillDemoToken">填入默认令牌</el-button>
        <span :class="['state', adminToken ? 'ok' : 'off']">
          {{ adminToken ? '已配置，可执行采集与新增' : '未配置，当前只读' }}
        </span>
      </div>
      <div class="acts">
        <el-button @click="dialog = true">新增数据源</el-button>
        <el-button @click="loadData">刷新日志</el-button>
        <el-button type="primary" :loading="crawling" @click="runAll">立即采集全部栏目</el-button>
      </div>
    </section>

    <section class="panel">
      <h3 class="p-title">数据源<em>仅允许 news.cqu.edu.cn 与 www.cqu.edu.cn，其余域名会被拒绝</em></h3>
      <el-table :data="sources" size="large" class="tbl">
        <el-table-column label="栏目" min-width="150">
          <template #default="{ row }">
            <span class="cat-tag" :style="{ '--c': catColor(row.categoryName) }">{{ row.categoryName }}</span>
            <code class="code">{{ row.sourceCode }}</code>
          </template>
        </el-table-column>
        <el-table-column prop="listUrl" label="列表页地址" min-width="300" show-overflow-tooltip />
        <el-table-column prop="parserType" label="解析策略" width="150">
          <template #default="{ row }"><code class="code">{{ row.parserType }}</code></template>
        </el-table-column>
        <el-table-column label="已入库" width="90" align="right">
          <template #default="{ row }"><span class="n">{{ row.totalCrawled }}</span></template>
        </el-table-column>
        <el-table-column label="启用" width="80" align="center">
          <template #default="{ row }">
            <el-switch :model-value="row.enabled" @change="() => toggle(row.sourceCode)" />
          </template>
        </el-table-column>
        <el-table-column label="" width="150" align="right">
          <template #default="{ row }">
            <el-button link type="primary" :disabled="crawling" @click="runOne(row.sourceCode)">只采集此栏目</el-button>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <section class="panel">
      <h3 class="p-title">采集记录<em>最近 30 次，重复链接会自动跳过</em></h3>
      <el-table :data="logs" size="large" class="tbl" empty-text="暂无记录，点击「立即采集全部栏目」开始">
        <el-table-column label="时间" min-width="150">
          <template #default="{ row }"><span class="n-s">{{ fmt(row.startedAt) }}</span></template>
        </el-table-column>
        <el-table-column label="栏目" width="110">
          <template #default="{ row }"><code class="code">{{ row.sourceCode }}</code></template>
        </el-table-column>
        <el-table-column label="触发" width="110">
          <template #default="{ row }">{{ triggerText[row.triggerType] || row.triggerType }}</template>
        </el-table-column>
        <el-table-column label="结果" width="100">
          <template #default="{ row }">
            <span :class="['res', row.status]"><i></i>{{ statusText[row.status] || row.status }}</span>
          </template>
        </el-table-column>
        <el-table-column label="发现" width="80" align="right">
          <template #default="{ row }"><span class="n">{{ row.totalFound }}</span></template>
        </el-table-column>
        <el-table-column label="新增" width="80" align="right">
          <template #default="{ row }"><span class="n add">+{{ row.newlySaved }}</span></template>
        </el-table-column>
        <el-table-column label="跳过" width="80" align="right">
          <template #default="{ row }"><span class="n">{{ row.skippedDuplicate }}</span></template>
        </el-table-column>
        <el-table-column label="失败" width="80" align="right">
          <template #default="{ row }"><span :class="['n', { bad: row.failedCount > 0 }]">{{ row.failedCount }}</span></template>
        </el-table-column>
        <el-table-column label="耗时" width="100" align="right">
          <template #default="{ row }"><span class="n">{{ (row.durationMs / 1000).toFixed(1) }} s</span></template>
        </el-table-column>
      </el-table>
    </section>

    <el-dialog v-model="dialog" title="新增数据源" width="480px">
      <el-form :model="form" label-position="top">
        <el-form-item label="数据源编码（字母、数字、下划线）">
          <el-input v-model="form.sourceCode" placeholder="例如 jhnews" />
        </el-form-item>
        <el-form-item label="数据源名称">
          <el-input v-model="form.sourceName" placeholder="例如 菁华时评" />
        </el-form-item>
        <el-form-item label="栏目名称">
          <el-input v-model="form.categoryName" placeholder="例如 菁华时评" />
        </el-form-item>
        <el-form-item label="列表页地址">
          <el-input v-model="form.listUrl" placeholder="https://news.cqu.edu.cn/archives/jhnews/index.html" />
        </el-form-item>
        <el-form-item label="解析策略">
          <el-select v-model="form.parserType" style="width: 100%">
            <el-option label="CQU_NEWS_V2（重庆大学新闻网）" value="CQU_NEWS_V2" />
            <el-option label="CQU_MAIN_SITE（重庆大学主站）" value="CQU_MAIN_SITE" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="addSource">添加数据源</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { crawlerApi } from '../api'
import { catColor } from '../theme'

const emit = defineEmits(['crawled', 'running'])

const DEMO = 'CQU-NewsPulse-2026'
const adminToken = ref(localStorage.getItem('cqu_admin_token') || DEMO)
const sources = ref([])
const logs = ref([])
const crawling = ref(false)
const dialog = ref(false)
const blank = () => ({ sourceCode: '', sourceName: '', categoryName: '', listUrl: '', parserType: 'CQU_NEWS_V2' })
const form = ref(blank())

const triggerText = { MANUAL: '手动', SCHEDULED: '定时', STARTUP: '启动时' }
const statusText = { SUCCESS: '成功', PARTIAL: '部分成功', FAILED: '失败' }

const persistToken = () => localStorage.setItem('cqu_admin_token', adminToken.value.trim())
const saveToken = () => { persistToken(); ElMessage.success('令牌已保存') }
const fillDemoToken = () => { adminToken.value = DEMO; saveToken() }
const fmt = (t) => (t ? String(t).replace('T', ' ').slice(0, 19) : '—')

const loadData = async () => {
  try {
    const [s, l] = await Promise.all([crawlerApi.sources(), crawlerApi.logs()])
    sources.value = s || []
    logs.value = l || []
  } catch (e) {
    ElMessage.error(`加载失败：${e.message}`)
  }
}

const withCrawling = async (fn) => {
  persistToken()
  crawling.value = true
  emit('running', true)
  try {
    await fn()
    await loadData()
    emit('crawled')
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    crawling.value = false
    emit('running', false)
  }
}

const runAll = () =>
  withCrawling(async () => {
    const res = await crawlerApi.runAll()
    const n = (res || []).reduce((a, i) => a + (i.newlySaved || 0), 0)
    ElMessage.success(n ? `采集完成，新增 ${n} 篇` : '采集完成，没有新增内容')
  })

const runOne = (code) =>
  withCrawling(async () => {
    const r = await crawlerApi.runSingle(code)
    ElMessage.success(`${code}：新增 ${r?.newlySaved ?? 0} 篇，跳过重复 ${r?.skippedDuplicate ?? 0} 篇`)
  })

const toggle = async (code) => {
  persistToken()
  try {
    await crawlerApi.toggleSource(code)
    await loadData()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

const addSource = async () => {
  persistToken()
  try {
    await crawlerApi.addSource(form.value)
    ElMessage.success('数据源已添加')
    dialog.value = false
    form.value = blank()
    await loadData()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

onMounted(() => { persistToken(); loadData() })
</script>

<style scoped>
.cn {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 14px;
  padding: 14px 20px;
  background: var(--paper);
  border: 1px solid var(--line);
  border-left: 4px solid var(--ginkgo);
  border-radius: var(--radius);
}

.auth {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.auth label {
  font-size: 14px;
  font-weight: 600;
}

.tok {
  width: 240px;
}

.state {
  font-size: 13px;
}

.state.ok {
  color: var(--moss);
}

.state.off {
  color: var(--ink-4);
}

.panel {
  background: var(--paper);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  padding: 20px 24px 10px;
}

.p-title {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin: 0 0 6px;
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

.tbl {
  --el-table-header-bg-color: transparent;
  --el-table-header-text-color: #93a0a8;
  --el-table-border-color: #e9edf0;
  --el-table-row-hover-bg-color: #f6f8f9;
}

.code {
  margin-left: 8px;
  font-family: var(--mono);
  font-size: 12px;
  color: var(--ink-3);
}

.n,
.n-s {
  font-family: var(--num);
  font-weight: 500;
  font-size: 17px;
  font-variant-numeric: tabular-nums;
}

.n-s {
  font-family: var(--sans);
  font-size: 13px;
  color: var(--ink-3);
}

.n.add {
  color: var(--moss);
  font-weight: 600;
}

.n.bad {
  color: var(--rust);
  font-weight: 600;
}

.res {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
}

.res i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--ink-4);
}

.res.SUCCESS i { background: var(--moss); }
.res.PARTIAL i { background: var(--ginkgo); }
.res.FAILED i { background: var(--rust); }
</style>
