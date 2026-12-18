<script setup lang="ts">
import { accountApiClient, providerApiClient, subscriptionApiClient } from '@/api'
import type { Provider } from '@/api/generated'
import ProviderDetail from '@/components/source/ProviderDetail.vue'
import ProviderEditingModal from '@/components/source/ProviderEditingModal.vue'
import ProviderList from '@/components/source/ProviderList.vue'
import { useSubscriptionReferences } from '@/composables/use-subscription-references'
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
    Toast.error('供应商引用检查失败，未执行删除，请稍后重试。')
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
      `供应商「${provider.spec.displayName}」下仍有 ${accountCount} 个平台账户、${referenceCount} 条订阅，无法删除。请先清理该来源下的账户与订阅。`,
    )
    return
  }

  Dialog.warning({
    title: '确认删除供应商？',
    description: `即将删除「${provider.spec.displayName}」，此操作不可恢复，且不会级联删除订阅。`,
    confirmType: 'danger',
    onConfirm: async () => {
      deletingName.value = providerName
      try {
        await providerApiClient.deleteProvider({ name: providerName })
        Toast.success('供应商已删除')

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
        Toast.error('供应商删除失败，请稍后重试。')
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
        title="来源配置加载失败"
        :message="referencesError"
      >
        <template #actions>
          <VButton @click="reloadReferences">重试</VButton>
        </template>
      </VEmpty>

      <VEmpty
        v-else-if="initialized && providers.length === 0"
        title="暂无供应商"
        message="请先新增供应商，再在供应商下创建平台账户与订阅。"
      >
        <template #actions>
          <VButton color="neutral" variant="solid" @click="openCreate">新增供应商</VButton>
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
