import { describe, it, expect } from 'vitest'
import { articleFilters, calendarDate, pageNumber, positiveId } from '../app/utils/filters'

describe('public article filters', () => {
  it('respects the API offset bound at every page size', () => {
    for (const size of [6, 9, 10]) {
      const last = Math.floor(10000 / size) + 1
      expect(pageNumber(String(last), size)).toBe(last)
      expect(pageNumber(String(last + 1), size)).toBe(1)
    }
  })
  it('does not forward invalid or ambiguous query values', () => {
    for (const value of ['0', '-1', 'Infinity', '0x10', '1e3', '1.2', ['1', '2'], '9007199254740992']) {
      expect(positiveId(value)).toBeUndefined()
      expect(pageNumber(value, 6)).toBe(1)
    }
    const query = articleFilters({ categoryId: '4', tagId: '7', q: '  搜索  ', page: '2' }, 9)
    expect(query).toMatchObject({ categoryId: 4, tagId: 7, q: '搜索', page: 2, size: 9 })
    expect(articleFilters({ q: '字'.repeat(250) }, 9).q).toHaveLength(200)
  })
  it('rejects invalid days without rolling over into another month', () => {
    expect(calendarDate('2024-02-29')).toBe('2024-02-29')
    expect(calendarDate('2025-02-29')).toBeUndefined()
    expect(calendarDate('2024-13-01')).toBeUndefined()
  })
})
