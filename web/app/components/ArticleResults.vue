<script setup lang="ts">
import type { Content, Page } from '~/types'
defineProps<{ data?: Page<Content> | null; failed: boolean; pending: boolean; grid?: boolean }>()
const emit = defineEmits<{ retry: []; page: [number] }>()
const list = ref<HTMLElement>()
const ready = ref(false)
onMounted(() => {
  ready.value = true
})
function turn(page: number) {
  emit('page', page)
  list.value?.scrollIntoView({ block: 'start' })
}
</script>
<template>
  <div ref="list" class="results" :aria-busy="pending">
    <div v-if="failed" class="glass empty-state" role="alert">
      <h2>文章加载失败</h2>
      <button :disabled="!ready" @click="emit('retry')">重新加载</button>
    </div>
    <p v-else-if="pending && !data" class="empty-state" role="status">正在加载文章…</p>
    <template v-else-if="data">
      <div v-if="data.items.length" :class="grid ? 'collection-grid' : 'article-list'">
        <ContentCard v-for="item in data.items" :key="item.id" :item="item" :compact="grid" />
      </div>
      <div v-else-if="data.page > 1" class="glass empty-state">
        <h2>这一页没有更多文章了</h2>
        <button :disabled="!ready" @click="turn(1)">返回第一页</button>
      </div>
      <div v-else class="glass empty-state"><slot /></div>
      <Pagination v-if="data.items.length" :page="data.page" :size="data.size" :total="data.total" @change="turn" />
    </template>
  </div>
</template>
