<script setup lang="ts">
import type { Content } from '~/types'
import { dateText, defaultSite } from '~/utils/site'
import { renderMarkdown } from '~/utils/markdown'
const props = defineProps<{ item: Content }>()
const { data: site } = useNuxtData<import('~/types').SiteSettings>('site-settings')
const title = computed(() => props.item.title)
const source = computed(() => props.item.bodyMarkdown || '')
const rendered = computed(() => renderMarkdown(source.value))
const reading = useCookie<{ size: number; sans: boolean; focus: boolean }>('reading-preferences', {
  default: () => ({ size: 0, sans: false, focus: false }),
  maxAge: 31536000,
  sameSite: 'lax'
})
const defaultSize = computed(() => site.value?.fontSize || 19)
if (!reading.value || typeof reading.value !== 'object' || Array.isArray(reading.value)) {
  reading.value = { size: 0, sans: false, focus: false }
}
const fontSize = computed(() =>
  Number.isInteger(reading.value.size) && reading.value.size >= 16 && reading.value.size <= 25
    ? reading.value.size
    : defaultSize.value
)
const duration = computed(() => Math.max(1, Math.ceil(source.value.length / 500)))
useSeoMeta({
  title: () => title.value,
  description: () => props.item.summary,
  ogTitle: () => title.value,
  ogType: 'article'
})
const config = useRuntimeConfig()
const route = useRoute()
useHead({ link: [{ rel: 'canonical', href: new URL(route.path, config.public.siteUrl).toString() }] })
</script>
<template>
  <div class="wrap reading" :class="{ focused: reading.focus }">
    <div class="breadcrumb">
      <NuxtLink to="/">首页</NuxtLink>
      <span>/</span>
      <NuxtLink to="/articles">文章</NuxtLink>
    </div>
    <div class="read-grid" :class="{ single: !rendered.headings.length || reading.focus }">
      <article
        class="reading-paper glass"
        :style="{
          '--reading-size': `${fontSize}px`,
          '--reading-font': reading.sans ? 'var(--ui-font)' : 'var(--serif-font)'
        }"
      >
        <header class="article-header">
          <span class="eyebrow">JOURNAL</span>
          <h1>{{ title }}</h1>
          <div class="article-meta">
            <span v-if="item.categoryName" class="badge">{{ item.categoryName }}</span>
            <span>{{ (site || defaultSite).author }}</span>
            <time :datetime="item.lastPublishedAt">{{ dateText(item.lastPublishedAt) }}</time>
            <span>{{ duration }} 分钟阅读</span>
          </div>
          <p v-if="item.summary" class="article-summary">{{ item.summary }}</p>
          <div class="reading-tools">
            <span>阅读设置</span>
            <button
              aria-label="减小字号"
              :disabled="fontSize <= 16"
              @click="reading.size = Math.max(16, fontSize - 1)"
            >
              A−
            </button>
            <button
              aria-label="增大字号"
              :disabled="fontSize >= 25"
              @click="reading.size = Math.min(25, fontSize + 1)"
            >
              A＋
            </button>
            <button :aria-pressed="reading.focus" @click="reading.focus = !reading.focus">
              {{ reading.focus ? '退出专注' : '专注模式' }}
            </button>
            <button :aria-pressed="reading.sans" @click="reading.sans = !reading.sans">
              {{ reading.sans ? '切换衬线' : '切换无衬线' }}
            </button>
          </div>
        </header>
        <img
          v-if="item.coverAssetId"
          class="reader-cover"
          :src="`/api/public/media/${item.coverAssetId}?variant=display`"
          :alt="item.title"
        />
        <details v-if="rendered.headings.length && !reading.focus" class="mobile-toc">
          <summary>本文目录</summary>
          <nav class="toc">
            <a v-for="h in rendered.headings" :key="h.id" :href="'#' + h.id" :class="{ nested: h.level > 2 }">
              {{ h.text }}
            </a>
          </nav>
        </details>
        <MarkdownBody :rendered="rendered" />
        <div v-if="item.galleryAssetIds?.length" class="gallery">
          <img
            v-for="id in item.galleryAssetIds"
            :key="id"
            :src="`/api/public/media/${id}`"
            alt="文章配图"
            loading="lazy"
          />
        </div>
        <footer class="article-end">
          <span class="eyebrow">THE END / 谢谢阅读</span>
          <div class="tag-cloud">
            <NuxtLink
              v-for="tag in item.tags"
              :key="tag.id"
              :to="{ path: '/', query: { tagId: tag.id } }"
              class="tag"
            >
              # {{ tag.name }}
            </NuxtLink>
          </div>
          <ContentNavigation v-if="item.navigation" :navigation="item.navigation" />
          <NuxtLink to="/articles">← 返回文章</NuxtLink>
        </footer>
      </article>
      <aside v-if="rendered.headings.length && !reading.focus" class="reader-sidebar">
        <section class="glass panel">
          <h2 class="section-title">本文目录 / CONTENTS</h2>
          <nav class="toc">
            <a v-for="h in rendered.headings" :key="h.id" :href="`#${h.id}`" :class="{ nested: h.level > 2 }">
              {{ h.text }}
            </a>
          </nav>
        </section>
      </aside>
    </div>
  </div>
</template>
