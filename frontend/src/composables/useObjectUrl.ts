import { onScopeDispose, ref } from 'vue'

export function useObjectUrl() {
  const url = ref('')
  const loading = ref(false)
  let revision = 0
  let active = true

  function clear() {
    revision++
    if (url.value) URL.revokeObjectURL(url.value)
    url.value = ''
    loading.value = false
  }

  async function load(fetchBlob: () => Promise<Blob>) {
    if (!active) return
    clear()
    const request = revision
    loading.value = true
    try {
      const blob = await fetchBlob()
      if (request === revision) url.value = URL.createObjectURL(blob)
    } catch (error) {
      if (request === revision) throw error
    } finally {
      if (request === revision) loading.value = false
    }
  }

  onScopeDispose(() => { active = false; clear() })
  return { url, loading, load, clear }
}
