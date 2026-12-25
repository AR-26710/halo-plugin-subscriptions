<script setup lang="ts">
import type { Account, Provider, Subscription, SubscriptionSpec } from '@/api/generated'
import AccountAvatar from '@/components/account/AccountAvatar.vue'
import IconField from '@/components/shared/IconField.vue'
import PlatformIcon from '@/components/shared/PlatformIcon.vue'
import { toNameReferenceOptions } from '@/domain/references'
import type { SubscriptionReferences } from '@/domain/references'
import { t } from '@/locales'
import { Toast, VAlert, VButton } from '@halo-dev/components'
import { computed, ref } from 'vue'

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
  (event: 'submit', data: SubscriptionSpec): void
  (event: 'retry-references'): void
}>()

const data = ref<SubscriptionSpec>({
  provider: props.subscription?.spec.provider,
  providerId: props.subscription?.spec.providerId ?? props.currentProvider?.metadata.name,
  accountId: props.subscription?.spec.accountId ?? props.currentAccount?.metadata.name,
  planId: props.subscription?.spec.planId,
  iconImage: props.subscription?.spec.iconImage ?? '',
})

// Account 选项（基于 metadata.name）
const accountOptions = computed(() => [
  { label: t('common.not_set'), value: '' },
  ...toNameReferenceOptions(
    props.references.accounts.filter(
      (a) => !props.currentProvider || a.spec.providerId === props.currentProvider.metadata.name,
    ),
    data.value.accountId,
    (item) =>
      item.spec.name + (item.spec.accountIdentifier ? ` (${item.spec.accountIdentifier})` : ''),
  ),
])

/** 套餐模板在新增订阅时选择，保存后锁定，不允许再修改。 */
const planLocked = computed(() => Boolean(props.subscription?.spec.planId))

/** 当前订阅所属供应商，用于只展示该供应商下的套餐模板。 */
const effectiveProviderId = computed(() => {
  if (props.currentAccount) return props.currentAccount.spec.providerId
  if (props.currentProvider) return props.currentProvider.metadata.name
  if (props.subscription?.spec.providerId) return props.subscription.spec.providerId
  return props.references.accounts.find((item) => item.metadata.name === data.value.accountId)?.spec
    .providerId
})

/** 当前供应商下的全部套餐模板。 */
const scopedPlans = computed(() => {
  const providerId = effectiveProviderId.value
  return providerId
    ? props.references.plans.filter((plan) => plan.spec.providerId === providerId)
    : props.references.plans
})

/** 可选套餐模板：排除本账户下其他订阅已使用的模板；编辑时保留当前套餐。 */
const availablePlans = computed(() => {
  const used = new Set(props.usedPlanIds)
  return scopedPlans.value.filter(
    (plan) => !used.has(plan.metadata.name) || plan.metadata.name === data.value.planId,
  )
})

const planOptions = computed(() => [
  { label: t('subscription.form.plan_placeholder'), value: '' },
  ...toNameReferenceOptions(availablePlans.value, data.value.planId, (item) => item.spec.name),
])

const planHelp = computed(() => {
  if (planLocked.value) return t('subscription.form.plan_help')
  if (scopedPlans.value.length === 0) return t('subscription.form.plan_empty')
  if (availablePlans.value.length === 0) {
    return t('subscription.form.plan_all_used')
  }
  return t('subscription.form.plan_hidden_help')
})

// eslint-disable-next-line @typescript-eslint/no-explicit-any
const form = ref<any>()

function submit() {
  form.value?.node?.submit()
}

function handleSubmit() {
  const candidate: SubscriptionSpec = {
    ...data.value,
    iconImage: data.value.iconImage?.trim() || undefined,
  }
  if (!candidate.planId) {
    Toast.error(t('subscription.form.plan_placeholder'))
    return
  }
  emit('submit', candidate)
}

defineExpose({ submit })
</script>

<template>
  <FormKit
    id="subscription-form"
    ref="form"
    type="form"
    :config="{ validationVisibility: 'submit' }"
    @submit="handleSubmit"
  >
    <div v-if="referencesLoading || referencesError" class="reference-alert mb-3">
      <VAlert
        v-if="referencesLoading"
        color="info"
        :title="t('subscription.form.settings_loading')"
        :closable="false"
      />
      <VAlert
        v-else
        color="danger"
        :title="t('subscription.error.settings_load_failed')"
        :description="referencesError"
        :closable="false"
      >
        <template #actions>
          <VButton size="sm" @click="emit('retry-references')">{{ t('common.actions.retry') }}</VButton>
        </template>
      </VAlert>
    </div>

    <section class="form-section">
      <h3>{{ t('account.detail.basic_info') }}</h3>
      <IconField
        :image-value="data.iconImage || ''"
        :label="t('subscription.fields.icon')"
        @update:image-value="data.iconImage = $event"
      />
      <FormKit
        v-model="data.planId"
        type="select"
        name="planId"
        :label="t('plan.noun')"
        :options="planOptions"
        :disabled="planLocked"
        validation="required"
        :validation-messages="{ required: t('subscription.form.plan_placeholder') }"
        :help="planHelp"
      />
      <div v-if="currentProvider" class="current-provider flex items-center gap-3 mb-4 p-3">
        <PlatformIcon :image="currentProvider.spec.iconImage" :size="36" />
        <div class="current-provider__content flex flex-col gap-0.5 min-w-0">
          <span class="current-provider__label">{{ t('subscription.fields.provider_name') }}</span>
          <strong>{{ currentProvider.spec.displayName }}</strong>
        </div>
      </div>
      <div v-if="currentAccount" class="current-account flex items-center gap-3 mb-4 p-3">
        <AccountAvatar :image="currentAccount.spec.avatarImage" :size="36" />
        <div class="current-account__content flex flex-col gap-0.5 min-w-0">
          <span class="current-account__label">{{ t('subscription.fields.account') }}</span>
          <strong>{{ currentAccount.spec.name }}</strong>
        </div>
      </div>
      <FormKit
        v-if="!currentAccount"
        type="select"
        name="accountId"
        v-model="data.accountId"
        :label="t('subscription.fields.linked_account')"
        :options="accountOptions"
        :disabled="accountOptions.length <= 1"
        :help="
          accountOptions.length <= 1
            ? t('subscription.form.account_empty')
            : t('subscription.form.account_help')
        "
      />
    </section>
  </FormKit>
</template>

<style scoped>
.form-section {
  padding: 0.875rem 0;
  border-top: 1px solid var(--ui-color-border);
}

.form-section:first-of-type {
  padding-top: 0;
  border-top: 0;
}

.form-section h3 {
  margin: 0 0 0.75rem;
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
  font-weight: 600;
}

/* mb-3 已迁移至模板 */
.reference-alert {
}

/* flex items-center gap-3 mb-4 p-3 已迁移至模板 */
.current-provider {
  border: 1px solid var(--ui-color-border);
  border-radius: var(--ui-radius-md);
  background-color: var(--ui-color-surface-hover-subtle);
}

/* flex flex-col gap-0.5 min-w-0 已迁移至模板 */
.current-provider__content {
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
}

.current-provider__label {
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

/* flex items-center gap-3 mb-4 p-3 已迁移至模板 */
.current-account {
  border: 1px solid var(--ui-color-border);
  border-radius: var(--ui-radius-md);
  background-color: var(--ui-color-surface-hover-subtle);
}

.current-account__avatar {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  width: 2.25rem;
  height: 2.25rem;
  border-radius: var(--ui-radius-3xl);
  background: var(--ui-color-primary);
  color: var(--ui-color-primary-foreground);
  font-size: 0.875rem;
  font-weight: 600;
}

/* flex flex-col gap-0.5 min-w-0 已迁移至模板 */
.current-account__content {
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
}

.current-account__label {
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}
</style>
