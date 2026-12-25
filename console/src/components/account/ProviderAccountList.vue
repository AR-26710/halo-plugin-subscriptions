<script setup lang="ts">
import { accountApiClient, subscriptionApiClient } from '@/api'
import { getSubscriptionCounts } from '@/api/console'
import type { Account, Provider } from '@/api/generated'
import { getLocale, t } from '@/locales'
import {
  Dialog,
  IconAddCircle,
  Toast,
  VButton,
  VCard,
  VDropdownItem,
  VEmpty,
  VEntity,
  VEntityContainer,
  VEntityField,
  VLoading,
} from '@halo-dev/components'
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import AccountAvatar from './AccountAvatar.vue'
import AccountEditingModal from './AccountEditingModal.vue'

const props = withDefaults(
  defineProps<{
    provider: Provider
    accounts: Account[]
    loading?: boolean
    error?: string
  }>(),
  { loading: false, error: '' },
)

const emit = defineEmits<{
  (event: 'reload-references'): void
  (event: 'retry-references'): void
}>()

const router = useRouter()
const subscriptionCounts = ref<Map<string, number>>(new Map())
const loadingSubscriptions = ref(false)
const subscriptionsError = ref('')
const modalVisible = ref(false)
const editingAccount = ref<Account>()
const deletingName = ref('')
let latestRequest = 0

const providerAccounts = computed(() =>
  props.accounts
    .filter((account) => account.spec.providerId === props.provider.metadata.name)
    .sort((a, b) => a.spec.name.localeCompare(b.spec.name, getLocale())),
)

async function fetchSubscriptions() {
  const request = ++latestRequest
  loadingSubscriptions.value = true
  subscriptionsError.value = ''
  try {
    const counts = await getSubscriptionCounts(props.provider.metadata.name)
    if (request !== latestRequest) return
    subscriptionCounts.value = new Map(Object.entries(counts))
  } catch {
    if (request === latestRequest) {
      subscriptionCounts.value = new Map()
      subscriptionsError.value = t('account.subscriptions.error.count_load_failed')
    }
  } finally {
    if (request === latestRequest) loadingSubscriptions.value = false
  }
}

function openCreate() {
  editingAccount.value = undefined
  modalVisible.value = true
}

function openEdit(account: Account) {
  editingAccount.value = account
  modalVisible.value = true
}

function closeModal() {
  modalVisible.value = false
  editingAccount.value = undefined
}

function openAccount(account: Account) {
  void router.push({ name: 'SubscriptionPluginAccountDetail', params: { name: account.metadata.name } })
}

async function handleSaved() {
  emit('reload-references')
  await fetchSubscriptions()
}

async function handleDelete(account: Account) {
  if (deletingName.value) return
  deletingName.value = account.metadata.name

  let subscriptionCount = 0
  try {
    const { data } = await subscriptionApiClient.listSubscription({
      page: 1,
      size: 1,
      fieldSelector: [`spec.accountId=${account.metadata.name}`],
    })
    subscriptionCount = Math.max(data.total || 0, data.items?.length || 0)
  } catch {
    Toast.error(t('account.error.reference_check_failed'))
    deletingName.value = ''
    return
  }
  deletingName.value = ''

  if (subscriptionCount > 0) {
    Toast.error(
      t('account.error.delete_blocked', {
        name: account.spec.name,
        count: subscriptionCount,
      }),
    )
    return
  }

  Dialog.warning({
    title: t('account.confirm.delete'),
    description: t('account.confirm.delete_message', { name: account.spec.name }),
    confirmType: 'danger',
    onConfirm: async () => {
      deletingName.value = account.metadata.name
      try {
        await accountApiClient.deleteAccount({ name: account.metadata.name })
        Toast.success(t('account.toast.deleted'))
        emit('reload-references')
        await fetchSubscriptions()
      } catch {
        Toast.error(t('account.error.delete_failed'))
      } finally {
        deletingName.value = ''
      }
    },
  })
}

watch(
  () => props.provider.metadata.name,
  () => {
    subscriptionCounts.value = new Map()
    closeModal()
    void fetchSubscriptions()
  },
  { immediate: true },
)

onBeforeUnmount(() => {
  latestRequest++
})
</script>

<template>
  <VCard :body-class="['account-list-body']">
    <template #header>
      <div class="account-list-header flex flex-wrap items-center justify-between gap-3 w-full">
        <div>
          <h3>{{ t('account.noun') }}</h3>
          <p>
            {{
              t('account.list.description', {
                count: providerAccounts.length,
              })
            }}
          </p>
        </div>
        <VButton size="sm" color="neutral" variant="solid" @click="openCreate">
          <template #icon>
            <IconAddCircle />
          </template>
          {{ t('account.action.add') }}
        </VButton>
      </div>
    </template>

    <VLoading v-if="loading || loadingSubscriptions" />

    <VEmpty v-else-if="error" :title="t('account.error.load_failed')" :message="error">
      <template #actions>
        <VButton @click="emit('retry-references')">{{ t('common.actions.retry') }}</VButton>
      </template>
    </VEmpty>

    <VEmpty
      v-else-if="subscriptionsError"
      :title="t('account.error.subscription_count_load_failed')"
      :message="subscriptionsError"
    >
      <template #actions>
        <VButton @click="fetchSubscriptions">{{ t('common.actions.retry') }}</VButton>
      </template>
    </VEmpty>

    <VEmpty
      v-else-if="providerAccounts.length === 0"
      :title="t('account.empty.title')"
      :message="t('account.empty.description')"
    >
      <template #actions>
        <VButton color="neutral" variant="solid" @click="openCreate">{{ t('account.action.add') }}</VButton>
      </template>
    </VEmpty>

    <VEntityContainer v-else>
      <VEntity v-for="account in providerAccounts" :key="account.metadata.name">
        <template #start>
          <div class="account-start flex items-center gap-3 min-w-0">
            <AccountAvatar :image="account.spec.avatarImage" :size="36" />
            <VEntityField
              :title="account.spec.name"
              max-width="20rem"
              @click="openAccount(account)"
            />
          </div>
        </template>

        <template #end>
          <div class="account-end flex flex-wrap justify-end">
            <VEntityField
              :title="String(subscriptionCounts.get(account.metadata.name) ?? 0)"
              :description="t('account.fields.subscription_count')"
            />
            <VEntityField
              :title="account.spec.defaultCurrency || 'CNY'"
              :description="t('account.fields.default_currency')"
            />
            <VEntityField
              :title="account.spec.defaultPaymentAccount || '—'"
              :description="t('account.fields.default_payment_account')"
            />
            <VEntityField
              :title="account.spec.notes ? t('common.state.provided') : '—'"
              :description="t('common.fields.notes')"
            />
          </div>
        </template>

        <template #dropdownItems>
          <VDropdownItem @click="openAccount(account)">{{ t('account.action.view') }}</VDropdownItem>
          <VDropdownItem @click="openEdit(account)">{{ t('common.actions.edit') }}</VDropdownItem>
          <VDropdownItem
            color="danger"
            :disabled="deletingName === account.metadata.name"
            @click="handleDelete(account)"
          >
            {{ t('common.actions.delete') }}
          </VDropdownItem>
        </template>
      </VEntity>
    </VEntityContainer>
  </VCard>

  <AccountEditingModal
    v-if="modalVisible"
    :key="editingAccount?.metadata.name || `new-${provider.metadata.name}`"
    :account="editingAccount"
    :preselected-provider-id="provider.metadata.name"
    @saved="handleSaved"
    @close="closeModal"
  />
</template>

<style scoped>
:deep(.account-list-body) {
  padding: 0;
}

.account-list-header {
  /* display: flex flex-wrap align-items justify-content gap width 已迁移至模板 flex flex-wrap items-center justify-between gap-3 w-full */
  padding: 0.75rem 1rem;
}

.account-list-header h3 {
  margin: 0;
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
  font-weight: 600;
}

.account-list-header p {
  margin: 0.25rem 0 0;
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.account-start {
  /* display: flex align-items gap min-width 已迁移至模板 flex items-center gap-3 min-w-0 */
}

.account-end {
  /* display: flex flex-wrap justify-content 已迁移至模板 flex flex-wrap justify-end */
  gap: 0.5rem 1rem;
}
</style>
