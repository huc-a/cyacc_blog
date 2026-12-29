<script setup lang="ts">
import { defaultSite, themeStyle } from '~/utils/site'
const links = [
  { path: '/', name: '首页', icon: 'home' },
  { path: '/articles', name: '文章', icon: 'article' },
  { path: '/about', name: '关于', icon: 'profile' }
]
const menuButton = ref<HTMLButtonElement>()
function onFocusOut(event: FocusEvent) {
  if (event.relatedTarget && !(event.currentTarget as HTMLElement).contains(event.relatedTarget as Node))
    menu.value = false
}
function toggleMenu() {
  searching.value = false
  menu.value = !menu.value
}
function closeMenu() {
  menu.value = false
  menuButton.value?.focus()
}
const { data, error } = await useSite()
const site = computed(() => data.value || defaultSite)
const menu = ref(false),
  ready = ref(false)
const searching = ref(false),
  scrolled = ref(false)
watch(searching, (open) => {
  if (open) menu.value = false
})
function onScroll() {
  scrolled.value = window.scrollY > 36
}
onMounted(() => {
  ready.value = true
  onScroll()
  window.addEventListener('scroll', onScroll, { passive: true })
})
onUnmounted(() => window.removeEventListener('scroll', onScroll))
const route = useRoute()
watch(
  () => route.fullPath,
  () => {
    menu.value = false
    searching.value = false
  }
)
useSeoMeta({
  titleTemplate: (title) => (title ? `${title} · ${site.value.name}` : site.value.name),
  description: () => site.value.description
})
</script>
<template>
  <div class="site-shell" :style="themeStyle(site)">
    <div class="landscape" aria-hidden="true" />
    <div class="veil" aria-hidden="true" />
    <a class="skip-link" href="#main">跳到正文</a>
    <header
      class="nav-shell wrap"
      @keydown.esc="menu && closeMenu()"
      @focusout="onFocusOut"
      :class="{ scrolled, searching, 'menu-open': menu }"
    >
      <NuxtLink to="/" class="brand" aria-label="返回首页">
        <span class="brand-mark">{{ Array.from(site.name)[0] }}</span>
        <span>{{ site.name }}</span>
      </NuxtLink>
      <nav class="desktop-nav" aria-label="主导航">
        <NuxtLink
          v-for="link in links"
          :key="link.path"
          :to="link.path"
          :class="{ current: link.path === '/articles' && route.path.startsWith('/articles/') }"
          @click="menu = false"
        >
          <SiteIcon :name="link.icon" />
          {{ link.name }}
        </NuxtLink>
      </nav>
      <div class="nav-tools">
        <HeaderSearch v-model:open="searching" />
        <button
          ref="menuButton"
          :disabled="!ready"
          class="mobile-menu"
          :aria-expanded="menu"
          :aria-label="menu ? '关闭导航' : '打开导航'"
          @click="toggleMenu"
        >
          {{ menu ? '×' : '☰' }}
        </button>
      </div>
      <nav v-if="menu" class="mobile-nav" aria-label="移动导航">
        <NuxtLink
          v-for="link in links"
          :key="link.path"
          :to="link.path"
          :class="{ current: link.path === '/articles' && route.path.startsWith('/articles/') }"
          @click="menu = false"
        >
          <SiteIcon :name="link.icon" />
          {{ link.name }}
        </NuxtLink>
      </nav>
    </header>
    <div v-if="error" class="connection-error wrap" role="alert">站点服务暂时不可用，请稍后刷新。</div>
    <main id="main" @click="menu = false"><slot /></main>
    <footer class="site-footer wrap">
      <div class="footer-identity">
        <span>© {{ new Date().getFullYear() }} {{ site.name }}{{ site.footer ? ' · ' + site.footer : '' }}</span>
        <a
          v-if="site.icpNumber"
          href="https://beian.miit.gov.cn/"
          target="_blank"
          rel="noopener noreferrer"
          class="icp-record"
        >
          {{ site.icpNumber }}
        </a>
        <a
          v-if="site.policeNumber"
          :href="`https://beian.mps.gov.cn/#/query/webSearch?code=${site.policeNumber.replace(/\D/g, '')}`"
          target="_blank"
          rel="noopener noreferrer"
          class="police-record"
        >
          {{ site.policeNumber }}
        </a>
        <span v-else class="police-record pending">公安备案办理中</span>
      </div>
    </footer>
  </div>
</template>
