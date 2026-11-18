<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'

/**
 * 登录页粒子网络画布(M10 视觉升级,自研 ~100 行替代重依赖):
 * - N 个粒子匀速漂移,间距小于 LINK_DIST 时连线(透明度随距离衰减);
 * - devicePixelRatio 适配高分屏;窗口 resize 重建尺寸(不重建粒子);
 * - rAF 循环:页签隐藏(document.visibilitychange)暂停、组件卸载取消——
 *   无后台空转与定时器泄漏(坑 15 同类:动画循环必须成对清理);
 * - prefers-reduced-motion:只渲染一帧静态粒子,不启动循环。
 */
const props = defineProps({
  /** 粒子数量(按视口面积可再缩放) */
  count: { type: Number, default: 60 },
  /** 连线最大距离(px) */
  linkDistance: { type: Number, default: 130 }
})

const canvasEl = ref(null)

let ctx = null
let rafId = null
let particles = []
let resizeHandler = null
let visibilityHandler = null

const PARTICLE_COLOR = '165, 180, 252' // indigo-300,深色极光底上的粒子色

const reducedMotion = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches

const buildParticles = (width, height) => {
  const list = []
  for (let i = 0; i < props.count; i += 1) {
    list.push({
      x: Math.random() * width,
      y: Math.random() * height,
      vx: (Math.random() - 0.5) * 0.35,
      vy: (Math.random() - 0.5) * 0.35,
      r: 1 + Math.random() * 1.6
    })
  }
  return list
}

const stepAndDraw = (width, height) => {
  ctx.clearRect(0, 0, width, height)
  for (const p of particles) {
    p.x += p.vx
    p.y += p.vy
    // 边缘穿越(不反弹,保持均匀密度)
    if (p.x < 0) p.x = width
    if (p.x > width) p.x = 0
    if (p.y < 0) p.y = height
    if (p.y > height) p.y = 0
    ctx.beginPath()
    ctx.arc(p.x, p.y, p.r, 0, Math.PI * 2)
    ctx.fillStyle = `rgba(${PARTICLE_COLOR}, 0.55)`
    ctx.fill()
  }
  // 邻近连线:O(n²) 但 n=60 仅 ~1800 次比较/帧,开销可忽略
  for (let i = 0; i < particles.length; i += 1) {
    for (let j = i + 1; j < particles.length; j += 1) {
      const a = particles[i]
      const b = particles[j]
      const dx = a.x - b.x
      const dy = a.y - b.y
      const dist = Math.hypot(dx, dy)
      if (dist < props.linkDistance) {
        ctx.beginPath()
        ctx.moveTo(a.x, a.y)
        ctx.lineTo(b.x, b.y)
        ctx.strokeStyle = `rgba(${PARTICLE_COLOR}, ${0.16 * (1 - dist / props.linkDistance)})`
        ctx.lineWidth = 1
        ctx.stroke()
      }
    }
  }
}

const loop = (width, height) => {
  stepAndDraw(width, height)
  rafId = requestAnimationFrame(() => loop(width, height))
}

onMounted(() => {
  const canvas = canvasEl.value
  if (!canvas) return
  ctx = canvas.getContext('2d')
  const fit = () => {
    const dpr = Math.min(2, window.devicePixelRatio || 1)
    const { clientWidth, clientHeight } = canvas
    canvas.width = Math.round(clientWidth * dpr)
    canvas.height = Math.round(clientHeight * dpr)
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
    return { width: clientWidth, height: clientHeight }
  }
  let size = fit()
  particles = buildParticles(size.width, size.height)
  if (reducedMotion()) {
    stepAndDraw(size.width, size.height) // 静态一帧,不启动循环
  } else {
    rafId = requestAnimationFrame(() => loop(size.width, size.height))
  }
  resizeHandler = () => {
    size = fit()
    if (reducedMotion()) stepAndDraw(size.width, size.height)
  }
  window.addEventListener('resize', resizeHandler)
  // 页签隐藏暂停循环,回到前台恢复(无后台空转)
  visibilityHandler = () => {
    if (reducedMotion()) return
    cancelAnimationFrame(rafId)
    if (!document.hidden) rafId = requestAnimationFrame(() => loop(size.width, size.height))
  }
  document.addEventListener('visibilitychange', visibilityHandler)
})

onBeforeUnmount(() => {
  cancelAnimationFrame(rafId)
  if (resizeHandler) window.removeEventListener('resize', resizeHandler)
  if (visibilityHandler) document.removeEventListener('visibilitychange', visibilityHandler)
  ctx = null
  particles = []
})
</script>

<template>
  <canvas ref="canvasEl" class="particle-field" aria-hidden="true"></canvas>
</template>

<style scoped>
.particle-field {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
}
</style>
