import { test, expect, type APIRequestContext } from '@playwright/test'
import { login, mutate } from './helpers'
const token = `browser-${Date.now()}`
let article: any
let fixtureRequest: APIRequestContext
test.beforeAll(async ({ playwright, baseURL }) => {
  const request = fixtureRequest = await playwright.request.newContext({ baseURL })
  await login(request)
  const csrf = await (await request.get('/api/auth/csrf')).json()
  const upload = await request.post('/api/admin/media', { headers: { [csrf.headerName]: csrf.token }, multipart: { file: { name: `${token}.png`, mimeType: 'image/png', buffer: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGNImNAAAALEAXGxfUYHAAAAAElFTkSuQmCC', 'base64') } } })
  expect(upload.ok()).toBeTruthy()
  const cover = await upload.json()
  const tag = await mutate(request, 'POST', '/api/admin/taxonomy/tags', { name: token, slug: token })
  article = await mutate(request, 'POST', '/api/admin/contents', { type: 'article', slug: token, title: `阅读验证 ${token}`, summary: '真实接口的前台浏览器测试', bodyMarkdown: '# 文字的节奏\n\n这是公开正文。\n\n<script>window.markdownExecuted=true</script>\n\n```js\nconsole.log("hello")\n```', lockVersion: 0, coverAssetId: cover.id, tagIds: [tag.id] })
  article = await mutate(request, 'POST', `/api/admin/contents/${article.id}/publish`, { lockVersion: article.lockVersion })
})
test.afterAll(async () => {
  if (!fixtureRequest) return
  try {
    if (!article) return
    const path = `/api/admin/contents/${article.id}`
    const current = await (await fixtureRequest.get(path)).json()
    await mutate(fixtureRequest, 'POST', path + '/trash', { lockVersion: current.lockVersion })
  }
  finally { await fixtureRequest.dispose() }
})
test('home, search, SSR reading and safe Markdown work with real content', async ({ page, request }) => {
  const errors: string[] = []; page.on('pageerror', e => errors.push(e.message))
  const ssr = await request.get(`/articles/${token}`); expect(ssr.status()).toBe(200); expect(await ssr.text()).toContain(`阅读验证 ${token}`)
  const site = await (await request.get('/api/public/site')).json()
  await page.goto('/'); await expect(page.getByRole('heading', { level: 1 })).toHaveText(site.headline)
  await expect(page.locator('.feed-column .content-card').filter({ hasText: token })).toHaveCount(1)
  await expect(page.locator('.sidebar-stack')).toBeVisible()
  await page.getByRole('button', { name: '搜索', exact: true }).click()
  await page.getByRole('searchbox', { name: '搜索内容' }).fill(token)
  await page.getByRole('button', { name: '提交搜索', exact: true }).click()
  await expect(page).toHaveURL(/\/search\?q=/)
  await page.locator('.nav-shell').getByRole('button', { name: '搜索', exact: true }).click()
  await page.locator('.header-search input').fill(`${token}-missing`)
  await page.getByRole('button', { name: '提交搜索' }).click()
  await expect(page.locator('.search-form input')).toHaveValue(`${token}-missing`)
  await expect(page.getByRole('heading', { name: '暂时没有找到相关记录。' })).toBeVisible()
  await page.locator('.search-form input').fill(token)
  await page.locator('.search-form').getByRole('button', { name: '搜索', exact: true }).click()
  await page.getByRole('link', { name: `阅读验证 ${token}`, exact: true }).click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText(`阅读验证 ${token}`)
  await expect(page.locator('.prose')).toContainText('这是公开正文')
  expect(await page.evaluate(() => (window as any).markdownExecuted)).toBeUndefined()
  await page.getByRole('button', { name: '专注模式', exact: true }).click(); await expect(page.locator('.reading')).toHaveClass(/focused/)
  await page.getByRole('button', { name: '增大字号' }).click(); await expect(page.locator('.reading-paper')).toHaveAttribute('style', /20px/)
  await page.screenshot({ path: 'test-results/reader-desktop.png', fullPage: true })
  expect(errors).toEqual([])
})
test('mobile table of contents, missing content, and navigation', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto(`/articles/${token}`)
  await page.locator('.mobile-toc summary').click()
  await page.locator('.mobile-toc').getByRole('link', { name: '文字的节奏' }).click()
  await expect(page.locator('.prose h2')).toBeInViewport()
  const missing = await page.goto('/articles/no-such-public-page'); expect(missing?.status()).toBe(404)
  await expect(page.getByRole('heading', { level: 1 })).toContainText('这一页')
  await page.setViewportSize({ width: 390, height: 844 }); await page.goto('/')
  await page.getByRole('button', { name: '打开导航' }).click(); await page.getByRole('navigation', { name: '移动导航' }).getByRole('link', { name: '文章', exact: true }).click()
  await expect(page).toHaveURL('/articles')
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBeTruthy()
  await page.screenshot({ path: 'test-results/mobile-collection.png', fullPage: true })
})

test('whole cards open details from cover, summary, metadata and keyboard', async ({ page }) => {
  await page.setViewportSize({ width: 1104, height: 828 })
  const card = page.locator('.content-card').filter({ has: page.getByRole('heading', { name: `阅读验证 ${token}`, exact: true }) })
  await page.goto('/')
  await expect(card.locator('a')).toHaveCount(1)
  await expect(card.locator('.card-meta')).toContainText('文章')
  await expect(card.locator('.card-tag')).toHaveText(`#${token}`)
  await expect(card.locator('.card-cover')).toBeVisible()
  await expect.poll(() => card.locator('.card-cover').evaluate((img: HTMLImageElement) => img.naturalWidth)).toBeGreaterThan(0)
  for (const target of ['.card-cover', '.card-inner p', '.card-meta']) {
    await page.goto('/')
    await card.locator(target).click()
    await expect(page).toHaveURL(`/articles/${token}`)
    await expect(page.locator('.prose')).toContainText('这是公开正文')
  }
  await page.goto('/articles')
  await card.getByRole('link').focus(); await page.keyboard.press('Enter')
  await expect(page).toHaveURL(`/articles/${token}`)
})

test('collection search expands inline, filters locally, and clears on mobile', async ({ page }) => {
  for (const width of [1104, 390]) {
    await page.setViewportSize({ width, height: 828 }); await page.goto('/articles')
    const search = page.getByRole('search', { name: '文章内搜索' })
    const input = search.getByRole('searchbox', { name: '搜索文章' })
    await expect(input).toHaveCount(0)
    await search.getByRole('button', { name: '搜索', exact: true }).click()
    await expect(input).toBeFocused()
    await input.fill(token); await input.press('Enter')
    await expect(page).toHaveURL(`/articles?q=${token}`)
    await expect(page.locator('.collection-grid .content-card')).toHaveCount(1)
    await expect(page.locator('.collection-grid')).toContainText(`阅读验证 ${token}`)
    await input.press('Escape'); await expect(input).toHaveCount(0)
    await expect(page.locator('.collection-search-state')).toContainText(token)
    await page.getByRole('button', { name: '清除搜索' }).click()
    await expect(page).toHaveURL('/articles')
    await search.getByRole('button', { name: '搜索', exact: true }).click()
    await input.fill('不会匹配的搜索词'); await search.getByRole('button', { name: '提交搜索' }).click()
    await expect(page.locator('.collection-grid .content-card')).toHaveCount(0)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBeTruthy()
    await page.getByRole('button', { name: '清除搜索' }).click()
    await page.screenshot({ path: `test-results/collection-inline-search-${width}.png`, animations: 'disabled' })
  }
})

test('links to tags, mixed filters and page recovery', async ({ page }) => {
  await page.goto('/articles?page=bad&categoryId=invalid')
  await expect(page.locator('.collection-grid')).toContainText(token)
  await page.getByLabel('按标签筛选').selectOption({ label: token })
  await expect(page).toHaveURL(/tagId=/)
  await expect(page.locator('.collection-grid .content-card')).toHaveCount(1)
  await page.goto('/articles?page=1000&q=' + token)
  await page.getByRole('button', { name: '返回第一页' }).click()
  await expect(page.locator('.collection-grid')).toContainText(token)
  await page.locator('.content-card a').click()
  await page.locator('.article-end .tag').click()
  await expect(page.locator('.feed-head')).toContainText(token)
  await page.getByRole('link', { name: /清除筛选/ }).click()
  await expect(page.locator('.home-hero')).toBeVisible()
})
