<script setup lang="ts">
import type { Account, Provider, Subscription, SubscriptionSpec } from '@/api/generated'
import AccountAvatar from '@/components/account/AccountAvatar.vue'
import IconField from '@/components/shared/IconField.vue'
import PlatformIcon from '@/components/shared/PlatformIcon.vue'
import { toNameReferenceOptions } from '@/domain/references'
import type { SubscriptionReferences } from '@/domain/references'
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
  { label: '未设置', value: '' },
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
  { label: '请选择套餐模板', value: '' },
  ...toNameReferenceOptions(availablePlans.value, data.value.planId, (item) => item.spec.name),
])

const planHelp = computed(() => {
  if (planLocked.value) return '套餐模板在新增订阅时选择，保存后不可修改'
  if (scopedPlans.value.length === 0) return '当前供应商下暂无套餐模板，请先前往来源配置创建'
  if (availablePlans.value.length === 0) {
    return '该账户下可用套餐模板均已被其他订阅使用，请编辑已有订阅或创建新的套餐模板'
  }
  return '已隐藏该账户下其他订阅正在使用的套餐模板，保存后不可修改'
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
    Toast.error('请选择套餐模板')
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
    <div v-if="referencesLoading || referencesError" class="reference-alert">
      <VAlert v-if="referencesLoading" type="info" title="正在加载订阅配置" :closable="false" />
      <VAlert
        v-else
        type="error"
        title="订阅配置加载失败"
        :description="referencesError"
        :closable="false"
      >
        <template #actions>
          <VButton size="sm" @click="emit('retry-references')">重试</VButton>
        </template>
      </VAlert>
    </div>

    <section class="form-section">
      <h3>基本信息</h3>
      <IconField
        :image-value="data.iconImage || ''"
        label="订阅图标"
        @update:image-value="data.iconImage = $event"
      />
      <FormKit
        v-model="data.planId"
        type="select"
        name="planId"
        label="套餐模板"
        :options="planOptions"
        :disabled="planLocked"
        validation="required"
        :validation-messages="{ required: '请选择套餐模板' }"
        :help="planHelp"
      />
      <div v-if="currentProvider" class="current-provider">
        <PlatformIcon :image="currentProvider.spec.iconImage" :size="36" />
        <div class="current-provider__content">
          <span class="current-provider__label">服务提供商</span>
          <strong>{{ currentProvider.spec.displayName }}</strong>
        </div>
      </div>
      <div v-if="currentAccount" class="current-account">
        <AccountAvatar :image="currentAccount.spec.avatarImage" :size="36" />
        <div class="current-account__content">
          <span class="current-account__label">所属平台账户</span>
          <strong>{{ currentAccount.spec.name }}</strong>
        </div>
      </div>
      <FormKit
        v-if="!currentAccount"
        type="select"
        name="accountId"
        v-model="data.accountId"
        label="关联账户"
        :options="accountOptions"
        :disabled="accountOptions.length <= 1"
        :help="
          accountOptions.length <= 1
            ? '暂无账户，请先在来源配置的供应商下创建平台账户。'
            : '选择使用该订阅的平台账户'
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

.reference-alert {
  margin-bottom: 0.75rem;
}

.current-provider {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  margin-bottom: 1rem;
  padding: 0.75rem;
  border: 1px solid var(--ui-color-border);
  border-radius: var(--ui-radius-md);
  background-color: var(--ui-color-surface-hover-subtle);
}

.current-provider__content {
  display: flex;
  flex-direction: column;
  gap: 0.125rem;
  min-width: 0;
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
}

.current-provider__label {
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.current-account {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  margin-bottom: 1rem;
  padding: 0.75rem;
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

.current-account__content {
  display: flex;
  flex-direction: column;
  gap: 0.125rem;
  min-width: 0;
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
}

.current-account__label {
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}
</style>
