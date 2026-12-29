<script setup lang="ts">
const { query, results, filter } = useArticles('search-contents', 10)
const { data, error, status, refresh } = await results
const q = ref(query.value.q || '')
watch(
  () => query.value.q,
  (value) => {
    q.value = value || ''
  }
)
useSeoMeta({ title: '搜索', robots: 'noindex,follow' })
</script>
<template>
  <div class="wrap search-page">
    <header class="collection-hero">
      <span class="eyebrow">SEARCH</span>
      <h1>搜索文章</h1>
    </header>
    <form class="search-form glass" @submit.prevent="filter('q', q.trim())">
      <SiteIcon name="search" />
      <input v-model="q" type="search" aria-label="搜索内容" maxlength="200" placeholder="输入标题、摘要或标签" />
      <button class="primary" type="submit">搜索</button>
    </form>
    <p v-if="data && !error" class="search-count" role="status">
      {{ query.q ? '关于「' + query.q + '」' : '全部文章' }} · {{ data.total }} 条
    </p>
    <ArticleResults
      :data="data"
      :pending="status === 'pending'"
      :failed="!!error"
      @retry="refresh()"
      @page="filter('page', $event)"
    >
      <h2>暂时没有找到相关记录。</h2>
      <p>换个关键词试试。</p>
      <NuxtLink to="/articles">查看全部文章 →</NuxtLink>
    </ArticleResults>
  </div>
</template>
