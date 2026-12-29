import type { SiteAppearance, SiteSettings } from '~/types'

export const palette = [
  ['sky', '晴空蓝'], ['mint', '薄荷绿'], ['lilac', '藤萝紫'], ['rose', '樱花粉'], ['amber', '落日橙']
] as const satisfies readonly (readonly [SiteAppearance['color'], string])[]

export const displayModes = [
  ['light', '亮色'], ['dark', '暗色'], ['system', '跟随系统']
] as const satisfies readonly (readonly [SiteAppearance['mode'], string])[]

const legacyBanners = { mist: 'coast', blue: 'wallpaper', dusk: 'plain' } as const

// Only explicit, recognized preferences may override the site's current defaults.
export function appearanceOverrides(value: unknown): Partial<SiteAppearance> {
  const clean: Partial<SiteAppearance> = {}
  if (!value || typeof value !== 'object') return clean
  const { banner, color, mode } = value as Partial<SiteAppearance>
  if (banner === 'coast' || banner === 'wallpaper' || banner === 'plain') clean.banner = banner
  if (color && palette.some(([key]) => key === color)) clean.color = color
  if (mode && displayModes.some(([key]) => key === mode)) clean.mode = mode
  return clean
}

type AppearanceInput = Pick<SiteSettings, 'background'> & { appearance?: Partial<SiteAppearance> }

export function normalizeAppearance(site: AppearanceInput): SiteAppearance {
  return {
    banner: legacyBanners[site.background] || 'coast',
    color: 'sky',
    mode: 'light',
    ...appearanceOverrides(site.appearance)
  }
}

export function resolveAppearance(site: AppearanceInput & Pick<SiteSettings, 'backgroundAssetId'>, override: unknown) {
  const result = { ...normalizeAppearance(site), ...appearanceOverrides(override) }
  if (result.banner === 'wallpaper' && !site.backgroundAssetId) result.banner = 'coast'
  return result
}
