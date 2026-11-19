<script setup>
import { computed, onMounted, ref } from 'vue'
import { Trophy } from '@element-plus/icons-vue'
import { gpaRank } from '@/api/score'
import { useAuthStore } from '@/stores/auth'

/**
 * GPA 排名(M5,STUDENT):GET /api/rank/gpa——行政班 GPA(逐课绩点×学分加权)大卡片
 * + 名次"第 N 名 / 共 M 人" + 邻位同学列表(前后一名,姓名脱敏 nameMasked 如"张*")
 * + 已发布课程数说明(publishedCourseCount)。
 * 权限口径(附录A 坑 30 规则表特例):本端点对学生走 my:score(防 URL 级越权,
 * rank:view 仅教师/ADMIN 查班级排名);教师/ADMIN 直进本页将 403 空态。
 *
 * M10 视觉升级:GPA 渐变大数字 + 名次奖牌徽章(Trophy) + 邻位列表前三奖牌化;
 * 契约选择器保留:.rank-gpa-page .el-statistic__number(el-statistic 组件不替换)。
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

/** 邻位名次徽章(M10):前三名奖牌化,其余默认序号胶囊 */
const medalClass = (position) => {
  const rank = Number(position)
  if (rank === 1) return 'gb-medal gb-medal-1'
  if (rank === 2) return 'gb-medal gb-medal-2'
  if (rank === 3) return 'gb-medal gb-medal-3'
  return 'rank-pill'
}
</script>

<template>
  <div class="rank-gpa-page">
    <el-row v-loading="loading" :gutter="16">
      <!-- 左:GPA 大卡片(el-statistic 保留)+ 行政班 + 名次奖牌徽章 -->
      <el-col :span="10" :xs="24">
        <el-card shadow="never" class="gpa-card gpa-hero">
          <template #header>
            <span>{{ headerName }} · 行政班 {{ gpaVo?.adminClass || '-' }}</span>
          </template>
          <div class="gpa-stat">
            <el-statistic title="加权平均绩点 GPA" :value="Number(gpaVo?.gpa) || 0" :precision="2" />
          </div>
          <div class="gpa-rank" :class="{ 'is-known': rankKnown }">
            <el-icon v-if="rankKnown" class="rank-trophy" :size="18"><Trophy /></el-icon>
            <span>{{ rankText }}</span>
          </div>
          <div class="gpa-note">
            基于已发布成绩的 {{ gpaVo?.publishedCourseCount ?? 0 }} 门课程加权计算
            （绩点=各课程绩点×学分加权平均；未发布课程不计入，数据可能随后续发布变动）
          </div>
        </el-card>
      </el-col>

      <!-- 右:邻位同学列表(姓名脱敏,前三名奖牌化) -->
      <el-col :span="14" :xs="24">
        <el-card shadow="never" class="neighbor-card">
          <template #header>行政班邻位同学（姓名已脱敏）</template>
          <el-table :data="neighbors" stripe size="small">
            <el-table-column label="名次" width="110" align="center">
              <template #default="{ row }">
                <!-- 前三名金圈/朱砂章内只放数字(24px 圆章装不下"第 N 名"全文字) -->
                <span :class="medalClass(row.position)">{{ row.position }}</span>
              </template>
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
/* GPA 主卡(M11 学籍公文):金色顶线(不再有装饰圆与渐变条) */
.gpa-card {
  height: 100%;
  position: relative;
  overflow: hidden;
}

.gpa-hero::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  right: 0;
  height: 3px;
  background: var(--gb-gold);
}

.gpa-stat {
  position: relative;
  padding: 18px 0 6px;
}

/* GPA 大数字:藏青衬线(契约选择器 .el-statistic__number 保持可等待) */
.gpa-stat :deep(.el-statistic__number) {
  font-family: var(--gb-serif);
  font-size: 48px;
  font-weight: 700;
  color: var(--gb-navy);
}

html.dark .gpa-stat :deep(.el-statistic__number) {
  color: var(--gb-gold);
}

/* 名次行:金线章(有排名时朱砂章 + 奖杯,无排名中性) */
.gpa-rank {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin: 14px 0 10px;
  padding: 7px 16px;
  border-radius: 0;
  font-size: 16px;
  font-weight: 700;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
  font-family: var(--gb-serif);
}

.gpa-rank.is-known {
  color: var(--gb-seal);
  background: transparent;
  border: 1.5px solid var(--gb-seal);
}

html.dark .gpa-rank.is-known {
  color: var(--gb-seal);
}

.rank-trophy {
  color: var(--gb-seal);
}

.gpa-note {
  position: relative;
  font-size: 12px;
  line-height: 1.7;
  color: var(--el-text-color-secondary);
}

.neighbor-card {
  height: 100%;
}

/* 邻位默认序号胶囊(非前三名) */
.rank-pill {
  display: inline-block;
  min-width: 26px;
  padding: 2px 10px;
  border-radius: 999px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color);
}
</style>
