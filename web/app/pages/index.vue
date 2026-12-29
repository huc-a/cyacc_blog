<script setup lang="ts">
import { defaultSite } from '~/utils/site'
const { query, results, filter } = useArticles('home-contents', 6)
const { data: settings } = useNuxtData<import('~/types').SiteSettings>('site-settings')
const [{ data: taxonomy }, { data: summary }, { data, status, error, refresh }] = await Promise.all([
  useCategories(),
  useFetch<{ counts: { contents: number }; calendar: { date: string }[] }>('/api/public/summary'),
  results
])
const site = computed(() => settings.value || defaultSite)
const tags = computed(() => taxonomy.value?.tags.filter((t) => t.count) || [])
const categories = computed(() => taxonomy.value?.categories.filter((c) => c.count) || [])
const filters = computed(() => {
  const { tagId, categoryId, date, q } = query.value
  return [
    categoryId && (categories.value.find((c) => c.id === categoryId)?.name || '分类'),
    tagId && '#' + (tags.value.find((t) => t.id === tagId)?.name || '标签'),
    date,
    q
  ]
    .filter(Boolean)
    .join(' · ')
})
useSeoMeta({ title: '首页', ogTitle: () => site.value.name })
</script>
<template>
  <div class="wrap home">
    <section v-if="!filters && query.page === 1" class="home-hero">
      <div class="hero-inner">
        <span class="eyebrow">
          在这里写下
          <i />
          {{ summary?.counts.contents ?? '–' }} 篇文章
        </span>
        <h1>{{ site.headline }}</h1>
        <p>{{ site.subtitle || site.description }}</p>
        <NuxtLink class="primary button" to="/articles">
          开始阅读
          <span aria-hidden="true">→</span>
        </NuxtLink>
      </div>
    </section>
    <div class="home-grid">
      <section class="feed-column">
        <div class="feed-head">
          <component :is="filters || query.page > 1 ? 'h1' : 'h2'">{{ filters || '最新文章' }}</component>
          <NuxtLink v-if="filters" to="/">清除筛选 ×</NuxtLink>
          <NuxtLink v-else to="/articles">全部文章 →</NuxtLink>
        </div>
        <ArticleResults
          :data="data"
          :pending="status === 'pending'"
          :failed="!!error"
          @retry="refresh()"
          @page="filter('page', $event)"
        >
          <h2>{{ filters ? '没有符合条件的文章' : '还没有公开文章' }}</h2>
          <NuxtLink v-if="filters" to="/">浏览全部文章 →</NuxtLink>
          <NuxtLink v-else to="/about">先认识一下作者 →</NuxtLink>
        </ArticleResults>
      </section>
      <aside class="sidebar-stack">
        <ProfileCard :site="site" />
        <section v-if="categories.length || tags.length" class="panel glass">
          <h2 v-if="categories.length">文章分类</h2>
          <button
            v-for="c in categories"
            :key="c.id"
            class="category-item"
            :aria-pressed="c.id === query.categoryId"
            @click="filter('categoryId', query.categoryId === c.id ? undefined : c.id)"
          >
            {{ c.name }}
            <small>{{ c.count }}</small>
          </button>
          <h2 v-if="tags.length">标签</h2>
          <div class="tag-cloud">
            <button
              v-for="t in tags.slice(0, 18)"
              :key="t.id"
              class="tag"
              :aria-pressed="query.tagId === t.id"
              @click="filter('tagId', query.tagId === t.id ? undefined : t.id)"
            >
              # {{ t.name }}
            </button>
          </div>
          <NuxtLink v-if="tags.length > 18" to="/articles" class="more-tags">更多标签 →</NuxtLink>
        </section>
        <SiteCalendar v-if="summary?.calendar.length" :dates="summary.calendar" :selected="query.date" />
      </aside>
    </div>
  </div>
</template>
