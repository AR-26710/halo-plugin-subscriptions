<script setup lang="ts">
import { accountApiClient, providerApiClient, subscriptionApiClient } from '@/api'
import type { Provider } from '@/api/generated'
import ProviderDetail from '@/components/source/ProviderDetail.vue'
import ProviderEditingModal from '@/components/source/ProviderEditingModal.vue'
import ProviderList from '@/components/source/ProviderList.vue'
import { useSubscriptionReferences } from '@/composables/use-subscription-references'
import { t } from '@/locales'
import { Dialog, Toast, VButton, VEmpty, VLoading } from '@halo-dev/components'
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()
const {
  references,
  loading: referencesLoading,
  error: referencesError,
  loadReferences,
} = useSubscriptionReferences()

const initialized = ref(false)
const providerModalVisible = ref(false)
const editingProvider = ref<Provider>()
const deletingName = ref('')
let disposed = false
let refreshPromise: Promise<void> | null = null
let refreshAgain = false

const providers = computed(() => references.value.providers)
const selectedProviderName = computed(() =>
  typeof route.query.provider === 'string' ? route.query.provider : '',
)
const currentProvider = computed(() =>
  providers.value.find((provider) => provider.metadata.name === selectedProviderName.value),
)

function selectProvider(name: string, replace = false) {
  if (!name || route.query.provider === name) return
  const query = { ...route.query, provider: name }
  if (replace) {
    void router.replace({ query })
  } else {
    void router.push({ query })
  }
}

function clearProviderQuery() {
  if (route.query.provider === undefined) return
  const query = { ...route.query }
  delete query.provider
  void router.replace({ query })
}

function syncSelection() {
  if (!initialized.value || referencesLoading.value || referencesError.value) return
  if (providers.value.length === 0) {
    clearProviderQuery()
    return
  }
  const firstProvider = providers.value[0]
  if (!firstProvider) return
  if (!providers.value.some((provider) => provider.metadata.name === selectedProviderName.value)) {
    selectProvider(firstProvider.metadata.name, true)
  }
}

function reloadReferences(): Promise<void> {
  refreshAgain = true
  if (!refreshPromise) {
    refreshPromise = (async () => {
      try {
        do {
          refreshAgain = false
          await loadReferences()
        } while (refreshAgain && !disposed)
        if (!disposed) {
          initialized.value = true
          syncSelection()
        }
      } finally {
        refreshPromise = null
      }
    })()
  }
  return refreshPromise
}

function openCreate() {
  editingProvider.value = undefined
  providerModalVisible.value = true
}

function openEdit(provider: Provider) {
  editingProvider.value = provider
  providerModalVisible.value = true
}

function closeProviderModal() {
  providerModalVisible.value = false
  editingProvider.value = undefined
}

async function handleProviderSaved(provider: Provider, created: boolean) {
  await reloadReferences()
  if (!disposed && created) {
    selectProvider(provider.metadata.name, true)
  }
}

async function handleDelete(provider: Provider) {
  const providerName = provider.metadata.name
  if (deletingName.value) return

  deletingName.value = providerName
  let referenceCount = 0
  let accountCount = 0
  try {
    const [subscriptionResult, accountResult] = await Promise.all([
      subscriptionApiClient.listSubscription({
        page: 1,
        size: 1,
        fieldSelector: [`spec.providerId=${providerName}`],
      }),
      accountApiClient.listAccount({
        page: 1,
        size: 1,
        fieldSelector: [`spec.providerId=${providerName}`],
      }),
    ])
    referenceCount = Math.max(
      subscriptionResult.data.total || 0,
      subscriptionResult.data.items?.length || 0,
    )
    accountCount = Math.max(accountResult.data.total || 0, accountResult.data.items?.length || 0)
  } catch {
    Toast.error(t('provider.error.reference_check_failed'))
    deletingName.value = ''
    return
  }

  if (disposed || selectedProviderName.value !== providerName) {
    deletingName.value = ''
    return
  }
  deletingName.value = ''

  if (referenceCount > 0 || accountCount > 0) {
    Toast.error(
      t(
        'provider.error.delete_blocked',
        {
          name: provider.spec.displayName,
          accounts: accountCount,
          subscriptions: referenceCount,
        },
      ),
    )
    return
  }

  Dialog.warning({
    title: t('provider.confirm.delete'),
    description: t('provider.confirm.delete_message', {
      name: provider.spec.displayName,
    }),
    confirmType: 'danger',
    onConfirm: async () => {
      deletingName.value = providerName
      try {
        await providerApiClient.deleteProvider({ name: providerName })
        Toast.success(t('provider.toast.deleted'))

        if (!disposed && selectedProviderName.value === providerName) {
          const index = providers.value.findIndex((item) => item.metadata.name === providerName)
          const remaining = providers.value.filter((item) => item.metadata.name !== providerName)
          const next = remaining[Math.min(Math.max(index, 0), remaining.length - 1)]
          if (next) {
            selectProvider(next.metadata.name, true)
          } else {
            clearProviderQuery()
          }
        }
        await reloadReferences()
      } catch {
        Toast.error(t('provider.error.delete_failed'))
      } finally {
        if (!disposed) deletingName.value = ''
      }
    },
  })
}

watch([initialized, selectedProviderName, providers], syncSelection)

onMounted(() => {
  void reloadReferences()
})

onBeforeUnmount(() => {
  disposed = true
})
</script>

<template>
  <div class="sources-page grid gap-3 p-2">
    <ProviderList
      class="sources-sidebar min-w-0"
      :providers="providers"
      :selected-name="selectedProviderName"
      :loading="!initialized || (referencesLoading && providers.length === 0)"
      :error="referencesError"
      @select="selectProvider"
      @create="openCreate"
      @retry="reloadReferences"
    />

    <main class="sources-content flex flex-col gap-3 min-w-0">
      <VLoading v-if="referencesLoading && providers.length === 0" />

      <VEmpty
        v-else-if="referencesError && !currentProvider"
        :title="t('provider.error.sources_load_failed')"
        :message="referencesError"
      >
        <template #actions>
          <VButton @click="reloadReferences">{{ t('common.actions.retry') }}</VButton>
        </template>
      </VEmpty>

      <VEmpty
        v-else-if="initialized && providers.length === 0"
        :title="t('provider.empty.title')"
        :message="t('provider.empty.sources_description')"
      >
        <template #actions>
          <VButton color="neutral" variant="solid" @click="openCreate">
            {{ t('provider.action.create') }}
          </VButton>
        </template>
      </VEmpty>

      <ProviderDetail
        v-else-if="currentProvider"
        :provider="currentProvider"
        :deleting="deletingName === currentProvider.metadata.name"
        :accounts="references.accounts"
        :loading="referencesLoading"
        :error="referencesError"
        @edit="openEdit"
        @delete="handleDelete"
        @reload-references="reloadReferences"
        @retry-references="reloadReferences"
      />

      <VLoading v-else />
    </main>
  </div>

  <ProviderEditingModal
    v-if="providerModalVisible"
    :key="editingProvider?.metadata.name || 'new'"
    :provider="editingProvider"
    @saved="handleProviderSaved"
    @close="closeProviderModal"
  />
</template>

<style scoped>
/* grid gap-3 p-2 已迁移至模板 */
.sources-page {
  grid-template-columns: minmax(0, 1fr);
}

/* min-w-0 已迁移至模板 */
.sources-sidebar {
}

/* flex flex-col gap-3 min-w-0 已迁移至模板 */
.sources-content {
}

@media (min-width: 64rem) {
  .sources-page {
    grid-template-columns: 18rem minmax(0, 1fr);
    align-items: stretch;
    min-height: calc(100vh - 9rem);
  }

  .sources-sidebar {
    max-height: calc(100vh - 9rem);
  }
}
</style>
