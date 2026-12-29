import type { SiteAppearance, SiteSettings } from '~/types'
import { appearanceOverrides, resolveAppearance } from '~/utils/appearance'

export function useAppearance(site: Ref<SiteSettings>) {
  const overrides = useCookie<Partial<SiteAppearance> | null>('site-look', { maxAge: 31536000, sameSite: 'lax' })
  const look = computed(() => resolveAppearance(site.value, overrides.value))
  const systemDark = ref(false)
  const dark = computed(() => look.value.mode === 'dark' || (look.value.mode === 'system' && systemDark.value))
  let media: MediaQueryList | undefined
  function syncTheme() { systemDark.value = !!media?.matches }
  onMounted(() => {
    media = window.matchMedia('(prefers-color-scheme: dark)')
    syncTheme()
    media.addEventListener('change', syncTheme)
  })
  onUnmounted(() => media?.removeEventListener('change', syncTheme))

  function customize(change: Partial<SiteAppearance>) {
    overrides.value = { ...appearanceOverrides(overrides.value), ...change }
  }
  function restore() { overrides.value = null }
  return { look, dark, customize, restore }
}
