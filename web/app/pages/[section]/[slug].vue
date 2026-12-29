<script setup lang="ts">
import type { Content } from '~/types'
const route = useRoute()
if (route.params.section !== 'articles' || !/^[a-z0-9]+(-[a-z0-9]+)*$/.test(String(route.params.slug))) {
  throw createError({ statusCode: 404, message: '内容不存在' })
}
const { data, error } = await useFetch<Content>(
  `/api/public/contents/${encodeURIComponent(String(route.params.slug))}`
)
if (error.value || !data.value)
  throw createError({ statusCode: error.value?.statusCode || 503, message: '内容不存在或尚未发布' })
if (data.value.contentType !== 'article') throw createError({ statusCode: 404, message: '内容不存在' })
</script>
<template><ContentReader v-if="data" :item="data" /></template>
