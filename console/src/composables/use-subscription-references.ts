import { fetchReferences } from '@/api/console'
import { createReferenceNameMaps, emptySubscriptionReferences } from '@/domain/references'
import type { SubscriptionReferences } from '@/domain/references'
import { t } from '@/locales'
import { computed, ref } from 'vue'

export function useSubscriptionReferences() {
  const references = ref<SubscriptionReferences>(emptySubscriptionReferences())
  const loading = ref(false)
  const error = ref('')
  const names = computed(() => createReferenceNameMaps(references.value))
  let latestRequest = 0

  async function loadReferences() {
    const request = ++latestRequest
    loading.value = true
    error.value = ''
    try {
      const payload = await fetchReferences()
      const nextReferences: SubscriptionReferences = {
        providers: payload.providers ?? [],
        accounts: payload.accounts ?? [],
        plans: payload.plans ?? [],
        categories: payload.categories ?? [],
        models: payload.models ?? [],
        benefitTypes: payload.benefitTypes ?? [],
        paymentMethods: payload.paymentMethods ?? [],
        tags: payload.tags ?? [],
      }
      if (request === latestRequest) {
        references.value = nextReferences
      }
    } catch {
      if (request === latestRequest) {
        error.value = t('settings.error.load_failed')
      }
    } finally {
      if (request === latestRequest) {
        loading.value = false
      }
    }
  }

  return { references, names, loading, error, loadReferences }
}
