<script setup>
import { onBeforeUnmount, ref, watch } from 'vue'

/**
 * 数字滚动组件(M10 视觉升级):统计卡/大数字进入视口后从当前值滚动到目标值。
 * - 仅纯数值(整数/小数/负数)滚动,其余文本(如日期、"N 门"等)原样直出;
 * - 小数位数跟随目标串(toFixed 同位),等宽字体防跳动(.gb-num);
 * - prefers-reduced-motion 时直出终态(全局降级口径一致);
 * - rAF 在组件卸载时取消,无定时器泄漏。
 */
const props = defineProps({
  /** 目标值:数值串走滚动,其余原样展示 */
  value: { type: [String, Number], default: '' },
  /** 滚动时长(ms) */
  duration: { type: Number, default: 900 }
})

const display = ref('')
/** 纯数值判定:目标与滚动起点都必须可解析才启动动画 */
const NUM_RE = /^-?\d+(\.\d+)?$/

let rafId = null

const render = (text) => {
  display.value = text
}

const animateTo = (target) => {
  const raw = String(target ?? '')
  if (!NUM_RE.test(raw.trim())) {
    render(raw)
    return
  }
  const to = parseFloat(raw)
  const from = parseFloat(display.value)
  if (Number.isNaN(to) || Number.isNaN(from) || to === from) {
    render(raw)
    return
  }
  if (window.matchMedia('(prefers-reduced-motion: reduce)').matches || props.duration <= 0) {
    render(to.toFixed((raw.split('.')[1] || '').length))
    return
  }
  const decimals = (raw.split('.')[1] || '').length
  const start = performance.now()
  cancelAnimationFrame(rafId)
  const step = (now) => {
    const progress = Math.min(1, (now - start) / props.duration)
    const eased = 1 - Math.pow(1 - progress, 3) // easeOutCubic
    render((from + (to - from) * eased).toFixed(decimals))
    if (progress < 1) rafId = requestAnimationFrame(step)
  }
  rafId = requestAnimationFrame(step)
}

watch(
  () => props.value,
  (value) => animateTo(value),
  { immediate: true }
)

onBeforeUnmount(() => cancelAnimationFrame(rafId))
</script>

<template>
  <span class="gb-num">{{ display }}</span>
</template>
