<script setup>
import { computed, onMounted, ref } from 'vue'
import { gpaRank } from '@/api/score'
import { useAuthStore } from '@/stores/auth'

/**
 * GPA 排名(M5,STUDENT):GET /api/rank/gpa——行政班 GPA(逐课绩点×学分加权)大卡片
 * + 名次"第 N 名 / 共 M 人" + 邻位同学列表(前后一名,姓名脱敏 nameMasked 如"张*")
 * + 已发布课程数说明(publishedCourseCount)。
 * 权限口径(附录A 坑 30 规则表特例):本端点对学生走 my:score(防 URL 级越权,
 * rank:view 仅教师/ADMIN 查班级排名);教师/ADMIN 直进本页将 403 空态。
 */

const auth = useAuthStore()

const gpaVo = ref(null)
const loading = ref(false)

const loadGpa = async () => {
  loading.value = true
  try {
    gpaVo.value = (await gpaRank()) || null
  } catch (e) {
    gpaVo.value = null // 提示由请求层统一处理
  } finally {
    loading.value = false
  }
}
onMounted(loadGpa)

const headerName = computed(() => auth.user?.realName || auth.user?.username || '我')

/** 名次口径:rank/totalCount 均为 JSON 数值(坑 25 豁免),null 防御显示"—" */
const rankKnown = computed(() => gpaVo.value?.rank != null && gpaVo.value?.totalCount != null)
const rankText = computed(() =>
  rankKnown.value ? `第 ${gpaVo.value.rank} 名 / 共 ${gpaVo.value.totalCount} 人` : '—'
)

/** 邻位同学:后端已按 position(前后一名)返回,姓名脱敏 nameMasked 直显 */
const neighbors = computed(() => (Array.isArray(gpaVo.value?.neighbors) ? gpaVo.value.neighbors : []))
</script>

<template>
  <div class="rank-gpa-page">
    <el-row v-loading="loading" :gutter="16">
      <!-- 左:GPA 大卡片(el-statistic)+ 行政班 + 名次 -->
      <el-col :span="10" :xs="24">
        <el-card shadow="never" class="gpa-card">
          <template #header>
            <span>{{ headerName }} · 行政班 {{ gpaVo?.adminClass || '-' }}</span>
          </template>
          <div class="gpa-stat">
            <el-statistic title="加权平均绩点 GPA" :value="Number(gpaVo?.gpa) || 0" :precision="2" />
          </div>
          <div class="gpa-rank" :class="{ 'is-known': rankKnown }">{{ rankText }}</div>
          <div class="gpa-note">
            基于已发布成绩的 {{ gpaVo?.publishedCourseCount ?? 0 }} 门课程加权计算
            （绩点=各课程绩点×学分加权平均；未发布课程不计入，数据可能随后续发布变动）
          </div>
        </el-card>
      </el-col>

      <!-- 右:邻位同学列表(姓名脱敏) -->
      <el-col :span="14" :xs="24">
        <el-card shadow="never" class="neighbor-card">
          <template #header>行政班邻位同学（姓名已脱敏）</template>
          <el-table :data="neighbors" stripe size="small">
            <el-table-column label="名次" width="90" align="center">
              <template #default="{ row }">第 {{ row.position }} 名</template>
            </el-table-column>
            <el-table-column prop="nameMasked" label="同学" align="center">
              <template #default="{ row }">{{ row.nameMasked || '-' }}</template>
            </el-table-column>
            <el-table-column label="GPA" width="110" align="center">
              <template #default="{ row }">{{ (Number(row.gpa) || 0).toFixed(2) }}</template>
            </el-table-column>
          </el-table>
          <el-empty
            v-if="gpaVo && !neighbors.length"
            description="暂无邻位数据（需至少一门已发布成绩）"
            :image-size="64"
          />
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.gpa-card {
  height: 100%;
}

.gpa-stat {
  padding: 18px 0 6px;
}

.gpa-stat :deep(.el-statistic__number) {
  font-size: 44px;
  color: var(--el-color-primary);
}

/* 名次行:有排名时高亮加粗(与"我的成绩"名次列同口径) */
.gpa-rank {
  margin: 14px 0 10px;
  font-size: 20px;
  font-weight: 700;
  color: var(--el-text-color-secondary);
}

.gpa-rank.is-known {
  color: var(--el-color-warning-dark-2, #b88230);
}

.gpa-note {
  font-size: 12px;
  line-height: 1.7;
  color: var(--el-text-color-secondary);
}

.neighbor-card {
  height: 100%;
}
</style>
