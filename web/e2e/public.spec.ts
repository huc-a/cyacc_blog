import { test, expect, type APIRequestContext } from '@playwright/test'
import { login, mutate } from './helpers'
const token = `browser-${Date.now()}`
let article: any, tutorial: any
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
  tutorial = await mutate(request, 'POST', '/api/admin/contents', { type: 'tutorial', slug: `${token}-tutorial`, title: `教程验证 ${token}`, summary: '完整章节流程', bodyMarkdown: '# 教程介绍', lockVersion: 0, details: { chapters: [{ chapterKey: crypto.randomUUID(), slug: 'start', title: '从这里开始', bodyMarkdown: '# 第一步\n\n章节一正文' }, { chapterKey: crypto.randomUUID(), slug: 'next', title: '继续探索', bodyMarkdown: '# 第二步\n\n章节二正文' }] } })
  tutorial = await mutate(request, 'POST', `/api/admin/contents/${tutorial.id}/publish`, { lockVersion: tutorial.lockVersion })
})
test.afterAll(async () => {
  if (!fixtureRequest) return
  try { for (const item of [article, tutorial]) if (item) { const current = await (await fixtureRequest.get(`/api/admin/contents/${item.id}`)).json(); await mutate(fixtureRequest, 'POST', `/api/admin/contents/${item.id}/trash`, { lockVersion: current.lockVersion }) } }
  finally { await fixtureRequest.dispose() }
})
test('home, search, SSR reading and safe Markdown work with real content', async ({ page, request }) => {
  const errors: string[] = []; page.on('pageerror', e => errors.push(e.message))
  const ssr = await request.get(`/articles/${token}`); expect(ssr.status()).toBe(200); expect(await ssr.text()).toContain(`阅读验证 ${token}`)
  const site = await (await request.get('/api/public/site')).json()
  await page.goto('/'); await expect(page.getByRole('heading', { level: 1 })).toHaveText(site.headline)
  const carousel = page.locator('.home-carousel')
  if (await carousel.count()) {
    await expect(carousel.locator('.carousel-slide[aria-hidden="true"]')).toHaveAttribute('inert', '')
    const playback = carousel.getByRole('button', { name: '暂停自动播放' })
    await playback.click(); await expect(carousel.getByRole('button', { name: '继续自动播放' })).toBeVisible()
    await carousel.getByRole('button', { name: '继续自动播放' }).click()
  }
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
test('tutorial chapters, missing content, and mobile navigation', async ({ page }) => {
  await page.goto(`/tutorials/${token}-tutorial`)
  await page.getByRole('link', { name: /01 从这里开始/ }).click(); await expect(page.locator('.prose').first()).toContainText('章节一正文')
  await page.getByRole('link', { name: '下一章 →' }).click(); await expect(page.locator('.prose').first()).toContainText('章节二正文')
  await expect(page.getByRole('navigation', { name: '同栏目阅读导航' })).toHaveCount(0)
  await page.getByRole('link', { name: '← 上一章' }).click(); await expect(page.locator('.prose').first()).toContainText('章节一正文')
  await expect(page.getByRole('link', { name: '← 上一章' })).toHaveCount(0)
  const missing = await page.goto('/articles/no-such-public-page'); expect(missing?.status()).toBe(404)
  await expect(page.getByRole('heading', { level: 1 })).toContainText('这一页')
  await page.setViewportSize({ width: 390, height: 844 }); await page.goto('/')
  await page.getByRole('button', { name: '打开导航' }).click(); await page.getByRole('navigation', { name: '移动导航' }).getByRole('link', { name: '文章', exact: true }).click()
  await expect(page).toHaveURL('/articles')
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBeTruthy()
  await page.screenshot({ path: 'test-results/mobile-collection.png', fullPage: true })
})

test('whole cards open details from cover, summary, footer and keyboard', async ({ page }) => {
  await page.setViewportSize({ width: 1104, height: 828 })
  const card = page.locator('.content-card').filter({ has: page.getByRole('heading', { name: `阅读验证 ${token}`, exact: true }) })
  await page.goto('/')
  await expect(card.locator('a')).toHaveCount(1)
  await expect(card.locator('.card-meta')).toHaveCSS('background-color', 'rgb(248, 245, 233)')
  await expect(card.locator('.card-meta')).toContainText('文章')
  await expect(card.locator('.card-meta .card-tag')).toHaveText(`#${token}`)
  const cover = await card.locator('.card-cover').boundingBox(), copy = await card.locator('.card-inner').boundingBox()
  expect(cover!.y).toBeLessThan(copy!.y)
  expect(cover!.y + cover!.height).toBeGreaterThanOrEqual(copy!.y + copy!.height - 1)
  for (const target of ['.card-visual', '.card-inner p', '.card-meta']) {
    await page.goto('/')
    // Cover's upper empty area is deliberately clickable too.
    await card.locator(target).click(target === '.card-visual' ? { position: { x: 15, y: 15 } } : {})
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
