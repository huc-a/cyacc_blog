<script setup lang="ts">
import type { Content } from '~/types'
import { contentUrl, dateText } from '~/utils/site'
const props = defineProps<{ item: Content; compact?: boolean }>()
const { data: site } = useNuxtData<import('~/types').SiteSettings>('site-settings')
const coverId = computed(() => props.item.coverAssetId || site.value?.defaultCoverAssetId)
</script>
<template>
  <article class="content-card glass" :class="{ compact }">
    <NuxtLink :to="contentUrl(item)" class="card-link" :aria-label="item.title">
      <img
        v-if="coverId"
        class="card-cover"
        :src="'/api/public/media/' + coverId + '?variant=display'"
        alt=""
        loading="lazy"
        decoding="async"
      />
      <span v-else class="card-arrow"><SiteIcon name="forward" /></span>
      <div class="card-inner">
        <h2>{{ item.title }}</h2>
        <div class="card-meta">
          <span class="badge"><SiteIcon name="folder" />{{ item.categoryName || '文章' }}</span>
          <time :datetime="item.lastPublishedAt"><SiteIcon name="calendar" />{{ dateText(item.lastPublishedAt) }}</time>
        </div>
        <p v-if="item.summary">{{ item.summary }}</p>
        <div v-if="item.tagNames?.length" class="card-tags">
          <span v-for="tag in item.tagNames.slice(0, 3)" :key="tag" class="card-tag">#{{ tag }}</span>
          <span v-if="item.tagNames.length > 3">+{{ item.tagNames.length - 3 }}</span>
        </div>
      </div>
    </NuxtLink>
  </article>
</template>
