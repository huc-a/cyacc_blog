<script setup lang="ts">
const { data, error, refresh } = await useCategories()
const categories = computed(() => data.value?.categories.filter(c => c.count) || [])
const tags = computed(() => data.value?.tags.filter(t => t.count).sort((a,b) => (b.count || 0) - (a.count || 0)) || [])
useSeoMeta({ title: '分类与标签' })
</script>
<template>
  <div class="wrap topics">
    <h1>分类与标签</h1>
    <section v-if="error" class="glass empty-state" role="alert">
      <h2>分类与标签加载失败</h2>
      <button @click="refresh()">重新加载</button>
    </section>
    <template v-else>
      <section class="glass panel">
        <h2><SiteIcon name="folder" />分类</h2>
        <div class="tag-cloud">
          <NuxtLink v-for="c in categories" :key="c.id" class="tag" :to="{ path: '/articles', query: { categoryId: c.id } }">
            {{ c.name }} <small>{{ c.count }}</small>
          </NuxtLink>
          <span v-if="!categories.length" class="muted">暂无分类</span>
        </div>
      </section>
      <section id="tags" class="glass panel">
        <h2><SiteIcon name="tags" />标签</h2>
        <div class="tag-cloud">
          <NuxtLink v-for="t in tags" :key="t.id" class="tag" :to="{ path: '/articles', query: { tagId: t.id } }">
            # {{ t.name }} <small>{{ t.count }}</small>
          </NuxtLink>
          <span v-if="!tags.length" class="muted">暂无标签</span>
        </div>
      </section>
    </template>
  </div>
</template>
<style scoped>
.topics { max-width: 960px; }
.panel { padding: clamp(18px, 3vw, 36px); margin-block: 18px; }
.tag-cloud { gap: 12px; }
.tag { font-size: 15px; padding: 9px 14px; }
.tag small { padding-left: 6px; opacity: .8; }
</style>
