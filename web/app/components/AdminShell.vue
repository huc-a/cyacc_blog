<script setup lang="ts">
import { useMessage } from 'naive-ui'
import { defaultSite, themeStyle } from '~/utils/site'
const { data } = await useSite()
const site = computed(() => data.value || defaultSite)
const { account, logout } = useAuth()
const message = useMessage()
const menuButton = ref<HTMLButtonElement>()
const sidebar = ref<HTMLElement>()
const open = ref(false)
const route = useRoute()
watch(
  () => route.fullPath,
  () => {
    open.value = false
  }
)
function toggleMenu() {
  open.value = !open.value
  if (open.value) nextTick(() => sidebar.value?.querySelector('a')?.focus())
  else menuButton.value?.focus()
}
const current = computed(() => {
  if (route.path.includes('/editor/')) return '内容编辑'
  const names: Record<string, string> = {
    dashboard: '工作台',
    analytics: '数据统计',
    articles: '文章管理',
    taxonomy: '分类与标签',
    media: '媒体库',
    'site-info': '网站信息',
    settings: '系统设置',
    profile: '管理员资料',
    accounts: '账号管理',
    logs: '操作日志'
  }
  const key = route.path.split('/')[2] || 'dashboard'
  return names[key] || '管理后台'
})
async function signOut() {
  try {
    await logout()
  } catch (e) {
    message.error(errorText(e))
  }
}
</script>
<template>
  <div class="admin-shell" @keydown.esc="open && toggleMenu()" :style="themeStyle(site)">
    <div class="landscape" aria-hidden="true" />
    <div class="admin-veil" />
    <button v-if="open" class="sidebar-overlay" @click="toggleMenu" aria-label="关闭侧栏" />
    <aside id="admin-sidebar" ref="sidebar" class="admin-sidebar" :class="{ open }">
      <NuxtLink to="/admin/dashboard" class="brand">
        <span class="brand-mark">{{ Array.from(site.name)[0] }}</span>
        <span>
          {{ site.name }}
          <small>CONTENT STUDIO / 管理后台</small>
        </span>
      </NuxtLink>
      <nav class="admin-nav" aria-label="管理导航">
        <NuxtLink to="/admin/dashboard">
          <SiteIcon name="dashboard" />
          工作台
        </NuxtLink>
        <NuxtLink to="/admin/analytics">
          <SiteIcon name="chart" />
          数据统计
        </NuxtLink>
        <div class="nav-group">内容</div>
        <NuxtLink to="/admin/articles" :class="{ 'router-link-active': route.path.startsWith('/admin/editor/') }">
          <SiteIcon name="article" />
          文章管理
        </NuxtLink>
        <NuxtLink to="/admin/taxonomy">
          <SiteIcon name="tags" />
          分类与标签
        </NuxtLink>
        <div class="nav-group">站点</div>
        <NuxtLink to="/admin/media">
          <SiteIcon name="image" />
          媒体库
        </NuxtLink>
        <NuxtLink to="/admin/site-info">
          <SiteIcon name="globe" />
          网站信息
        </NuxtLink>
        <NuxtLink to="/admin/settings">
          <SiteIcon name="settings" />
          系统设置
        </NuxtLink>
        <div class="nav-group">系统</div>
        <NuxtLink to="/admin/profile">
          <SiteIcon name="profile" />
          管理员资料
        </NuxtLink>
        <NuxtLink to="/admin/accounts">
          <SiteIcon name="accounts" />
          账号管理
        </NuxtLink>
        <NuxtLink to="/admin/logs">
          <SiteIcon name="logs" />
          操作日志
        </NuxtLink>
      </nav>
      <div class="sidebar-account">
        <AdminAvatar />
        <div>
          <strong>{{ account?.displayName || '管理员' }}</strong>
          <small>把想法，慢慢写下来。</small>
        </div>
        <button @click="signOut" aria-label="退出登录" title="退出登录"><SiteIcon name="logout" /></button>
      </div>
    </aside>
    <div class="admin-main">
      <header class="admin-topbar">
        <div>
          <button
            ref="menuButton"
            class="admin-menu"
            :aria-expanded="open"
            aria-controls="admin-sidebar"
            @click="toggleMenu"
            aria-label="打开管理导航"
          >
            <SiteIcon name="menu" />
          </button>
          <span>
            管理后台
            <i>/</i>
            {{ current }}
          </span>
        </div>
        <div class="admin-top-tools">
          <NuxtLink to="/" target="_blank">访问前台 ↗</NuxtLink>
          <NuxtLink to="/admin/profile" aria-label="管理员资料"><AdminAvatar class="small" /></NuxtLink>
        </div>
      </header>
      <main class="admin-content"><slot /></main>
      <footer class="admin-footer">CAIYA CONTENT STUDIO / 认真记录，缓慢生长。</footer>
    </div>
  </div>
</template>
