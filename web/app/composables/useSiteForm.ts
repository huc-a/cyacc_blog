import { useMessage } from 'naive-ui'
import type { SiteSettings } from '~/types'
import { normalizeAppearance } from '~/utils/appearance'

export type SiteFormData = { settings: SiteSettings; lockVersion: number }

export function useSiteForm(loaded: SiteFormData, uploading: Ref<boolean>, savedMessage: string) {
  // Old sites store only the legacy background key. Normalizing before the
  // snapshot keeps both settings screens clean until an admin makes an edit.
  const settings = ref({ ...loaded.settings, appearance: normalizeAppearance(loaded.settings) })
  const version = ref(loaded.lockVersion)
  const snapshot = ref(JSON.stringify(settings.value))
  const dirty = computed(() => snapshot.value !== JSON.stringify(settings.value))
  const busy = ref(false)
  const canSave = computed(() => dirty.value && !uploading.value && !busy.value)
  const message = useMessage()
  const api = useApi()
  const { data: publicSettings } = useNuxtData<SiteSettings>('site-settings')

  useUnsavedChanges(computed(() => dirty.value || uploading.value))

  async function save() {
    if (!canSave.value) return
    if (![settings.value.name, settings.value.author, settings.value.headline].every(v => v.trim())) {
      message.error('请填写站点名称、作者名称和首页标题')
      return
    }
    busy.value = true
    const submitted = JSON.stringify(settings.value)
    try {
      const result = await api<SiteFormData>('/api/admin/site', {
        method: 'PUT',
        body: { settings: JSON.parse(submitted), lockVersion: version.value }
      })
      version.value = result.lockVersion
      const saved = { ...result.settings, appearance: normalizeAppearance(result.settings) }
      if (submitted === JSON.stringify(settings.value)) settings.value = saved
      else settings.value.background = saved.background
      snapshot.value = JSON.stringify(saved)
      publicSettings.value = { ...saved, appearance: { ...saved.appearance } }
      message.success(savedMessage)
    } catch (e) {
      message.error(errorText(e))
    } finally {
      busy.value = false
    }
  }
  return { settings, canSave, busy, save }
}
