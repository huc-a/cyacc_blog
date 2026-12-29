<script setup lang="ts">
import type { Content, ContentType, Page } from '~/types'
import { dateText } from '~/utils/site'
definePageMeta({ layout: 'admin' })
useSeoMeta({ title: '工作台' })
const { account } = useAuth()
type Data = {
  counts: { contentType: ContentType; total: number; drafts: number; published: number; trash: number }[]
  drafts: Page<Content>
  activity: { id: number; action: string; createdAt: string; targetType: string; targetId: number }[]
}
const { data, error, refresh } = await useFetch<Data>('/api/admin/dashboard')
const total = (key: 'total' | 'drafts' | 'published' | 'trash') =>
  data.value?.counts.reduce((sum, row) => sum + row[key], 0) || 0
</script>
<template>
  <div>
    <AdminPageHead title="工作台" :subtitle="`你好，${account?.displayName || '管理员'}。`">
      <NuxtLink class="button primary" to="/admin/editor/new">＋ 写文章</NuxtLink>
    </AdminPageHead>
    <p v-if="error" role="alert" class="form-error">
      工作台加载失败。
      <button @click="refresh()">重试</button>
    </p>
    <div v-if="data" class="metric-grid">
      <NuxtLink
        v-for="m in [
          { name: '草稿箱', key: 'drafts', note: '含已发布文章的工作稿', path: '/admin/articles?status=draft' },
          {
            name: '已发布内容',
            key: 'published',
            note: '含待更新的公开文章',
            path: '/admin/articles?status=published'
          },
          { name: '内容总数', key: 'total', note: '不含回收站', path: '/admin/articles' },
          { name: '回收站', key: 'trash', note: '可恢复，恢复后需重新发布', path: '/admin/articles?status=trash' }
        ]"
        :key="m.key"
        :to="m.path"
        class="metric-card"
      >
        <span>{{ m.name }}</span>
        <strong>{{ String(total(m.key as 'total')).padStart(2, '0') }}</strong>
        <small>{{ m.note }}</small>
      </NuxtLink>
    </div>
    <div v-if="data" class="dashboard-grid">
      <section class="studio-panel">
        <div class="panel-heading">
          <h2>继续编辑</h2>
          <NuxtLink to="/admin/articles?status=draft">全部草稿 ↗</NuxtLink>
        </div>
        <NuxtLink
          v-for="draft in data?.drafts.items"
          :key="draft.id"
          :to="`/admin/editor/${draft.id}`"
          class="draft-row"
        >
          <span class="draft-icon"><SiteIcon name="article" /></span>
          <div>
            <strong>{{ draft.title || '未命名草稿' }}</strong>
            <small>{{ dateText(draft.updatedAt) }}</small>
          </div>
          <span>继续编辑 →</span>
        </NuxtLink>
        <div v-if="!data?.drafts.items.length" class="admin-empty">还没有草稿，开始新的记录吧。</div>
      </section>
      <section class="studio-panel">
        <div class="panel-heading">
          <h2>最近操作</h2>
          <NuxtLink to="/admin/logs">查看全部 ↗</NuxtLink>
        </div>
        <div v-for="log in data?.activity" :key="log.id" class="activity-row">
          <time>{{ dateText(log.createdAt) }}</time>
          <span>{{ adminActivity(log.action) }}</span>
          <small v-if="log.targetId">#{{ log.targetId }}</small>
        </div>
      </section>
    </div>
  </div>
</template>
