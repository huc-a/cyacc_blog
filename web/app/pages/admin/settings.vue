<script setup lang="ts">
import type { SiteFormData } from '~/composables/useSiteForm'
import type { Page, Content } from '~/types'
import { useMessage } from 'naive-ui'
definePageMeta({ layout: 'admin' })
useSeoMeta({ title: '系统设置' })
const api = useApi(),
  message = useMessage()
const loaded = await api<SiteFormData>('/api/admin/site')
const uploadingBackground = ref(false),
  uploadingWallpaper = ref(false),
  uploadingDefaultCover = ref(false)
const uploading = computed(
  () => uploadingBackground.value || uploadingWallpaper.value || uploadingDefaultCover.value
)
const { settings, canSave, busy, save } = useSiteForm(loaded, uploading, '系统设置已保存')
const exporting = ref(false)
async function exportContents() {
  exporting.value = true
  try {
    const items: Content[] = []
    for (const status of ['all', 'trash']) {
      let page = 1,
        total = 0
      do {
        const result = await api<Page<Content>>(`/api/admin/contents?status=${status}&page=${page}&size=50`)
        total = result.total
        for (let i = 0; i < result.items.length; i += 4) {
          const batch = result.items.slice(i, i + 4)
          items.push(...(await Promise.all(batch.map((item) => api<Content>(`/api/admin/contents/${item.id}`)))))
        }
        page++
      } while ((page - 1) * 50 < total)
    }
    const payload = {
      exportedAt: new Date().toISOString(),
      format: 'caiya-content-export-v1',
      note: 'Current working revisions only; media binaries and frozen history require a full database and media backup.',
      site: (await api<typeof loaded>('/api/admin/site')).settings,
      taxonomy: await api('/api/admin/taxonomy'),
      contents: items
    }
    const url = URL.createObjectURL(new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' }))
    const link = document.createElement('a')
    link.href = url
    link.download = `caiya-content-${new Date().toISOString().slice(0, 10)}.json`
    link.click()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
    message.success('内容导出已开始下载')
  } catch (e) {
    message.error(errorText(e))
  } finally {
    exporting.value = false
  }
}
</script>
<template>
  <div>
    <AdminPageHead title="系统设置" subtitle="设置访客首次打开博客时的外观。已自行调整外观的访客会保留个人偏好。">
      <button class="primary" :disabled="!canSave || exporting" @click="save">保存设置</button>
    </AdminPageHead>
    <div class="settings-panels">
      <section class="studio-panel appearance-panel">
        <h2>站点默认外观</h2>
        <AdminAppearance :site="settings" @change="settings.appearance = $event" />
        <div class="settings-divider" />
        <h2>自定义背景图</h2>
        <SiteImageControl
          v-model="settings.backgroundAssetId"
          v-model:busy="uploadingBackground"
          kind="wallpaper"
          label="自定义背景图"
          save-hint="保存设置后生效"
        />
      </section>
      <section class="studio-panel">
        <h2>登录页壁纸</h2>
        <SiteImageControl
          v-model="settings.loginBackgroundAssetId"
          v-model:busy="uploadingWallpaper"
          kind="wallpaper"
          label="登录页壁纸"
          save-hint="保存设置后生效"
        />
        <p class="admin-footnote">未选择时沿用博客背景。登录页对所有访客可见。</p>
        <div class="settings-divider" />
        <h2>默认文章封面</h2>
        <SiteImageControl
          v-model="settings.defaultCoverAssetId"
          v-model:busy="uploadingDefaultCover"
          kind="cover"
          label="默认文章封面"
          save-hint="保存设置后应用于未单独设置封面的内容"
        />
      </section>
      <section class="studio-panel">
        <h2>数据导出与备份</h2>
        <p class="admin-footnote">
          导出已保存的文章（含回收站）、分类、标签和网站设置。导出文件不包含图片原件、历史版本和未保存的修改。
        </p>
        <button :disabled="busy || exporting || uploading" @click="exportContents">
          {{ exporting ? '正在导出…' : '导出内容 JSON' }}
        </button>
        <div class="help-note">
          完整备份与恢复：使用项目提供的备份脚本，同时保存数据库与上传目录。恢复前先在隔离环境验证。
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.settings-panels {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 20px;
  max-width: 960px;
}
.appearance-panel { container-type: inline-size; }
.settings-panels h2 { margin-bottom: 14px; }
.settings-divider { margin-block: 20px; }
.settings-panels :deep(.admin-footnote) { margin: 8px 0 0; font-size: 12px !important; }
.settings-panels :deep(.site-image-control) {
  display: grid;
  align-items: center;
  grid-template-columns: minmax(140px, 26%) minmax(0, 1fr);
  column-gap: 18px;
  margin: 0;
}
.settings-panels :deep(.site-image-control .admin-actions) { align-self: end; }
.settings-panels :deep(.site-image-control .admin-footnote) { align-self: start; }
.settings-panels :deep(.site-image-control :is(.image-empty, .background-thumb)) {
  grid-row: span 2;
  display: grid;
  place-items: center;
  margin: 0;
  height: 100px;
  border-radius: 9px;
  text-align: center;
  font-size: 12px;
  color: #53665b;
}
.settings-panels :deep(.image-empty) { padding: 10px; }
.settings-panels > :last-child button { margin-top: 12px; }
@media (max-width: 900px) {
  .settings-panels :deep(.site-image-control) { grid-template-columns: minmax(0, 1fr); }
  .settings-panels :deep(.site-image-control .admin-actions) { margin-top: 12px; }
  .settings-panels :deep(.site-image-control .image-empty) { height: auto; min-height: 60px; }
  .settings-panels :deep(.site-image-control button) { min-height: 40px; }
}
</style>
