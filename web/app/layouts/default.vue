<script setup lang="ts">
import { defaultSite, themeStyle } from '~/utils/site'
import { displayModes, palette } from '~/utils/appearance'
const links = [
  { path: '/', name: '首页', icon: 'home' },
  { path: '/articles', name: '文章', icon: 'article' },
  { path: '/topics', name: '分类与标签', icon: 'tags' },
  { path: '/about', name: '关于', icon: 'profile' }
]
const appearance = ref(false)
const paintButton = ref<HTMLButtonElement>()
const menuButton = ref<HTMLButtonElement>()
function onFocusOut(event: FocusEvent) {
  if (event.relatedTarget && !(event.currentTarget as HTMLElement).contains(event.relatedTarget as Node)) {
    menu.value = false
    appearance.value = false
  }
}
function toggleMenu() {
  appearance.value = false
  searching.value = false
  menu.value = !menu.value
}
function closeMenu() {
  menu.value = false
  if (appearance.value) paintButton.value?.focus()
  else menuButton.value?.focus()
  appearance.value = false
}
const { data, error } = await useSite()
const site = computed(() => data.value || defaultSite)
const { look, dark, customize, restore } = useAppearance(site)
const menu = ref(false),
  ready = ref(false)
const searching = ref(false),
  scrolled = ref(false)
watch(searching, (open) => {
  if (open) {
    menu.value = false
    appearance.value = false
  }
})
function scrollTop() { window.scrollTo({ top: 0 }) }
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
    appearance.value = false
  }
)
useSeoMeta({
  titleTemplate: (title) => (title ? `${title} · ${site.value.name}` : site.value.name),
  description: () => site.value.description
})
</script>
<template>
  <div class="site-shell" :style="themeStyle(site)" :data-color="look.color"
       :data-banner="look.banner" :data-mode="look.mode" :class="{ dark }"
       @click.self="appearance = menu = false">
    <a class="skip-link" href="#main">跳到正文</a>
    <header
      class="nav-shell wrap"
      @keydown.esc="(menu || appearance) && closeMenu()"
      @focusout="onFocusOut"
      :class="{ scrolled, searching, 'menu-open': menu }"
    >
      <NuxtLink to="/" class="brand" aria-label="返回首页">
        <svg width="34" height="34" viewBox="0 0 36 36" aria-hidden="true">
          <path fill="currentColor" d="M17 30C2 30 1 15 3 10c13 1 17 9 14 20Z"/>
          <path fill="#28c6a9" d="M18 23C17 10 23 5 34 4c0 12-5 20-16 19Z"/>
          <path d="M18 32c0-9 3-13 9-20m-9 18L9 18" fill="none" stroke="var(--surface)" stroke-width="2.4" stroke-linecap="round"/>
        </svg>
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
        <button ref="paintButton" class="nav-icon" aria-label="外观设置" title="外观设置"
                :aria-expanded="appearance" @click="menu = false; appearance = !appearance">
          <SiteIcon name="palette" />
        </button>
        <button class="nav-icon" :aria-label="dark ? '切换到亮色' : '切换到暗色'"
                @click="customize({ mode: dark ? 'light' : 'dark' })">
          <SiteIcon :name="dark ? 'sun' : 'moon'" />
        </button>
        <button
          ref="menuButton"
          :disabled="!ready"
          class="mobile-menu"
          :aria-expanded="menu"
          :aria-label="menu ? '关闭导航' : '打开导航'"
          @click="toggleMenu"
        >
          <SiteIcon :name="menu ? 'close' : 'menu'" />
        </button>
      </div>
      <section v-if="appearance" class="appearance" aria-label="外观设置">
        <h2>主题色</h2>
        <div class="swatches">
          <button v-for="[key, label] in palette" :key="key" :data-color="key" :title="label"
                  :aria-label="label" :aria-pressed="look.color === key" @click="customize({ color: key })">
            <SiteIcon v-if="look.color === key" name="check" />
          </button>
        </div>
        <h2>明暗模式</h2>
        <div class="banner-options">
          <button v-for="[key, label] in displayModes" :key="key" :aria-pressed="look.mode === key"
                  @click="customize({ mode: key })">{{ label }}</button>
        </div>
        <h2>首页横幅</h2>
        <div class="banner-options">
          <button :aria-pressed="look.banner === 'coast'" @click="customize({ banner: 'coast' })">夏日海岸</button>
          <button v-if="site.backgroundAssetId" :aria-pressed="look.banner === 'wallpaper'" @click="customize({ banner: 'wallpaper' })">站点壁纸</button>
          <button :aria-pressed="look.banner === 'plain'" @click="customize({ banner: 'plain' })">简洁</button>
        </div>
        <button class="restore quiet" @click="restore">恢复站点默认</button>
      </section>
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
    <main id="main" @click="menu = appearance = false"><slot /></main>
    <button v-if="scrolled" class="back-top" aria-label="回到顶部" @click="scrollTop"><SiteIcon name="up" /></button>
    <footer class="site-footer wrap" @click="menu = appearance = false">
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
