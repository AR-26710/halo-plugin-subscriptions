<script setup lang="ts">
import { accountApiClient, subscriptionApiClient } from '@/api'
import type { Account } from '@/api/generated'
import AccountDetail from '@/components/account/AccountDetail.vue'
import AccountEditingModal from '@/components/account/AccountEditingModal.vue'
import AccountSubscriptionList from '@/components/account/AccountSubscriptionList.vue'
import { useSubscriptionReferences } from '@/composables/use-subscription-references'
import { t } from '@/locales'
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
    Toast.error(t('account.error.subscription_reference_check_failed'))
    deleting.value = false
    return
  }
  deleting.value = false

  if (subscriptionCount > 0) {
    Toast.error(
      t('account.error.delete_blocked', {
        name: target.spec.name,
        count: subscriptionCount,
      }),
    )
    return
  }

  Dialog.warning({
    title: t('account.confirm.delete'),
    description: t('account.confirm.delete_message', { name: target.spec.name }),
    confirmType: 'danger',
    onConfirm: async () => {
      deleting.value = true
      try {
        await accountApiClient.deleteAccount({ name: target.metadata.name })
        Toast.success(t('account.toast.deleted'))
        if (!disposed) goBack()
      } catch {
        Toast.error(t('account.error.delete_failed'))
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
  <div class="account-detail-page flex flex-col gap-3 p-2">
    <VPageHeader>
      <template #actions>
        <VButton size="sm" color="neutral" variant="solid" @click="goBack">{{ t('account.detail.back_to_sources') }}</VButton>
      </template>
    </VPageHeader>

    <VLoading v-if="referencesLoading && !initialized" />

    <VAlert v-else-if="referencesError && !account" color="danger" :title="t('account.error.load_failed')">
      <template #actions>
        <VButton size="sm" @click="reloadReferences">{{ t('common.actions.retry') }}</VButton>
      </template>
    </VAlert>

    <VEmpty
      v-else-if="initialized && !account"
      :title="t('account.error.not_found')"
      :message="t('account.error.not_found_message')"
    >
      <template #actions>
        <VButton @click="goBack">{{ t('account.detail.back_to_sources') }}</VButton>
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
/* 布局已迁移至模板 Tailwind utilities: flex flex-col gap-3 p-2 */
</style>
