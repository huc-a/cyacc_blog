import { test, expect, type Page } from '@playwright/test'
import { login, mutate } from './helpers'

async function uiLogin(page: Page) {
  await login(page.request)
  await page.goto('/admin/dashboard')
  await expect(page.locator('.admin-content')).toBeVisible()
}
async function confirm(page: Page) { await page.getByRole('button', { name: '确认', exact: true }).click() }
async function saved(page: Page) { await expect(page.locator('.editor-topbar')).toContainText('已保存') }

test('UI draft, preview, publish, frozen public version, trash, restore and logout', async ({ page, request }) => {
  const title = `后台验收 admin-flow-${Date.now()}`, errors: string[] = []
  page.on('pageerror', e => errors.push(e.message))
  let id: string | undefined
  const sessionId = async () => (await page.context().cookies()).find(c => c.name === 'JSESSIONID')?.value
  expect((await page.request.get('/api/auth/csrf')).ok()).toBe(true)
  const anonymousId = await sessionId()
  await uiLogin(page)
  const authenticatedId = await sessionId()
  // Assert rotation without exposing either cookie in a failed assertion.
  expect(Boolean(anonymousId && authenticatedId && anonymousId !== authenticatedId)).toBe(true)
  try {
    await page.goto('/admin/editor/new')
    await page.getByLabel('标题', { exact: true }).fill(title)
    await page.getByLabel('摘要', { exact: true }).fill('通过真实浏览器完成发布流程')
    await page.getByRole('textbox', { name: '正文', exact: true }).fill('## 第一版\n\n公开版本一。')
    await page.getByRole('button', { name: '保存草稿', exact: true }).click()
    await expect(page).toHaveURL(/\/admin\/editor\/\d+/); id = page.url().split('/').pop()
    await saved(page)
    const slugField = page.getByLabel('访问地址')
    await expect(slugField).toBeDisabled()
    await expect(slugField).toHaveValue(/^\d+$/)
    const slug = await slugField.inputValue()
    expect((await request.get(`/api/public/contents/${slug}`)).status()).toBe(404)
    await page.getByRole('button', { name: '阅读预览', exact: true }).click()
    await expect(page.locator('.editor-paper .prose')).toContainText('公开版本一')
    await page.getByRole('button', { name: 'Markdown', exact: true }).click()
    await page.getByRole('button', { name: '发布', exact: true }).click(); await confirm(page)
    await expect(page.locator('.editor-topbar .state-badge')).toHaveText('已发布')
    await expect.poll(async () => (await (await request.get(`/api/public/contents/${slug}`)).json()).bodyMarkdown).toContain('公开版本一')
    await page.getByRole('textbox', { name: '正文', exact: true }).fill('## 第二版\n\n仍在修改的第二版。')
    await page.getByRole('button', { name: '保存草稿', exact: true }).click(); await saved(page)
    expect((await (await request.get(`/api/public/contents/${slug}`)).json()).bodyMarkdown).toContain('公开版本一')
    await page.screenshot({ path: 'test-results/admin-editor-desktop.png', fullPage: true })
    await page.goto('/admin/articles')
    await page.getByRole('searchbox', { name: '搜索管理内容' }).fill(title)
    await page.getByRole('button', { name: '搜索', exact: true }).click()
    const row = page.getByRole('row').filter({ hasText: title })
    await row.getByRole('button', { name: '回收', exact: true }).click(); await confirm(page)
    await expect(row).toHaveCount(0)
    expect((await request.get(`/api/public/contents/${slug}`)).status()).toBe(404)
    await page.getByRole('button', { name: '回收站', exact: true }).click()
    await row.getByRole('button', { name: '恢复', exact: true }).click(); await confirm(page)
    await expect(row).toHaveCount(0)
    expect((await request.get(`/api/public/contents/${slug}`)).status()).toBe(404)
    await page.goto(`/admin/editor/${id}`)
    await page.getByRole('button', { name: '发布', exact: true }).click(); await confirm(page)
    await expect(page.locator('.editor-topbar .state-badge')).toHaveText('已发布')
    await expect.poll(async () => (await (await request.get(`/api/public/contents/${slug}`)).json()).bodyMarkdown).toContain('仍在修改的第二版')
    await page.getByRole('button', { name: '退出登录', exact: true }).click()
    await expect(page).toHaveURL(/\/admin\/login/)
    expect((await page.request.get(`/api/admin/contents/${id}`)).status()).toBe(401)
    expect(errors).toEqual([])
  } finally {
    if (id) { await login(request); const item = await (await request.get(`/api/admin/contents/${id}`)).json(); if (!item.deletedAt) await mutate(request, 'POST', `/api/admin/contents/${id}/trash`, { lockVersion: item.lockVersion }) }
  }
})

test('site appearance preview, publication, visitor isolation and referenced media protection', async ({ page, request, browser, baseURL }) => {
  await uiLogin(page)
  const api = page.request, initial = await (await api.get('/api/admin/site')).json()
  const visitor = await browser.newPage({ baseURL, colorScheme: 'light' })
  const defaults = { banner: 'wallpaper', color: 'lilac', mode: 'dark' }
  const option = (name: string) => page.getByRole('radio', { name, exact: true })
  const save = page.getByRole('button', { name: '保存设置', exact: true })
  async function checkSiteLook(target: Page, mode: 'dark' | 'system', dark: boolean) {
    const shell = target.locator('.site-shell')
    await expect(shell).toHaveAttribute('data-banner', defaults.banner)
    await expect(shell).toHaveAttribute('data-color', defaults.color)
    await expect(shell).toHaveAttribute('data-mode', mode)
    if (dark) await expect(shell).toHaveClass(/dark/)
    else await expect(shell).not.toHaveClass(/dark/)
  }
  const shell = visitor.locator('.site-shell')
  let asset: { id: number } | undefined
  try {
    await page.goto('/admin/media')
    const response = page.waitForResponse(r => r.url().endsWith('/api/admin/media') && r.request().method() === 'POST')
    // Use distinct pixels so server-side deduplication never reuses a cover from another test.
    const pixels = await page.evaluate(() => {
      const canvas = document.createElement('canvas')
      canvas.width = canvas.height = 2
      const context = canvas.getContext('2d')!
      const image = context.createImageData(2, 2)
      crypto.getRandomValues(image.data)
      for (let i = 3; i < image.data.length; i += 4) image.data[i] = 255
      context.putImageData(image, 0, 0)
      return canvas.toDataURL('image/png').split(',')[1]!
    })
    const name = `background-${Date.now()}.png`
    await page.getByLabel('上传图片文件').setInputFiles({ name, mimeType: 'image/png', buffer: Buffer.from(pixels, 'base64') })
    const upload = await response; expect(upload.ok(), await upload.text()).toBeTruthy(); asset = await upload.json() as { id: number }
    await expect(page.getByRole('heading', { name })).toBeVisible()
    expect((await request.get(`/api/public/media/${asset.id}`)).status()).toBe(404)
    await page.goto('/admin/settings')
    const preview = page.getByRole('img', { name: '首页外观预览' })
    await option('站点壁纸').check()
    if (!initial.settings.backgroundAssetId) {
      await expect(preview).toHaveAttribute('data-banner', 'coast')
      await expect(page.getByText(/尚未上传站点壁纸/)).toBeVisible()
    }
    await page.getByRole('button', { name: /从媒体库选择.*背景/ }).click()
    await page.locator('.picker-grid').getByRole('button', { name }).click()
    const choices = ['站点壁纸', '藤萝紫', '暗色']
    for (const name of choices) await option(name).check()
    await expect(preview).toHaveAttribute('data-banner', defaults.banner)
    await expect(preview).toHaveAttribute('data-color', defaults.color)
    await expect(preview).toHaveAttribute('data-mode', defaults.mode)
    await expect(page.getByAltText('自定义背景图预览')).toHaveAttribute('src', `/api/admin/media/${asset.id}/file`)
    const before = await (await request.get('/api/public/site')).json()
    expect(before.backgroundAssetId).toBe(initial.settings.backgroundAssetId)
    expect(before.appearance).toEqual(initial.settings.appearance)
    await save.click()
    await expect(page.locator('.n-message-container')).toContainText('系统设置已保存')
    await expect(save).toBeDisabled()
    await page.reload()
    for (const name of choices) await expect(option(name)).toBeChecked()
    const published = await (await request.get('/api/public/site')).json()
    expect(published.backgroundAssetId).toBe(asset.id)
    expect(published.appearance).toEqual(defaults)
    expect((await request.get(`/api/public/media/${asset.id}`)).status()).toBe(200)
    await visitor.goto('/')
    await checkSiteLook(visitor, 'dark', true)
    await expect(visitor.locator('.home-hero')).toHaveCSS('background-image', new RegExp(`/api/public/media/${asset.id}`))
    await visitor.screenshot({ path: 'test-results/home-custom-background.png', fullPage: true })

    // Personal choices must survive changes to the site until the visitor resets them.
    const menu = visitor.getByRole('button', { name: '外观设置' })
    await menu.click()
    await visitor.getByRole('button', { name: '落日橙' }).click()
    await visitor.getByRole('button', { name: '简洁', exact: true }).click()
    await visitor.keyboard.press('Escape')
    await visitor.getByRole('button', { name: '切换到亮色' }).click()
    await expect(shell).not.toHaveClass(/dark/)
    expect((await (await api.get('/api/admin/site')).json()).settings.appearance).toEqual(defaults)

    await option('跟随系统').check()
    await expect(preview).toHaveAttribute('data-mode', 'system')
    await save.click()
    await expect(page.locator('.n-message-container')).toContainText('系统设置已保存')
    expect((await (await request.get('/api/public/site')).json()).appearance).toEqual({ ...defaults, mode: 'system' })
    await page.emulateMedia({ colorScheme: 'dark' })
    await page.goto('/')
    await checkSiteLook(page, 'system', true)

    await visitor.emulateMedia({ colorScheme: 'dark' })
    await visitor.reload()
    await expect(shell).toHaveAttribute('data-color', 'amber')
    await expect(shell).toHaveAttribute('data-banner', 'plain')
    await expect(shell).toHaveAttribute('data-mode', 'light')
    await expect(shell).not.toHaveClass(/dark/)
    await expect(visitor.locator('.mobile-menu')).toBeEnabled()
    await menu.click()
    await visitor.getByRole('button', { name: '恢复站点默认' }).click()
    await checkSiteLook(visitor, 'system', true)
    await visitor.emulateMedia({ colorScheme: 'light' })
    await checkSiteLook(visitor, 'system', false)
    await visitor.reload()
    await checkSiteLook(visitor, 'system', false)
    await page.goto('/admin/media')
    await page.locator('.media-card').filter({ hasText: name }).getByRole('button', { name: '删除', exact: true }).click(); await confirm(page)
    await expect(page.locator('.n-message-container')).toContainText(/引用|使用/)
    expect((await api.get(`/api/admin/media/${asset.id}/file`)).status()).toBe(200)
  } finally {
    const current = await (await api.get('/api/admin/site')).json()
    await mutate(api, 'PUT', '/api/admin/site', { settings: initial.settings, lockVersion: current.lockVersion })
    if (asset) await mutate(api, 'DELETE', `/api/admin/media/${asset.id}`)
    await visitor.close()
  }
})

test('Markdown import, unsaved guard, optimistic conflict, admin pages and mobile navigation', async ({ page }) => {
  await uiLogin(page)
  const slug = `editor-check-${Date.now()}`; let id: string | undefined
  try {
    await page.goto('/admin/editor/new')
    await page.locator('input[type=file][accept*=".md"]').setInputFiles({
      name: 'article.md', mimeType: 'text/markdown',
      buffer: Buffer.from(`---\ntitle: ${slug}\nsummary: 来自 Markdown\n---\n## 导入标题\n\n这是导入的正文`)
    })
    await expect(page.getByLabel('标题', { exact: true })).toHaveValue(slug)
    await expect(page.getByLabel('摘要', { exact: true })).toHaveValue('来自 Markdown')
    await expect(page.getByRole('textbox', { name: '正文', exact: true })).toHaveValue(/这是导入的正文/)
    await page.getByLabel('版本说明').fill('第一版导入')
    await page.getByRole('link', { name: '返回列表', exact: true }).click()
    await expect(page.getByText('还有未保存的修改。离开后，这些修改将丢失。')).toBeVisible()
    await page.getByRole('button', { name: '取消', exact: true }).click()
    await page.getByRole('button', { name: '保存草稿', exact: true }).click()
    await expect(page).toHaveURL(/\/admin\/editor\/\d+/); id = page.url().split('/').pop(); await saved(page)
    const item = await (await page.request.get(`/api/admin/contents/${id}`)).json()
    await expect(page.getByLabel('版本说明')).toHaveValue('第一版导入')
    expect(item.bodyMarkdown).toContain('这是导入的正文')
    await mutate(page.request, 'PUT', `/api/admin/contents/${id}`, { type: 'article', slug: item.slug, title: '来自另一个页面的修改', summary: item.summary, bodyMarkdown: item.bodyMarkdown, lockVersion: item.lockVersion })
    await page.getByLabel('标题', { exact: true }).fill('过期页面的修改')
    await page.getByRole('button', { name: '保存草稿', exact: true }).click()
    await expect(page.locator('.n-message-container')).toContainText(/冲突|刷新|修改/)
    expect((await (await page.request.get(`/api/admin/contents/${id}`)).json()).title).toBe('来自另一个页面的修改')
    await page.getByRole('link', { name: '返回列表', exact: true }).click(); await confirm(page)
    for (const path of ['dashboard', 'taxonomy', 'settings', 'logs', 'analytics', 'articles', 'site-info', 'profile']) {
      await page.goto(`/admin/${path}`); await expect(page.locator('.admin-content h1')).toBeVisible()
    }
    await page.setViewportSize({ width: 390, height: 844 }); await page.goto('/admin/dashboard')
    await page.getByRole('button', { name: '打开管理导航' }).click()
    await page.getByRole('navigation', { name: '管理导航' }).getByRole('link', { name: '媒体库' }).click()
    await expect(page.locator('.admin-content h1')).toHaveText('媒体库')
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBeTruthy()
    await expect(page.locator('.admin-sidebar')).not.toHaveClass(/open/)
    await page.screenshot({ path: 'test-results/admin-mobile.png', fullPage: true, animations: 'disabled' })
  } finally {
    if (id) { const current = await (await page.request.get(`/api/admin/contents/${id}`)).json(); await mutate(page.request, 'POST', `/api/admin/contents/${id}/trash`, { lockVersion: current.lockVersion }) }
  }
})

test('a failed first publication can retry without creating a second draft', async ({ page, request }) => {
  await uiLogin(page)
  await page.goto('/admin/editor/new')
  await page.getByLabel('标题', { exact: true }).fill(`重试发布 ${Date.now()}`)
  const body = page.getByRole('textbox', { name: '正文', exact: true })
  await body.fill('待发布的正文')
  const publish = page.getByRole('button', { name: '发布', exact: true })
  // Leave the draft API real so the server still assigns its slug and optimistic lock.
  await page.route('**/api/admin/contents/*/publish', route => route.fulfill({
    status: 409, json: { message: '发布暂时失败' }
  }), { times: 1 })
  const created = page.waitForResponse(r => r.url().endsWith('/api/admin/contents') && r.request().method() === 'POST')
  await publish.click()
  await confirm(page)
  const draft = await (await created).json()
  try {
    await expect(page.locator('.n-message-container')).toContainText('发布暂时失败')
    await expect(page.getByLabel('访问地址')).toHaveValue(draft.slug)
    expect((await request.get(`/api/public/contents/${draft.slug}`)).status()).toBe(404)
    await body.fill('重试时修订的正文')
    await publish.click()
    await confirm(page)
    await expect(page).toHaveURL(`/admin/editor/${draft.id}`)
    await expect(page.locator('.editor-topbar .state-badge')).toHaveText('已发布')
    expect((await (await request.get(`/api/public/contents/${draft.slug}`)).json()).bodyMarkdown).toBe('重试时修订的正文')
    await page.reload()
    await expect(body).toHaveValue('重试时修订的正文')
    // Hold the real save response until another edit is made, without relying on network timing.
    let release!: () => void
    const resume = new Promise<void>(resolve => { release = resolve })
    const path = `/api/admin/contents/${draft.id}`
    await page.route(path, async route => {
      const response = await route.fetch()
      await resume
      await route.fulfill({ response })
    }, { times: 1 })
    await body.fill('提交的工作稿')
    const saving = page.waitForRequest(r => r.url().endsWith(path) && r.method() === 'PUT')
    await page.getByRole('button', { name: '保存草稿', exact: true }).click()
    try {
      await saving
      await body.fill('再次更新的正文')
    } finally { release() }
    await expect(page.locator('.editor-topbar')).toContainText('有未保存修改')
    expect((await (await page.request.get(path)).json()).bodyMarkdown).toBe('提交的工作稿')
    await expect(body).toHaveValue('再次更新的正文')
    await page.getByRole('button', { name: '更新发布', exact: true }).click()
    await confirm(page)
    await expect.poll(async () => (await (await request.get(`/api/public/contents/${draft.slug}`)).json()).bodyMarkdown).toBe('再次更新的正文')
  } finally {
    const current = await (await page.request.get(`/api/admin/contents/${draft.id}`)).json()
    await mutate(page.request, 'POST', `/api/admin/contents/${draft.id}/trash`, { lockVersion: current.lockVersion })
  }
})
