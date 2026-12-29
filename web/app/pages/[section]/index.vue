<script setup lang="ts">
const route = useRoute()
const ready = ref(false)
onMounted(() => {
  ready.value = true
})
if (route.params.section !== 'articles') throw createError({ statusCode: 404, message: '页面不存在' })
const { query, results, filter } = useArticles('articles', 9)
const [{ data, error, status, refresh }, { data: taxonomy }] = await Promise.all([results, useCategories()])
const categories = computed(() => taxonomy.value?.categories.filter((c) => c.count) || [])
const tags = computed(() => taxonomy.value?.tags.filter((t) => t.count) || [])
const q = ref(query.value.q || '')
const searchOpen = ref(!!q.value)
watch(
  () => query.value.q,
  (value) => {
    q.value = value || ''
  }
)
useSeoMeta({ title: '全部文章' })
</script>
<template>
  <div class="wrap collection">
    <header class="collection-hero">
      <h1>全部文章</h1>
      <span v-if="data && !error" class="count-note" aria-live="polite">{{ data.total }} 篇</span>
    </header>
    <div class="collection-toolbar">
      <div class="filter-pills">
        <button :disabled="!ready" :aria-pressed="!query.categoryId" @click="filter('categoryId')">全部分类</button>
        <button
          :disabled="!ready"
          v-for="category in categories"
          :key="category.id"
          :aria-pressed="query.categoryId === category.id"
          @click="filter('categoryId', category.id)"
        >
          {{ category.name }}
        </button>
      </div>
      <select
        v-if="tags.length"
        :disabled="!ready"
        aria-label="按标签筛选"
        :value="query.tagId || ''"
        @change="filter('tagId', ($event.target as HTMLSelectElement).value)"
      >
        <option value="">全部标签</option>
        <option v-for="tag in tags" :key="tag.id" :value="tag.id">{{ tag.name }}</option>
      </select>
      <InlineSearch
        v-model="q"
        v-model:open="searchOpen"
        class="collection-search"
        field-label="搜索文章"
        search-label="文章内搜索"
        trigger-label="筛选文章"
        allow-empty
        :collapse-on-submit="false"
        @search="filter('q', $event)"
      />
    </div>
    <div v-if="query.q" class="collection-search-state">
      关键词「{{ query.q }}」
      <button class="quiet" @click="filter('q')">清除搜索</button>
    </div>
    <ArticleResults
      grid
      :data="data"
      :pending="status === 'pending'"
      :failed="!!error"
      @retry="refresh()"
      @page="filter('page', $event)"
    >
      <h2>没有符合条件的文章</h2>
      <NuxtLink to="/articles">清除筛选</NuxtLink>
    </ArticleResults>
  </div>
</template>
