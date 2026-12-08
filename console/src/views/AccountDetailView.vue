<script setup lang="ts">
import { accountApiClient, subscriptionApiClient } from '@/api'
import type { Account } from '@/api/generated'
import AccountDetail from '@/components/account/AccountDetail.vue'
import AccountEditingModal from '@/components/account/AccountEditingModal.vue'
import AccountSubscriptionList from '@/components/account/AccountSubscriptionList.vue'
import { useSubscriptionReferences } from '@/composables/use-subscription-references'
import { Dialog, Toast, VAlert, VButton, VEmpty, VLoading, VPageHeader } from '@halo-dev/components'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()
const {
  references,
  names,
  loading: referencesLoading,
  error: referencesError,
  loadReferences,
} = useSubscriptionReferences()

const accountName = computed(() => String(route.params.name ?? ''))
const account = computed<Account | undefined>(() =>
  references.value.accounts.find((item) => item.metadata.name === accountName.value),
)
const provider = computed(() =>
  references.value.providers.find((item) => item.metadata.name === account.value?.spec.providerId),
)

const initialized = ref(false)
const deleting = ref(false)
const modalVisible = ref(false)
let disposed = false

const backTarget = computed(() => {
  const providerId = account.value?.spec.providerId
  return {
    name: 'SubscriptionPluginSources',
    query: providerId ? { provider: providerId } : {},
  }
})

async function reloadReferences() {
  await loadReferences()
  if (!disposed) initialized.value = true
}

function goBack() {
  void router.push(backTarget.value)
}

function openEdit() {
  if (account.value) modalVisible.value = true
}

function closeModal() {
  modalVisible.value = false
}

async function handleSaved() {
  await reloadReferences()
}

async function handleDelete(target: Account) {
  if (deleting.value) return
  deleting.value = true

  let subscriptionCount = 0
  try {
    const { data } = await subscriptionApiClient.listSubscription({
      page: 1,
      size: 1,
      fieldSelector: [`spec.accountId=${target.metadata.name}`],
    })
    subscriptionCount = Math.max(data.total || 0, data.items?.length || 0)
  } catch {
    Toast.error('订阅引用检查失败，未执行删除，请稍后重试。')
    deleting.value = false
    return
  }
  deleting.value = false

  if (subscriptionCount > 0) {
    Toast.error(
      `账户「${target.spec.name}」下仍有 ${subscriptionCount} 条订阅，无法删除。请先移除或迁移这些订阅。`,
    )
    return
  }

  Dialog.warning({
    title: '确认删除平台账户？',
    description: `即将删除「${target.spec.name}」，此操作不可恢复。`,
    confirmType: 'danger',
    onConfirm: async () => {
      deleting.value = true
      try {
        await accountApiClient.deleteAccount({ name: target.metadata.name })
        Toast.success('账户已删除')
        if (!disposed) goBack()
      } catch {
        Toast.error('账户删除失败，请稍后重试。')
      } finally {
        if (!disposed) deleting.value = false
      }
    },
  })
}

onMounted(() => {
  void reloadReferences()
})

onBeforeUnmount(() => {
  disposed = true
})
</script>

<template>
  <div class="account-detail-page">
    <VPageHeader>
      <template #actions>
        <VButton size="sm" type="secondary" @click="goBack">返回来源配置</VButton>
      </template>
    </VPageHeader>

    <VLoading v-if="referencesLoading && !initialized" />

    <VAlert v-else-if="referencesError && !account" type="error" title="账户加载失败">
      <template #actions>
        <VButton size="sm" @click="reloadReferences">重试</VButton>
      </template>
    </VAlert>

    <VEmpty
      v-else-if="initialized && !account"
      title="账户不存在"
      message="该平台账户可能已被删除。"
    >
      <template #actions>
        <VButton @click="goBack">返回来源配置</VButton>
      </template>
    </VEmpty>

    <template v-else-if="account">
      <AccountDetail
        :account="account"
        :providers="references.providers"
        :deleting="deleting"
        @edit="openEdit"
        @delete="handleDelete"
      />

      <AccountSubscriptionList
        :account="account"
        :provider="provider"
        :references="references"
        :names="names"
        :references-loading="referencesLoading"
        :references-error="referencesError"
        @reload-references="reloadReferences"
        @retry-references="reloadReferences"
      />
    </template>

    <VLoading v-else />
  </div>

  <AccountEditingModal
    v-if="modalVisible && account"
    :key="account.metadata.name"
    :account="account"
    @saved="handleSaved"
    @close="closeModal"
  />
</template>

<style scoped>
.account-detail-page {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  padding: 0.5rem;
}
</style>
