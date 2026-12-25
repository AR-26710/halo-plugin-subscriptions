<script setup lang="ts">
import { subscriptionApiClient } from '@/api'
import type { Account, Provider, Subscription, SubscriptionSpec } from '@/api/generated'
import EditingModal from '@/components/shared/EditingModal.vue'
import type { SubscriptionReferences } from '@/domain/references'
import { t } from '@/locales'
import { Dialog, Toast } from '@halo-dev/components'
import { computed, ref, useTemplateRef } from 'vue'
import SubscriptionForm from './SubscriptionForm.vue'

const props = withDefaults(
  defineProps<{
    subscription?: Subscription
    currentProvider?: Provider
    currentAccount?: Account
    references: SubscriptionReferences
    referencesLoading?: boolean
    referencesError?: string
    /** 本账户下其他订阅已使用的套餐模板，创建时不再出现在选项中。 */
    usedPlanIds?: string[]
  }>(),
  { referencesLoading: false, referencesError: '', usedPlanIds: () => [] },
)

const emit = defineEmits<{
  (event: 'saved'): void
  (event: 'close'): void
  (event: 'retry-references'): void
}>()

const modal = useTemplateRef<InstanceType<typeof EditingModal> | null>('modal')
const form = useTemplateRef<{ submit: () => void } | null>('form')
const saving = ref(false)

const isEditing = computed(() => Boolean(props.subscription))
const title = computed(() => (isEditing.value ? t('subscription.action.edit') : t('subscription.action.create')))
const planName = computed(() => {
  const subscription = props.subscription
  if (!subscription) return ''
  return (
    props.references.plans.find((plan) => plan.metadata.name === subscription.spec.planId)?.spec
      .name ??
    subscription.spec.planId ??
    subscription.metadata.name
  )
})

async function handleSubmit(data: SubscriptionSpec) {
  if (saving.value) return
  const account = props.currentAccount
  const provider = account
    ? props.references.providers.find((item) => item.metadata.name === account.spec.providerId)
    : props.currentProvider
  const spec: SubscriptionSpec = {
    ...data,
    // 套餐模板只在新增订阅时选择，编辑时始终保留原值。
    planId: props.subscription?.spec.planId ?? data.planId,
    autoCreated: props.subscription?.spec.autoCreated,
    priority: props.subscription?.spec.priority,
    ...(account
      ? {
          accountId: account.metadata.name,
          providerId: account.spec.providerId,
          provider: provider?.spec.displayName ?? data.provider,
        }
      : provider
        ? {
            providerId: provider.metadata.name,
            provider: provider.spec.displayName,
          }
        : {}),
  }
  saving.value = true
  try {
    if (props.subscription) {
      await subscriptionApiClient.updateSubscription({
        name: props.subscription.metadata.name,
        subscription: {
          ...props.subscription,
          spec,
        },
      })
      Toast.success(t('subscription.toast.updated'))
    } else {
      await subscriptionApiClient.createSubscription({
        subscription: {
          apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
          kind: 'Subscription',
          metadata: {
            generateName: 'subscription-',
            name: '',
          },
          spec,
        },
      })
      Toast.success(t('subscription.toast.created'))
    }
    modal.value?.close()
    emit('saved')
    emit('close')
  } catch {
    Toast.error(isEditing.value ? t('subscription.error.update_failed') : t('subscription.error.create_failed'))
  } finally {
    saving.value = false
  }
}

function handleDelete() {
  const subscription = props.subscription
  if (!subscription) return
  Dialog.warning({
    title: t('subscription.confirm.delete'),
    description: t('common.confirm.delete_irreversible', { name: planName.value }),
    confirmType: 'danger',
    onConfirm: async () => {
      try {
        await subscriptionApiClient.deleteSubscription({
          name: subscription.metadata.name,
        })
        Toast.success(t('subscription.toast.deleted'))
        modal.value?.close()
        emit('saved')
        emit('close')
      } catch {
        Toast.error(t('subscription.error.delete_failed'))
      }
    },
  })
}

function submitForm() {
  form.value?.submit()
}
</script>

<template>
  <EditingModal
    ref="modal"
    :title="title"
    :is-editing="isEditing"
    :saving="saving"
    @submit="submitForm"
    @delete="handleDelete"
    @close="emit('close')"
  >
    <SubscriptionForm
      ref="form"
      :key="
        subscription?.metadata.name ||
        `new-${currentAccount?.metadata.name || currentProvider?.metadata.name || 'global'}`
      "
      :subscription="subscription"
      :current-provider="currentProvider"
      :current-account="currentAccount"
      :references="references"
      :references-loading="referencesLoading"
      :references-error="referencesError"
      :used-plan-ids="usedPlanIds"
      @retry-references="emit('retry-references')"
      @submit="handleSubmit"
    />
  </EditingModal>
</template>
