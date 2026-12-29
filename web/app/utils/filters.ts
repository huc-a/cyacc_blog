// Keep query strings shareable and within the server's pagination limits.
export function one(value: unknown) {
  return typeof value === 'string' ? value.trim() : ''
}
export function positiveId(value: unknown) {
  const raw = one(value)
  return /^[1-9]\d*$/.test(raw) && Number.isSafeInteger(Number(raw)) ? Number(raw) : undefined
}
export function pageNumber(value: unknown, size: number) {
  const page = positiveId(value) || 1
  return (page - 1) * size <= 10000 ? page : 1
}
export function calendarDate(value: unknown) {
  const raw = one(value)
  if (!/^[1-9]\d{3}-\d{2}-\d{2}$/.test(raw)) return
  const date = new Date(raw)
  if (!Number.isNaN(date.valueOf()) && date.toISOString().startsWith(raw)) return raw
}
export function articleFilters(query: Record<string, unknown>, size: number) {
  return {
    q: one(query.q).slice(0, 200) || undefined,
    page: pageNumber(query.page, size), size,
    tagId: positiveId(query.tagId), categoryId: positiveId(query.categoryId),
    date: calendarDate(query.date)
  }
}
