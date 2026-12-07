<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh, Cpu, WarningFilled, CircleCheckFilled, Promotion } from '@element-plus/icons-vue'
import echarts from '@/utils/echarts'
import { accentGradient, brandGradient, chartTextColor, watchThemeChange } from '@/utils/chartTheme'
import { getGovernanceOverview, triggerCircuitDrill } from '@/api/governance'

/**
 * 微服务集群治理中心（/ops/governance，ADMIN 专属）
 * - Eureka 服务实例拓扑与 Actuator JVM 内存探测
 * - 网关动态路由流量分布 ECharts 柱状图
 * - Resilience4j 熔断器状态监控与交互式故障注入演练台
 * - X-Trace-Id 全链路调用追踪实时流
 */

const loading = ref(false)
const overview = ref({
  serviceCount: 0,
  instanceCount: 0,
  instances: [],
  gatewayStats: {
    totalRequests: 0,
    blocked4xx5xx: 0,
    rateLimitedCount: 0,
    routeHits: {}
  },
  circuitBreakers: [],
  recentTraces: []
})

const drillLoading = ref(false)
const drillResult = ref(null)

const routeChartEl = ref(null)
let routeChart = null
let unbindTheme = null

const kpiCards = computed(() => [
  { key: 'services', label: '注册微服务数', value: overview.value.serviceCount || 0 },
  { key: 'instances', label: '在线实例总数', value: overview.value.instanceCount || 0 },
  { key: 'totalReq', label: '网关累计吞吐', value: overview.value.gatewayStats?.totalRequests || 0 },
  { key: 'blocked', label: '异常/限流拦截', value: (overview.value.gatewayStats?.blocked4xx5xx || 0) + (overview.value.gatewayStats?.rateLimitedCount || 0) }
])

const loadOverview = async () => {
  loading.value = true
  try {
    const data = await getGovernanceOverview()
    if (data) {
      overview.value = data
    }
    await nextTick()
    renderRouteChart()
  } catch (e) {
    // 错误由请求层统一处理
  } finally {
    loading.value = false
  }
}

const handleDrill = async (simulateFailure) => {
  drillLoading.value = true
  try {
    const res = await triggerCircuitDrill(simulateFailure)
    drillResult.value = res
    if (res?.degraded) {
      ElMessage.warning(res.message || '触发熔断快速失败降级')
    } else {
      ElMessage.success(res?.message || '探针调用正常')
    }
    await loadOverview()
  } catch (e) {
    // ignore
  } finally {
    drillLoading.value = false
  }
}

const renderRouteChart = () => {
  if (!routeChartEl.value) return
  if (!routeChart) {
    routeChart = echarts.init(routeChartEl.value)
  }
  const hitsMap = overview.value.gatewayStats?.routeHits || {}
  const entries = Object.entries(hitsMap)
  const names = entries.length ? entries.map(([k]) => k) : ['gateway']
  const values = entries.length ? entries.map(([, v]) => Number(v)) : [0]
  const textColor = chartTextColor()

  routeChart.setOption({
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 44, right: 16, top: 20, bottom: 52 },
    xAxis: {
      type: 'category',
      data: names,
      axisLabel: { color: textColor, fontSize: 10.5, interval: 0, rotate: 18 }
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      axisLabel: { color: textColor },
      splitLine: { lineStyle: { type: 'dashed', opacity: 0.3 } }
    },
    series: [
      {
        name: '路由命中数',
        type: 'bar',
        barMaxWidth: 38,
        data: values.map((v, i) => ({
          value: v,
          itemStyle: { color: i % 2 === 0 ? brandGradient(0.95, 0.72) : accentGradient(0.95, 0.72) }
        }))
      }
    ]
  })
}

const breakerTagType = (state) => {
  if (state === 'CLOSED') return 'success'
  if (state === 'OPEN') return 'danger'
  return 'warning'
}

const statusTagType = (code) => {
  const n = Number(code)
  if (n >= 500) return 'danger'
  if (n >= 400) return 'warning'
  return 'success'
}

const handleResize = () => routeChart?.resize()

onMounted(() => {
  loadOverview()
  window.addEventListener('resize', handleResize)
  unbindTheme = watchThemeChange(() => renderRouteChart())
})

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
  if (unbindTheme) unbindTheme()
  if (routeChart) {
    routeChart.dispose()
    routeChart = null
  }
})
</script>

<template>
  <div class="governance-page" v-loading="loading">
    <!-- 顶部标题栏 -->
    <el-card shadow="never" class="header-card">
      <div class="gov-header">
        <div>
          <h2 class="gb-serif gov-title">Spring Cloud 微服务集群治理中心</h2>
          <p class="gov-sub">
            Eureka 服务注册发现 · Spring Cloud Gateway 动态路由 · Resilience4j 熔断降级 · X-Trace-Id 全链路追踪
          </p>
        </div>
        <div class="gov-actions">
          <el-button type="primary" :icon="Refresh" @click="loadOverview">刷新全景状态</el-button>
        </div>
      </div>
    </el-card>

    <!-- 四宫格核心指标 -->
    <el-row :gutter="16" class="kpi-row">
      <el-col v-for="card in kpiCards" :key="card.key" :xs="12" :sm="6">
        <el-card shadow="never" class="kpi-card">
          <div class="kpi-label">{{ card.label }}</div>
          <div class="kpi-value gb-serif">{{ card.value }}</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 实例拓扑 + 路由命中分布图 -->
    <el-row :gutter="16" class="mid-row">
      <el-col :xs="24" :lg="14">
        <el-card shadow="never" class="panel-card">
          <template #header>
            <div class="panel-head">
              <span>Eureka 注册中心在线实例拓扑</span>
              <el-tag size="small" effect="plain">Heartbeat 5s</el-tag>
            </div>
          </template>
          <el-table :data="overview.instances" stripe border size="small">
            <el-table-column prop="serviceId" label="微服务名" min-width="145" />
            <el-table-column prop="uri" label="节点地址" min-width="175" show-overflow-tooltip />
            <el-table-column label="健康状态" width="96" align="center">
              <template #default="{ row }">
                <el-tag :type="row.status === 'UP' ? 'success' : 'danger'" size="small">
                  {{ row.status }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="JVM 已用内存" width="120" align="right">
              <template #default="{ row }">
                <span>{{ row.jvmMemoryMb ? `${row.jvmMemoryMb} MB` : '—' }}</span>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>

      <el-col :xs="24" :lg="10">
        <el-card shadow="never" class="panel-card">
          <template #header>
            <div class="panel-head">
              <span>网关路由流量命中统计</span>
              <el-tag size="small" effect="plain">WebFlux Gateway</el-tag>
            </div>
          </template>
          <div ref="routeChartEl" class="route-chart" />
        </el-card>
      </el-col>
    </el-row>

    <!-- Resilience4j 熔断器监控与演练台 -->
    <el-card shadow="never" class="panel-card drill-card">
      <template #header>
        <div class="panel-head">
          <span>Resilience4j 熔断器状态与容错演练台</span>
          <div class="drill-btns">
            <el-button
              size="small"
              type="success"
              plain
              :icon="CircleCheckFilled"
              :loading="drillLoading"
              @click="handleDrill(false)"
            >
              正常健康探测
            </el-button>
            <el-button
              size="small"
              type="danger"
              plain
              :icon="WarningFilled"
              :loading="drillLoading"
              @click="handleDrill(true)"
            >
              注入 503 故障触发熔断
            </el-button>
          </div>
        </div>
      </template>

      <el-alert
        v-if="drillResult"
        :type="drillResult.degraded ? 'warning' : 'success'"
        show-icon
        :closable="false"
        class="drill-alert"
      >
        <template #title>
          <span>
            演练结论：<strong>{{ drillResult.message }}</strong>
            （熔断器当前状态：<el-tag :type="breakerTagType(drillResult.breakerState)" size="small">{{ drillResult.breakerState }}</el-tag>
            ，耗时 {{ drillResult.elapsedMs }} ms）
          </span>
        </template>
      </el-alert>

      <el-table :data="overview.circuitBreakers" stripe border size="small">
        <el-table-column prop="name" label="熔断器实例" min-width="160" />
        <el-table-column label="状态机" width="120" align="center">
          <template #default="{ row }">
            <el-tag :type="breakerTagType(row.state)" size="small">{{ row.state }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="滑动窗口失败率" width="140" align="center">
          <template #default="{ row }">
            <span>{{ row.failureRate < 0 ? '采样不足' : `${row.failureRate}%` }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="bufferedCalls" label="窗口调用总数" width="120" align="center" />
        <el-table-column prop="failedCalls" label="失败调用数" width="110" align="center" />
      </el-table>
    </el-card>

    <!-- X-Trace-Id 全链路调用追踪 -->
    <el-card shadow="never" class="panel-card">
      <template #header>
        <div class="panel-head">
          <span>X-Trace-Id 全链路请求追踪流（最近 30 条）</span>
          <el-tag size="small" effect="plain">Zero-Trust HMAC Signed</el-tag>
        </div>
      </template>
      <el-table :data="overview.recentTraces" stripe border size="small" max-height="360">
        <el-table-column prop="traceId" label="TraceId" width="155" />
        <el-table-column prop="method" label="方法" width="75" align="center" />
        <el-table-column prop="path" label="请求路径" min-width="210" show-overflow-tooltip />
        <el-table-column prop="targetService" label="目标路由/服务" min-width="155" />
        <el-table-column prop="username" label="操作用户" width="100" />
        <el-table-column label="状态码" width="85" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.statusCode)" size="small">{{ row.statusCode }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="耗时" width="85" align="right">
          <template #default="{ row }">{{ row.latencyMs }} ms</template>
        </el-table-column>
        <el-table-column prop="timestamp" label="时间" width="170" />
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.governance-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.gov-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}

.gov-title {
  margin: 0;
  font-size: 20px;
  color: var(--gb-navy);
}

html.dark .gov-title {
  color: var(--gb-gold);
}

.gov-sub {
  margin: 4px 0 0;
  font-size: 12.5px;
  color: var(--el-text-color-secondary);
}

.kpi-card {
  text-align: center;
}

.kpi-label {
  font-size: 12.5px;
  color: var(--el-text-color-secondary);
  margin-bottom: 6px;
}

.kpi-value {
  font-size: 26px;
  font-weight: 700;
  color: var(--gb-navy);
}

html.dark .kpi-value {
  color: var(--gb-gold);
}

.panel-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.route-chart {
  height: 240px;
  width: 100%;
}

.drill-btns {
  display: flex;
  gap: 8px;
}

.drill-alert {
  margin-bottom: 12px;
}
</style>
