import type { Content, SiteSettings } from '~/types'
export const contentUrl = (item: Pick<Content, 'slug'>) => `/articles/${item.slug}`
const displayDate = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit'
})
export const dateText = (date?: string) => (date ? displayDate.format(new Date(date)) : '尚未发布')
export const defaultSite: SiteSettings = {
  name: '菜牙爱吃菜',
  description: '记录技术里的发现，也收藏生活中值得停留的片刻。',
  author: '菜牙',
  bio: '热爱技术，也认真生活。',
  github: '',
  email: '',
  footer: '风景作底，文字为先。',
  headline: '山色入笺，日常成诗。',
  subtitle: '记录技术里的发现，也收藏生活中值得停留的片刻。',
  background: 'mist',
  appearance: { banner: 'coast', color: 'sky', mode: 'light' },
  backgroundAssetId: null,
  glassOpacity: 0.66,
  articleOpacity: 0.88,
  blur: 18,
  fontSize: 19,
  lineHeight: 1.95,
  homeModules: ['article'],
  avatarAssetId: null,
  icpNumber: '',
  navTopOpacity: 0,
  navScrolledOpacity: 0.92,
  policeNumber: '',
  loginBackgroundAssetId: null,
  defaultCoverAssetId: null
}
export const themeStyle = (site: SiteSettings) => ({
  '--scene': site.backgroundAssetId ? `url("/api/public/media/${site.backgroundAssetId}")` : 'none',
  '--glass': site.glassOpacity,
  '--paper': site.articleOpacity,
  '--blur': `${site.blur}px`,
  '--reading-size': `${site.fontSize}px`,
  '--reading-line': site.lineHeight,
  '--nav-top-opacity': site.navTopOpacity ?? 0,
  '--nav-scrolled-opacity': site.navScrolledOpacity ?? 0.92
})
export const statusText = (status: string) =>
  ({ draft: '草稿', published: '已发布', offline: '已下线', editing: '工作稿', frozen: '已冻结' })[status] || status
