import { onScopeDispose, reactive, shallowRef, ref, watch } from 'vue'

type Page = { page: number; pageSize: number }

export function usePagedList<T>(fetchPage: (page: Page) => Promise<{ list: T[]; total: number }>, initial: Partial<Page> = {}) {
  const list = shallowRef<T[]>([])
  const loading = ref(false)
  const pagination = reactive({ page: 1, pageSize: 20, total: 0, ...initial })
  let revision = 0

  async function loadList() {
    const request = ++revision
    loading.value = true
    try {
      const result = await fetchPage({ page: pagination.page, pageSize: pagination.pageSize })
      if (request !== revision) return
      list.value = result.list
      pagination.total = result.total
    } catch {
      // The API client presents request errors.
    } finally {
      if (request === revision) loading.value = false
    }
  }

  function resetPage() {
    if (pagination.page === 1) void loadList()
    else pagination.page = 1
  }

  watch(() => pagination.pageSize, () => { pagination.page = 1 }, { flush: 'sync' })
  watch(() => [pagination.page, pagination.pageSize], loadList)
  onScopeDispose(() => { revision++ })
  return { list, loading, pagination, loadList, resetPage }
}
