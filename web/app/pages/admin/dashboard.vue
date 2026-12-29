<script setup lang="ts">
import type { Content, ContentType, Page } from '~/types'
import { dateText } from '~/utils/site'
definePageMeta({ layout: 'admin' })
useSeoMeta({ title: '工作台' })
const { account } = useAuth()
const activityTime = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23'
})
type Data = {
  counts: { contentType: ContentType; total: number; drafts: number; published: number; trash: number }[]
  drafts: Page<Content>
  activity: { id: number; action: string; createdAt: string; targetType: string; targetId: number }[]
}
const { data, error, refresh } = await useFetch<Data>('/api/admin/dashboard')
const metrics = [
  { name: '草稿箱', key: 'drafts', icon: 'draft', note: '含已发布文章的工作稿', path: '/admin/articles?status=draft' },
  {
    name: '已发布内容',
    key: 'published',
    icon: 'globe',
    note: '含待更新的公开文章',
    path: '/admin/articles?status=published'
  },
  { name: '内容总数', key: 'total', icon: 'article', note: '不含回收站', path: '/admin/articles' },
  { name: '回收站', key: 'trash', icon: 'trash', note: '可恢复，恢复后需重新发布', path: '/admin/articles?status=trash' }
] as const
const total = (key: (typeof metrics)[number]['key']) =>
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
        v-for="m in metrics"
        :key="m.key"
        :to="m.path"
        class="metric-card"
      >
        <span class="metric-name">{{ m.name }}<SiteIcon :name="m.icon" /></span>
        <strong>{{ total(m.key) }}</strong>
        <small>{{ m.note }}</small>
      </NuxtLink>
    </div>
    <div v-if="data" class="dashboard-grid">
      <section v-if="data.drafts.items.length" class="studio-panel">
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
      </section>
      <section v-else class="draft-empty">
        <h2>暂无草稿</h2>
        <p>保存草稿后，可在这里继续编辑。</p>
        <NuxtLink to="/admin/editor/new">开始写作 →</NuxtLink>
      </section>
      <section class="studio-panel">
        <div class="panel-heading">
          <h2>最近操作</h2>
          <NuxtLink to="/admin/logs">查看全部 ↗</NuxtLink>
        </div>
        <div v-for="log in data?.activity" :key="log.id" class="activity-row">
          <time :datetime="log.createdAt" :title="dateText(log.createdAt)">{{ activityTime.format(new Date(log.createdAt)) }}</time>
          <span>{{ adminActivity(log.action) }}</span>
          <small v-if="log.targetId">#{{ log.targetId }}</small>
        </div>
        <p v-if="!data.activity.length" class="admin-empty">暂无操作记录</p>
      </section>
    </div>
  </div>
</template>
<style scoped>
.dashboard-grid { align-items: start; }
.metric-name { display: flex; align-items: center; justify-content: space-between; gap: 6px; }
.metric-name .site-icon { color: var(--accent); }
.activity-row time { font-variant-numeric: tabular-nums; white-space: nowrap; }
.draft-empty {
  background: linear-gradient(110deg, #f7f4e7 8%, #f7f4e7de 39%, transparent 85%),
    #f0eddd url(/mist.svg) right bottom / auto 100% no-repeat;
  padding: clamp(22px, 3vw, 36px);
  min-height: 225px;
  border: 1px solid #203e3217;
  border-radius: 16px;
  color: var(--ink);
}
.draft-empty h2 { font: bold 24px/1.5 var(--serif-font); margin: 0; }
.draft-empty p { font-size: 14px; max-width: 16em; margin: 10px 0 18px; }
.draft-empty a { display: inline-block; font-size: 14px; padding: 10px 16px; background: var(--accent); color: white; border-radius: 9px; }
@media (max-width: 1100px) {
  .dashboard-grid .activity-row { gap: 8px; }
}
</style>
