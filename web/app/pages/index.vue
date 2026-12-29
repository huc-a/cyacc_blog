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
const isFirstPage = computed(() => !filters.value && query.value.page === 1)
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
  <div class="home">
    <section v-if="isFirstPage" class="home-hero">
      <div class="hero-inner">
        <h1>{{ site.headline }}</h1>
        <p>{{ site.subtitle || site.description }}</p>
        <div class="hero-links">
          <a href="#latest"><SiteIcon name="book" />开始阅读</a>
          <a v-if="site.github" :href="site.github" target="_blank" rel="noopener noreferrer" aria-label="GitHub"><SiteIcon name="github" /></a>
          <a v-if="site.email" :href="'mailto:' + site.email" aria-label="邮箱"><SiteIcon name="mail" /></a>
          <NuxtLink to="/about" aria-label="关于我" title="关于我"><SiteIcon name="profile" /></NuxtLink>
        </div>
      </div>
    </section>
    <div class="wrap home-grid">
      <section id="latest" class="feed-column" tabindex="-1">
        <div v-if="!isFirstPage" class="feed-head">
          <h1>{{ filters || '最新文章' }}</h1>
          <NuxtLink v-if="filters" to="/">清除筛选 ×</NuxtLink>
        </div>
        <nav class="feed-tabs glass" aria-label="文章分类">
          <NuxtLink to="/" class="latest-tab" :class="{ active: !filters }"><SiteIcon name="home" />最新</NuxtLink>
          <div class="tab-scroll">
            <NuxtLink v-for="c in categories" :key="c.id" :to="{ path: '/', query: { categoryId: c.id } }"
              :class="{ active: c.id === query.categoryId }">{{ c.name }} <small>{{ c.count }}</small></NuxtLink>
          </div>
          <NuxtLink class="all-tab" to="/articles">全部<SiteIcon name="forward" /></NuxtLink>
        </nav>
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
      <aside class="author-stack">
        <ProfileCard :site="site" />
        <section v-if="categories.length" class="panel glass">
          <h2><SiteIcon name="folder" />分类</h2>
          <button v-for="c in categories" :key="c.id" class="category-item"
            :aria-pressed="c.id === query.categoryId" @click="filter('categoryId', query.categoryId === c.id ? undefined : c.id)">
            {{ c.name }} <small>{{ c.count }}</small>
          </button>
        </section>
      </aside>
      <aside class="sidebar-stack">
        <section class="panel glass statistics">
          <h2><SiteIcon name="chart" />站点统计</h2>
          <div>
            <NuxtLink to="/articles"><strong>{{ summary?.counts.contents ?? '–' }}</strong>文章</NuxtLink>
            <NuxtLink to="/topics"><strong>{{ categories.length }}</strong>分类</NuxtLink>
            <NuxtLink to="/topics#tags"><strong>{{ tags.length }}</strong>标签</NuxtLink>
          </div>
        </section>
        <SiteCalendar v-if="summary?.calendar.length" :dates="summary.calendar" :selected="query.date" />
        <section v-if="tags.length" class="panel glass">
          <h2><SiteIcon name="tags" />标签</h2>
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
          <NuxtLink v-if="tags.length > 18" to="/topics#tags" class="more-tags">更多标签 →</NuxtLink>
        </section>
      </aside>
    </div>
  </div>
</template>
