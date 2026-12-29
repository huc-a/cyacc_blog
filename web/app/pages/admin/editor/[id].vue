<script setup lang="ts">
import type { Content, MediaAsset, Taxon, Category } from '~/types'
import { statusText, contentUrl } from '~/utils/site'
import { NSelect, NModal, useMessage } from 'naive-ui'
definePageMeta({ layout: 'admin', key: (route) => route.path })
const route = useRoute(),
  api = useApi(),
  message = useMessage(),
  confirm = useConfirm()
const existingId = route.params.id === 'new' ? null : Number(route.params.id)
if (existingId !== null && (!Number.isSafeInteger(existingId) || existingId < 1))
  throw createError({ statusCode: 404, message: '文章不存在' })
type Article = Content & { changeNote?: string; lockVersion: number }
const item = ref<Article | null>(existingId ? await api<Article>(`/api/admin/contents/${existingId}`) : null)
const initialType = 'article' as const
if (item.value?.deletedAt) {
  await navigateTo('/admin/articles?status=trash')
}
const form = reactive({
  type: initialType,
  slug: item.value?.slug || '',
  title: item.value?.title || '',
  summary: item.value?.summary || '',
  bodyMarkdown: item.value?.bodyMarkdown || '',
  lockVersion: item.value?.lockVersion || 0,
  changeNote: item.value?.revisionState === 'editing' ? item.value.changeNote || '' : '',
  tagIds: item.value?.tagIds || [],
  categoryId: item.value?.categoryId || null,
  coverAssetId: item.value?.coverAssetId || null,
  galleryAssetIds: item.value?.galleryAssetIds || []
})
const snapshot = ref(JSON.stringify(form)),
  dirty = computed(() => snapshot.value !== JSON.stringify(form)),
  saving = ref(false),
  importing = ref(false),
  previewInline = ref(false)
const busy = computed(() => saving.value || importing.value)
const canPublish = computed(
  () => item.value?.publishStatus !== 'published' || item.value.revisionState === 'editing' || dirty.value
)
const picker = ref(false),
  pickUsage = ref<'body' | 'cover'>('body'),
  bodyInput = ref<HTMLTextAreaElement | null>(null)
const {
  data: taxonomy,
  refresh: refreshTags,
  error: taxonomyError
} = await useFetch<{ tags: Taxon[]; categories: Category[] }>('/api/admin/taxonomy')
const tags = computed(() => taxonomy.value?.tags.map((t) => ({ label: t.name, value: t.id })) || [])
const categories = computed(() =>
  (taxonomy.value?.categories || []).map((c: Category) => ({ label: c.name, value: c.id }))
)
const revisions = ref<
  { id: number; revisionNo: number; title: string; revisionState: string; changeNote?: string }[]
>([])
const showHistory = ref(false)
useUnsavedChanges(computed(() => dirty.value || importing.value))
useSeoMeta({ title: () => `${item.value ? '编辑' : '新建'}文章` })
const importNote = ref('')
async function loadMarkdown(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file || busy.value) return
  if (!/\.(md|markdown)$/i.test(file.name) || file.size > 1024 * 1024) {
    message.error('请选择 1 MB 以内的 Markdown 文件')
    return
  }
  if (
    dirty.value &&
    !(await confirm('载入 Markdown？', '文件会覆盖正文，并替换文件中指定的标题和摘要。现有标签会保留。'))
  )
    return
  importing.value = true
  importNote.value = ''
  try {
    let body = new TextDecoder('utf-8', { fatal: true }).decode(await file.arrayBuffer())
    let title = '',
      summary = ''
    const tagNames: string[] = []
    const fm = body.match(/^---\r?\n([\s\S]*?)\r?\n---[ \t]*(?:\r?\n|$)/)
    if (fm) {
      body = body.slice(fm[0].length).trimStart()
      const lines = (fm[1] || '').split(/\r?\n/)
      for (let i = 0; i < lines.length; i++) {
        const kv = (lines[i] || '').match(/^([A-Za-z_-]+):\s*(.*)$/)
        if (!kv) continue
        const key = (kv[1] || '').toLowerCase(),
          value = (kv[2] || '').trim().replace(/^["']|["']$/g, '')
        if (key === 'title') title = value
        else if (key === 'summary' || key === 'description') summary = value
        else if (key === 'tags') {
          if (value.startsWith('['))
            tagNames.push(
              ...value
                .replace(/^\[|\]$/g, '')
                .split(',')
                .map((x) => x.trim().replace(/^["']|["']$/g, ''))
                .filter(Boolean)
            )
          else if (value) tagNames.push(value)
          else
            for (let j = i + 1; j < lines.length; j++) {
              const d = (lines[j] || '').match(/^\s*-\s*(.+?)\s*$/)?.[1]
              if (!d) break
              tagNames.push(d.replace(/^["']|["']$/g, ''))
            }
        }
      }
    }
    if (!title) {
      const h1 = body.match(/^#\s+(.+?)\s*$/m)
      if (h1?.[1]) title = h1[1]
    }
    const firstHeading = body.match(/^#\s+(.+?)[ \t]*(?:\r?\n|$)/)
    if (title && title === firstHeading?.[1]) body = body.slice(firstHeading[0].length)
    if (title.length > 200 || summary.length > 5000 || body.length > 500000 || body.includes('\0')) {
      message.error('请检查文件。标题最多 200 字，摘要 5000 字，正文 50 万字，不能含空字符。')
      return
    }
    const known = new Map((taxonomy.value?.tags || []).map((t) => [t.name, t.id]))
    const ids = new Set(form.tagIds)
    const unique = [...new Set(tagNames)].filter(Boolean)
    const incoming = unique.filter((name) => !ids.has(known.get(name) ?? -1))
    if (ids.size + incoming.length > 30 || incoming.some((name) => name.length > 60)) {
      message.error('每篇文章最多 30 个标签，每个标签最多 60 字。请调整文件后重试。')
      return
    }
    if (title) form.title = title
    if (summary) form.summary = summary
    form.bodyMarkdown = body.trimStart()
    const failed: string[] = []
    let created = 0
    for (const name of incoming) {
      const id = known.get(name)
      if (id) ids.add(id)
      else {
        try {
          const tag = await api<Taxon>('/api/admin/taxonomy/tags', { method: 'POST', body: { name } })
          ids.add(tag.id)
          created++
        } catch {
          failed.push(name)
        }
      }
    }
    form.tagIds = [...ids]
    if (created) await refreshTags()
    importNote.value = `已载入 ${file.name}，正文 ${form.bodyMarkdown.length} 字，新增关联标签 ${incoming.length - failed.length} 个。`
    if (failed.length) {
      importNote.value += `未能添加标签「${failed.join('、')}」，请手动检查。`
      message.warning('正文已载入，部分标签未添加')
    } else message.success('Markdown 已载入当前文章')
  } catch {
    message.error('无法读取文件，请确认文件使用 UTF-8 编码。')
  } finally {
    importing.value = false
  }
}
async function save(publish = false) {
  if (busy.value || (publish ? !canPublish.value : item.value && !dirty.value)) return
  if (publish && (!form.title.trim() || !form.bodyMarkdown.trim())) {
    message.error('发布前请填写标题和正文')
    return
  }
  if (
    publish &&
    !(await confirm(
      '确认发布？',
      item.value?.publishStatus === 'published'
        ? '保存当前修改并更新公开版本，访客将看到这一版内容。'
        : '保存当前内容并对访客公开。'
    ))
  )
    return
  saving.value = true
  let publishing = false
  try {
    // Snapshot exactly the submitted revision. Typing while either request is in flight
    // must not mark later edits as saved or discard them during navigation.
    const submitted: typeof form = JSON.parse(JSON.stringify(form))
    let saved = item.value
    if (!saved || dirty.value) {
      saved = await api<Article>(saved ? `/api/admin/contents/${saved.id}` : '/api/admin/contents', {
        method: saved ? 'PUT' : 'POST',
        body: { ...submitted, slug: submitted.slug || null }
      })
      item.value = saved
      form.slug = submitted.slug = saved.slug
      form.lockVersion = submitted.lockVersion = saved.lockVersion
      snapshot.value = JSON.stringify(submitted)
    }
    if (publish) {
      publishing = true
      item.value = await api<Article>(`/api/admin/contents/${saved.id}/publish`, {
        method: 'POST',
        body: { lockVersion: saved.lockVersion }
      })
      form.lockVersion = submitted.lockVersion = item.value.lockVersion
      if (form.changeNote === submitted.changeNote) form.changeNote = ''
      submitted.changeNote = ''
      snapshot.value = JSON.stringify(submitted)
    }
    message.success(publish ? '内容已发布，前台已经更新' : '草稿已保存，公开版本保持原样')
    if (!existingId && !dirty.value && route.path === '/admin/editor/new')
      await navigateTo(`/admin/editor/${saved.id}`, { replace: true })
  } catch (e) {
    message.error(publishing ? `发布失败，已保留保存的版本。${errorText(e)}` : errorText(e))
  } finally {
    saving.value = false
  }
}
async function history() {
  if (!item.value) return
  try {
    revisions.value = await api(`/api/admin/contents/${item.value.id}/revisions`)
    showHistory.value = true
  } catch (e) {
    message.error(errorText(e))
  }
}
function insert(text: string) {
  const node = bodyInput.value
  const start = node?.selectionStart ?? form.bodyMarkdown.length,
    end = node?.selectionEnd ?? start
  form.bodyMarkdown = form.bodyMarkdown.slice(0, start) + text + form.bodyMarkdown.slice(end)
  nextTick(() => {
    node?.focus()
    node?.setSelectionRange(start + text.length, start + text.length)
  })
}
function pick(usage: typeof pickUsage.value) {
  pickUsage.value = usage
  picker.value = true
}
function chosen(asset: MediaAsset) {
  if (pickUsage.value === 'cover') form.coverAssetId = asset.id
  else insert(`\n![图片说明](/api/public/media/${asset.id})\n`)
}
function keydown(e: KeyboardEvent) {
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 's') {
    e.preventDefault()
    if (!busy.value) save()
  }
}
onMounted(() => window.addEventListener('keydown', keydown))
onUnmounted(() => window.removeEventListener('keydown', keydown))
</script>
<template>
  <div class="editor-page">
    <div class="editor-topbar">
      <div class="editor-identity">
        <NuxtLink to="/admin/articles" class="editor-back" aria-label="返回列表" title="返回列表">←</NuxtLink>
        <div class="editor-heading">
          <strong>{{ item ? '编辑' : '新建' }}文章</strong>
          <div class="editor-state">
            <span class="state-badge" :class="item?.publishStatus || 'draft'">
              {{ statusText(item?.publishStatus || 'draft') }}
            </span>
            <small role="status" :class="{ 'dirty-indicator': dirty }">
              {{
                importing ? '正在导入…' : saving ? '正在保存…' : dirty ? '有未保存修改' : item ? '已保存' : '新草稿'
              }}
            </small>
          </div>
        </div>
      </div>
      <div class="admin-actions editor-actions">
        <div class="editor-view-actions"><button v-if="item" class="quiet" @click="history">版本</button></div>
        <div class="editor-save-actions">
          <button :disabled="busy || (!!item && !dirty)" title="保存草稿（Ctrl / ⌘ + S）" @click="save()">
            保存草稿
          </button>
          <button class="primary" :disabled="busy || !canPublish" @click="save(true)">
            {{ item?.publishStatus === 'published' ? '更新发布' : '发布' }}
          </button>
        </div>
      </div>
    </div>
    <div class="editor-grid" :inert="importing">
      <section class="studio-panel editor-paper">
        <label class="sr-only" for="content-title">标题</label>
        <input
          id="content-title"
          v-model="form.title"
          class="editor-title"
          maxlength="200"
          placeholder="写下一个标题…"
        />
        <label class="sr-only" for="content-summary">摘要</label>
        <textarea
          id="content-summary"
          v-model="form.summary"
          class="editor-summary"
          maxlength="5000"
          placeholder="添加一段摘要…"
          rows="3"
        />
        <div class="editor-tabs">
          <button :class="{ active: !previewInline }" @click="previewInline = false">Markdown</button>
          <button :class="{ active: previewInline }" @click="previewInline = true">阅读预览</button>
          <small>{{ form.bodyMarkdown.length }} 字符</small>
        </div>
        <div v-if="!previewInline" class="editor-toolbar">
          <button @click="insert('## 小标题\n')" title="插入标题">H₂</button>
          <button @click="insert('**加粗文字**')" title="插入加粗">B</button>
          <button @click="insert('[链接文字](https://example.com)')" title="插入链接">↗ 链接</button>
          <button @click="insert('\n```\n代码\n```\n')" title="插入代码">&lt;/&gt;</button>
          <button @click="pick('body')">◫ 插入图片</button>
        </div>
        <textarea
          v-if="!previewInline"
          ref="bodyInput"
          v-model="form.bodyMarkdown"
          aria-label="正文"
          class="editor-body"
          maxlength="500000"
          placeholder="从这里开始，慢慢写下来…"
        />
        <MarkdownBody v-else :source="form.bodyMarkdown" preview />
        <div class="editor-bottom">
          <span>Ctrl / ⌘ + S 保存草稿</span>
          <span>工作稿与公开版本独立</span>
        </div>
      </section>
      <aside class="editor-settings">
        <section class="studio-panel">
          <h2>发布设置</h2>
          <p v-if="taxonomyError" role="alert" class="form-error">
            分类和标签加载失败。
            <button @click="refreshTags()">重试</button>
          </p>
          <div v-if="item" class="field">
            <label for="content-slug">访问地址</label>
            <input id="content-slug" v-model="form.slug" disabled placeholder="a-quiet-place" maxlength="160" />
            <small>创建后固定，不可修改。</small>
          </div>
          <div v-else class="field">
            <label>访问地址</label>
            <small style="margin: 0">保存后自动生成数字编号（如 /articles/12），不用手填。</small>
          </div>
          <div class="field">
            <label>分类</label>
            <NSelect
              v-model:value="form.categoryId"
              :options="categories"
              clearable
              filterable
              placeholder="选择分类"
              aria-label="内容分类"
            />
          </div>
          <div class="field">
            <label>标签</label>
            <NSelect
              v-model:value="form.tagIds"
              :options="tags"
              multiple
              :max-tag-count="6"
              :max="30"
              filterable
              placeholder="选择标签"
              aria-label="内容标签"
            />
          </div>
          <NuxtLink to="/admin/taxonomy" class="text-link">管理分类与标签 ↗</NuxtLink>
          <div class="field">
            <label for="change-note">版本说明</label>
            <input id="change-note" v-model="form.changeNote" maxlength="500" placeholder="记录这次修改的原因" />
          </div>
          <div class="help-note">保存草稿不会影响已发布内容；点击发布后，前台才会更新。</div>
        </section>
        <section v-if="!item" class="studio-panel">
          <h2>从 Markdown 导入</h2>
          <p class="admin-footnote" style="margin-top: 0">
            支持 1 MB 以内的 UTF-8 文件。正文载入后需保存草稿，新标签会立即创建。
          </p>
          <label class="import-drop">
            <input type="file" accept=".md,.markdown" class="sr-only" @change="loadMarkdown" />
            点击选择 .md 文件
          </label>
          <p v-if="importNote" class="import-result">{{ importNote }}</p>
        </section>
        <section class="studio-panel">
          <h2>封面图片</h2>
          <img
            v-if="form.coverAssetId"
            class="editor-cover"
            :src="`/api/admin/media/${form.coverAssetId}/file`"
            alt="封面预览"
          />
          <div class="admin-actions">
            <button @click="pick('cover')">选择封面</button>
            <button v-if="form.coverAssetId" @click="form.coverAssetId = null">移除</button>
          </div>
        </section>
        <NuxtLink v-if="item?.publishStatus === 'published'" :to="contentUrl(item)" target="_blank" class="button">
          查看公开版本 ↗
        </NuxtLink>
      </aside>
    </div>
    <MediaPicker v-model:show="picker" @select="chosen" />
    <NModal v-model:show="showHistory" preset="card" title="内容版本" style="width: min(700px, calc(100% - 30px))">
      <p class="admin-footnote">已发布版本保持冻结，新的修改保存在独立工作稿中。</p>
      <div v-for="r in revisions" :key="r.id" class="revision-row">
        <strong>第 {{ r.revisionNo }} 版 · {{ r.title || '未命名' }}</strong>
        <span>{{ statusText(r.revisionState) }}</span>
        <p>{{ r.changeNote || '没有版本说明' }}</p>
      </div>
    </NModal>
  </div>
</template>
