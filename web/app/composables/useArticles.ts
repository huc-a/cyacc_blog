import type { Category, Content, Page, Taxon } from '~/types'

export const useCategories = () =>
  useFetch<{ tags: Taxon[]; categories: Category[] }>('/api/public/taxonomy')

export function useArticles(key: string, size: number) {
  const route = useRoute()
  const query = computed(() => articleFilters(route.query, size))
  const results = useFetch<Page<Content>>('/api/public/contents', { key, query })
  function filter(key: string, value?: number | string) {
    const next = { ...route.query, page: undefined, [key]: value || undefined }
    return navigateTo({ path: route.path, query: next })
  }
  return { results, query, filter }
}
