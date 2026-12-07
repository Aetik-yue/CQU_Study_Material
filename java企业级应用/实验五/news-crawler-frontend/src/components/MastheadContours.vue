<template>
  <!-- 山城等高线：两座山头的同心不规则闭合曲线，作为刊头底纹 -->
  <svg class="contours" viewBox="0 0 1400 220" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
    <g fill="none" stroke="currentColor" stroke-width="1">
      <path
        v-for="(d, i) in rings"
        :key="i"
        :d="d"
        :opacity="0.05 + (i % 7) * 0.012"
      />
    </g>
  </svg>
</template>

<script setup>
/**
 * 用正弦扰动生成不规则闭合曲线，模拟地形图等高线。
 * 固定随机种子，保证每次渲染形状一致。
 */
const hill = (cx, cy, count, baseR, step, seed) => {
  const out = []
  for (let k = 0; k < count; k++) {
    const r = baseR + k * step
    const pts = []
    const n = 72
    for (let i = 0; i <= n; i++) {
      const t = (i / n) * Math.PI * 2
      const wobble =
        1 +
        0.09 * Math.sin(3 * t + seed + k * 0.35) +
        0.05 * Math.sin(5 * t - seed * 1.7 + k * 0.2) +
        0.03 * Math.cos(8 * t + seed * 0.6)
      const x = cx + Math.cos(t) * r * 1.9 * wobble
      const y = cy + Math.sin(t) * r * 0.62 * wobble
      pts.push(`${x.toFixed(1)},${y.toFixed(1)}`)
    }
    out.push('M' + pts.join(' L') + ' Z')
  }
  return out
}

const rings = [
  ...hill(1080, 120, 14, 14, 15, 1.3),
  ...hill(420, 210, 10, 30, 17, 4.1)
]
</script>

<style scoped>
.contours {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  color: #c9d6e2;
  pointer-events: none;
}
</style>
