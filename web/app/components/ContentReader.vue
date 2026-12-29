<script setup lang="ts">
import type { Content } from '~/types'
import { dateText, defaultSite } from '~/utils/site'
import { renderMarkdown } from '~/utils/markdown'
const props = defineProps<{ item: Content }>()
const { data: site } = useNuxtData<import('~/types').SiteSettings>('site-settings')
const title = computed(() => props.item.title)
const source = computed(() => props.item.bodyMarkdown || '')
const rendered = computed(() => renderMarkdown(source.value, false, title.value))
const paper = ref<HTMLElement>()
const cover = ref<HTMLDialogElement>()
const mobileToc = ref<HTMLDetailsElement>()
const sidebar = ref<HTMLElement>()
const activeSection = ref('')
const progress = ref(0)
let headings: HTMLElement[] = []
let observer: ResizeObserver | undefined
let frame = 0
function updateReading() {
  frame = 0
  if (!paper.value) return
  const { top, height } = paper.value.getBoundingClientRect()
  const start = 110
  progress.value = Math.round(Math.min(1, Math.max(0, (start - top) / Math.max(1, height - window.innerHeight + start))) * 100)
  // Find the last heading above the reading line without walking the entire document on scroll.
  let low = 0, high = headings.length
  while (low < high) {
    const mid = Math.floor((low + high) / 2)
    if (headings[mid]!.getBoundingClientRect().top <= start + 8) low = mid + 1
    else high = mid
  }
  activeSection.value = headings[progress.value === 100 ? headings.length - 1 : low - 1]?.id ?? ''
}
function scheduleUpdate() {
  if (!frame) frame = requestAnimationFrame(updateReading)
}
function collectHeadings() {
  headings = Array.from(paper.value?.querySelectorAll<HTMLElement>('.prose [id]') ?? [])
  scheduleUpdate()
}
onMounted(() => {
  collectHeadings()
  observer = new ResizeObserver(scheduleUpdate)
  if (paper.value) observer.observe(paper.value)
  window.addEventListener('scroll', scheduleUpdate, { passive: true })
  window.addEventListener('resize', scheduleUpdate)
})
watch(rendered, collectHeadings, { flush: 'post' })
watch(activeSection, () => {
  const panel = sidebar.value
  const link = panel?.querySelector<HTMLElement>('[aria-current]')
  if (!panel || !link || !panel.clientHeight) return
  const offset = link.getBoundingClientRect().top - panel.getBoundingClientRect().top
  if (offset < 0 || offset + link.offsetHeight > panel.clientHeight)
    panel.scrollTop += offset - panel.clientHeight / 3
}, { flush: 'post' })
onUnmounted(() => {
  observer?.disconnect()
  cancelAnimationFrame(frame)
  window.removeEventListener('scroll', scheduleUpdate)
  window.removeEventListener('resize', scheduleUpdate)
})
const reading = useCookie<{ size: number; sans: boolean; focus: boolean }>('reading-preferences', {
  default: () => ({ size: 0, sans: true, focus: false }),
  maxAge: 31536000,
  sameSite: 'lax'
})
const defaultSize = computed(() => site.value?.fontSize || 19)
if (!reading.value || typeof reading.value !== 'object' || Array.isArray(reading.value)) {
  reading.value = { size: 0, sans: true, focus: false }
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
    <div class="read-progress" aria-hidden="true" :style="{ transform: 'scaleX(' + progress / 100 + ')' }" />
    <div class="breadcrumb">
      <NuxtLink to="/">首页</NuxtLink>
      <span>/</span>
      <NuxtLink to="/articles">文章</NuxtLink>
    </div>
    <div class="read-grid" :class="{ single: !rendered.headings.length || reading.focus }">
      <article
        ref="paper"
        class="reading-paper glass"
        :style="{
          '--reading-size': `${fontSize}px`,
          '--reading-font': reading.sans ? 'var(--ui-font)' : 'var(--serif-font)'
        }"
      >
        <header class="article-header">
          <div class="article-meta">
            <span v-if="item.categoryName" class="badge">{{ item.categoryName }}</span>
            <span>{{ (site || defaultSite).author }}</span>
            <time :datetime="item.lastPublishedAt">{{ dateText(item.lastPublishedAt) }}</time>
            <span>{{ duration }} 分钟阅读</span>
          </div>
          <h1 :id="rendered.titleId">{{ title }}</h1>
          <div v-if="item.summary || (item.coverAssetId && !reading.focus)" class="article-intro">
            <template v-if="item.coverAssetId && !reading.focus">
              <button type="button" class="cover-zoom" aria-label="放大文章封面" aria-haspopup="dialog" @click="cover?.showModal()">
                <img :src="`/api/public/media/${item.coverAssetId}?variant=display`" alt="" />
                <SiteIcon name="expand" />
              </button>
              <dialog ref="cover" class="full-cover" aria-label="文章封面" @click.self="cover?.close()">
                <img :src="`/api/public/media/${item.coverAssetId}?variant=display`" :alt="title" />
                <button aria-label="关闭封面" @click="cover?.close()"><SiteIcon name="close" /></button>
              </dialog>
            </template>
            <p v-if="item.summary" class="article-summary">{{ item.summary }}</p>
          </div>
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
        <details v-if="rendered.headings.length && !reading.focus" ref="mobileToc" class="mobile-toc">
          <summary>本文目录 · {{ rendered.headings.length }} 节</summary>
          <nav class="toc">
            <a v-for="h in rendered.headings" :key="h.id" :href="'#' + h.id" :class="{ nested: h.level > 2 }"
              :aria-current="activeSection === h.id ? 'location' : undefined" @click="mobileToc?.removeAttribute('open')">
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
      <aside v-if="rendered.headings.length && !reading.focus" ref="sidebar" class="reader-sidebar">
        <section class="glass panel">
          <h2 class="section-title">本文目录 <small>已读 {{ progress }}%</small></h2>
          <nav class="toc">
            <a v-for="h in rendered.headings" :key="h.id" :href="`#${h.id}`" :class="{ nested: h.level > 2 }"
              :aria-current="activeSection === h.id ? 'location' : undefined">
              {{ h.text }}
            </a>
          </nav>
        </section>
      </aside>
    </div>
  </div>
</template>
