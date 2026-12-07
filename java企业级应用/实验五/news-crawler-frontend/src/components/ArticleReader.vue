<template>
  <el-drawer
    :model-value="modelValue"
    size="min(760px, 100vw)"
    :with-header="false"
    destroy-on-close
    @update:model-value="(v) => emit('update:modelValue', v)"
  >
    <article v-if="article" class="reader">
      <header class="bar">
        <span class="cat-tag" :style="{ '--c': catColor(article.category) }">{{ article.category }}</span>
        <div class="tools">
          <span class="sz" role="group" aria-label="正文字号">
            <button
              v-for="s in sizes"
              :key="s.v"
              :class="['sz-b', { on: fontSize === s.v }]"
              :style="{ fontSize: s.v - 2 + 'px' }"
              @click="fontSize = s.v"
            >{{ s.t }}</button>
          </span>
          <button class="close" aria-label="关闭" @click="emit('update:modelValue', false)">
            <el-icon><Close /></el-icon>
          </button>
        </div>
      </header>

      <div class="head">
        <h1 class="title">{{ article.title }}</h1>
        <div class="byline">
          <span>{{ article.publishDate }}</span>
          <span>{{ article.sourceDept }}</span>
          <span v-if="article.author">{{ article.author }}</span>
          <span class="num-s">{{ article.viewCount }} 次阅读</span>
        </div>
        <div v-if="kws.length" class="kws">
          <span v-for="k in kws" :key="k">{{ k }}</span>
        </div>
      </div>

      <div class="article-body" :style="{ fontSize: fontSize + 'px' }" v-html="article.contentHtml"></div>

      <footer class="foot">
        <button class="f-btn" @click="emit('like', article)">
          <el-icon><Pointer /></el-icon>点赞 {{ article.likedCount }}
        </button>
        <button :class="['f-btn', { on: article.starred }]" @click="emit('star', article)">
          <el-icon><StarFilled v-if="article.starred" /><Star v-else /></el-icon>
          {{ article.starred ? '已收藏' : '收藏' }}
        </button>
        <a class="f-link" :href="article.sourceUrl" target="_blank" rel="noopener noreferrer">
          阅读重庆大学新闻网原文<el-icon><Right /></el-icon>
        </a>
      </footer>
    </article>
  </el-drawer>
</template>

<script setup>
import { ref, computed } from 'vue'
import { catColor, splitKeywords } from '../theme'

const props = defineProps({
  modelValue: Boolean,
  article: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue', 'like', 'star'])

const sizes = [
  { t: '小', v: 15 },
  { t: '中', v: 17 },
  { t: '大', v: 19 }
]
const fontSize = ref(17)
const kws = computed(() => splitKeywords(props.article?.keywords))
</script>

<style scoped>
.reader {
  background: var(--paper);
  min-height: 100%;
}

.bar {
  position: sticky;
  top: 0;
  z-index: 2;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 40px;
  background: rgba(255, 255, 255, 0.94);
  backdrop-filter: blur(8px);
  border-bottom: 1px solid var(--line);
}

.tools {
  display: flex;
  align-items: center;
  gap: 14px;
}

.sz {
  display: inline-flex;
  border: 1px solid var(--line);
  border-radius: 4px;
  overflow: hidden;
}

.sz-b {
  border: none;
  background: transparent;
  width: 32px;
  height: 28px;
  font-family: var(--serif);
  color: var(--ink-3);
  cursor: pointer;
}

.sz-b + .sz-b {
  border-left: 1px solid var(--line);
}

.sz-b.on {
  background: var(--ink);
  color: #fff;
}

.close {
  display: grid;
  place-items: center;
  width: 30px;
  height: 30px;
  border: none;
  border-radius: 50%;
  background: transparent;
  color: var(--ink-3);
  cursor: pointer;
}

.close:hover {
  background: var(--fog);
  color: var(--ink);
}

.head {
  padding: 36px 40px 8px;
}

.title {
  margin: 0 0 16px;
  font-family: var(--serif);
  font-weight: 900;
  font-size: 32px;
  line-height: 1.42;
  color: var(--ink);
}

.byline {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 18px;
  padding: 12px 0;
  border-top: 2px solid var(--ink);
  border-bottom: 1px solid var(--line);
  font-size: 13px;
  color: var(--ink-3);
}

.num-s {
  font-variant-numeric: tabular-nums;
}

.kws {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 14px;
}

.kws span {
  background: var(--fog);
  color: var(--ink-3);
  font-size: 12px;
  padding: 3px 10px;
  border-radius: 3px;
}

.article-body {
  padding: 18px 40px 8px;
}

.foot {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin: 24px 40px 0;
  padding: 20px 0 40px;
  border-top: 1px solid var(--line);
}

.f-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 16px;
  border: 1px solid var(--line);
  border-radius: 4px;
  background: var(--paper);
  color: var(--ink-2);
  font-size: 14px;
  cursor: pointer;
}

.f-btn:hover {
  border-color: var(--cqu);
  color: var(--cqu);
}

.f-btn.on {
  background: var(--ginkgo-soft);
  border-color: var(--ginkgo);
  color: #8a6209;
}

.f-link {
  margin-left: auto;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 14px;
  color: var(--cqu);
  text-decoration: none;
}

.f-link:hover {
  text-decoration: underline;
  text-underline-offset: 4px;
}

@media (max-width: 760px) {
  .bar,
  .head,
  .article-body {
    padding-left: 20px;
    padding-right: 20px;
  }

  .foot {
    margin-left: 20px;
    margin-right: 20px;
  }

  .title {
    font-size: 25px;
  }
}
</style>
