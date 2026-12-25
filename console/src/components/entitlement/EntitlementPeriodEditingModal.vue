<script setup lang="ts">
import { entitlementPeriodApiClient, transactionApiClient } from '@/api'
import {
  ensureSubscriptionUsingPlan,
  findSubscriptionUsingPlan,
  getPlanAppendStart,
  getSubscriptionAppendStart,
} from '@/api/subscription-usage'
import type {
  EntitlementPeriod,
  EntitlementPeriodSpec,
  EntitlementPeriodSpecPeriodTypeEnum,
  EntitlementPeriodSpecSourceEnum,
  EntitlementPeriodSpecStatusEnum,
  Plan,
  Subscription,
  Transaction,
  TransactionSpec,
  TransactionSpecCurrencyEnum,
} from '@/api/generated'
import {
  EntitlementPeriodSpecPeriodTypeEnum as PeriodTypeEnum,
  EntitlementPeriodSpecSourceEnum as SourceEnum,
  EntitlementPeriodSpecStatusEnum as StatusEnum,
  TransactionSpecDurationTypeEnum as DurationTypeEnum,
  TransactionSpecPriceTypeEnum as PriceTypeEnum,
  TransactionSpecStatusEnum as TransactionStatusEnum,
  TransactionSpecTransactionTypeEnum as TransactionTypeEnum,
} from '@/api/generated'
import EditingModal from '@/components/shared/EditingModal.vue'
import { billingCycleLabel, calculateBillingCycleEnd } from '@/domain/billing'
import { CURRENCY_OPTIONS, normalizeCurrency } from '@/domain/currency'
import type { SubscriptionReferences } from '@/domain/references'
import { toReferenceOptions } from '@/domain/references'
import {
  ENTITLEMENT_STATUS_OPTIONS,
  PERIOD_SOURCE_OPTIONS,
  PERIOD_TYPE_OPTIONS,
} from '@/domain/transaction'
import { t } from '@/locales'
import { Toast } from '@halo-dev/components'
import { computed, ref, useTemplateRef, watch } from 'vue'

const props = defineProps<{
  subscription: Subscription
  references: SubscriptionReferences
}>()

const emit = defineEmits<{
  (event: 'saved'): void
  (event: 'close'): void
}>()

const modal = useTemplateRef<InstanceType<typeof EditingModal> | null>('modal')
// eslint-disable-next-line @typescript-eslint/no-explicit-any
const form = useTemplateRef<any>('form')
const saving = ref(false)
const createdPeriodId = ref('')
/** 已创建的随附会员套餐，避免保存失败重试时重复生成。 */
const createdIncludedPlanIds = new Set<string>()
let transactionCreated = false

interface PeriodFormData {
  name: string
  planId: string
  planPriceIndex: string
  periodType: EntitlementPeriodSpecPeriodTypeEnum
  source: EntitlementPeriodSpecSourceEnum
  status: EntitlementPeriodSpecStatusEnum
  startDate: string
  endDate: string
  membershipTier: string
  nextBillingDate: string
  autoRenew: boolean
  description: string
  transactionName: string
  originalAmount?: number
  actualAmount?: number
  currency: TransactionSpecCurrencyEnum
  transactionTime: string
  paymentMethod: string
  paymentAccount: string
  transactionDescription: string
}

function toLocalInput(date: Date): string {
  const pad = (value: number) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(
    date.getHours(),
  )}:${pad(date.getMinutes())}`
}

function nowLocalInput(): string {
  return toLocalInput(new Date())
}

function toIso(value?: string): string | undefined {
  if (!value) return undefined
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? undefined : date.toISOString()
}

function normalizeAmount(value: unknown): number | undefined {
  if (value === undefined || value === null || value === '') return undefined
  const amount = Number(value)
  return Number.isFinite(amount) ? amount : undefined
}

const initialPlanName =
  props.references.plans.find((plan) => plan.metadata.name === props.subscription.spec.planId)?.spec
    .name ??
  props.subscription.spec.planId ??
  ''

const data = ref<PeriodFormData>({
  name: t('entitlement.form.plan_entitlement_name', { plan: initialPlanName }),
  planId: props.subscription.spec.planId ?? '',
  planPriceIndex: '0',
  periodType: PeriodTypeEnum.Regular,
  source: SourceEnum.Purchase,
  status: StatusEnum.Active,
  startDate: nowLocalInput(),
  endDate: '',
  membershipTier: '',
  nextBillingDate: '',
  autoRenew: false,
  description: '',
  transactionName: t('transaction.form.plan_charge_name', { plan: initialPlanName }),
  originalAmount: undefined,
  actualAmount: undefined,
  currency: normalizeCurrency(),
  transactionTime: nowLocalInput(),
  paymentMethod: '',
  paymentAccount: '',
  transactionDescription: '',
})

/** 套餐模板在新增订阅时确定，权益周期只能沿用订阅上的套餐模板。 */
const selectedPlan = computed<Plan | undefined>(() =>
  props.references.plans.find((plan) => plan.metadata.name === props.subscription.spec.planId),
)

const lockedPlanName = computed(
  () => selectedPlan.value?.spec.name ?? props.subscription.spec.planId ?? '',
)

const planUnavailableMessage = computed(() =>
  props.subscription.spec.planId
    ? t('entitlement.error.plan_unavailable')
    : t('entitlement.error.plan_missing'),
)

/** 当前套餐声明的随附会员模板，例如大会员随附超级会员与豪华黄钻。 */
const includedPlans = computed<Plan[]>(() => {
  const ids = selectedPlan.value?.spec.includedPlanIds || []
  return ids
    .map((id) => props.references.plans.find((plan) => plan.metadata.name === id))
    .filter((plan): plan is Plan => Boolean(plan))
})

/** 默认全部随附，允许在本次记录中取消勾选。 */
const selectedIncludedPlanIds = ref<string[]>([])

const selectedPrice = computed(() => {
  const prices = selectedPlan.value?.spec.prices || []
  const index = Number(data.value.planPriceIndex)
  return Number.isInteger(index) ? prices[index] : undefined
})

const priceOptions = computed(() => {
  const plan = selectedPlan.value
  if (!plan) {
    return []
  }
  const currency = plan.spec.currency || 'CNY'
  return (plan.spec.prices || []).map((price, index) => ({
    label: `${billingCycleLabel(
      price.billingCycle,
      price.customInterval,
      price.customIntervalUnit,
    )} · ${currency} ${price.standardPrice ?? t('common.state.not_recorded')}`,
    value: String(index),
  }))
})

const paymentMethodOptions = computed(() => [
  { label: t('common.not_set'), value: '' },
  ...toReferenceOptions(props.references.paymentMethods, undefined, (item) => item.spec.name),
])

watch(
  () => selectedPlan.value?.metadata.name,
  () => {
    data.value.planPriceIndex = '0'
    selectedIncludedPlanIds.value = includedPlans.value.map((plan) => plan.metadata.name)
  },
  { immediate: true },
)

watch(
  () => selectedPrice.value?.standardPrice,
  (standardPrice) => {
    data.value.originalAmount = standardPrice
  },
  { immediate: true },
)

watch(
  () => selectedPlan.value?.spec.currency,
  (currency) => {
    data.value.currency = normalizeCurrency(currency)
  },
  { immediate: true },
)

const calculatedEndDate = computed(() => {
  const end = calculateBillingCycleEnd(data.value.startDate, selectedPrice.value)
  return end ? toLocalInput(end) : ''
})

// 结束时间默认按计费周期自动计算，同时允许手动修改；
// 只要开始时间或计费周期发生变化，仍会重新自动计算并覆盖手动值。
const endDateManual = ref(false)
// 标记当前这次 endDate 变更来自自动计算，避免被误判为手动修改
let applyingAutoEndDate = false

watch(
  calculatedEndDate,
  (endDate) => {
    applyingAutoEndDate = true
    if (endDate) {
      data.value.endDate = endDate
      endDateManual.value = false
    } else if (!endDateManual.value) {
      // 无法自动计算时清掉旧值，避免残留上一次的结束时间
      data.value.endDate = ''
    }
    applyingAutoEndDate = false
  },
  { immediate: true },
)

watch(
  () => data.value.endDate,
  (endDate) => {
    if (applyingAutoEndDate) return
    endDateManual.value = endDate !== calculatedEndDate.value
  },
  { flush: 'sync' },
)

function resetEndDateToCalculated() {
  if (!calculatedEndDate.value) return
  applyingAutoEndDate = true
  data.value.endDate = calculatedEndDate.value
  applyingAutoEndDate = false
  endDateManual.value = false
}

const endDateHelp = computed(() => {
  const plan = selectedPlan.value
  if (!plan) return planUnavailableMessage.value
  const price = selectedPrice.value
  if (!price) return t('entitlement.error.billing_cycle_missing_manual')
  if (!data.value.startDate) return t('entitlement.form.end_time_help')
  const cycle = billingCycleLabel(
    price.billingCycle,
    price.customInterval,
    price.customIntervalUnit,
  )
  if (endDateManual.value) {
    return t(
      'entitlement.form.end_time_manual_help',
      { cycle },
    )
  }
  return calculatedEndDate.value
    ? t('entitlement.form.end_time_auto_help', { cycle })
    : t('entitlement.error.billing_cycle_uncomputable', { cycle })
})

function submit() {
  form.value?.node?.submit()
}

async function handleSubmit() {
  if (saving.value) return
  const name = data.value.name.trim()
  if (!name) {
    Toast.error(t('entitlement.validation.name_required'))
    return
  }
  if (!selectedPlan.value) {
    Toast.error(planUnavailableMessage.value)
    return
  }
  if (!selectedPrice.value) {
    Toast.error(t('entitlement.error.billing_cycle_missing'))
    return
  }
  const startDate = toIso(data.value.startDate)
  if (!startDate) {
    Toast.error(t('entitlement.validation.start_invalid'))
    return
  }
  const endDate = toIso(data.value.endDate)
  if (!endDate) {
    Toast.error(t('entitlement.validation.end_invalid'))
    return
  }
  if (new Date(endDate) <= new Date(startDate)) {
    Toast.error(t('entitlement.validation.end_after_start'))
    return
  }

  const transactionName = data.value.transactionName.trim()
  if (!transactionName) {
    Toast.error(t('transaction.validation.name_required'))
    return
  }
  const originalAmount = normalizeAmount(data.value.originalAmount)
  if (originalAmount === undefined || originalAmount < 0) {
    Toast.error(t('transaction.validation.original_amount_invalid'))
    return
  }
  const actualAmount = normalizeAmount(data.value.actualAmount)
  if (actualAmount !== undefined && actualAmount < 0) {
    Toast.error(t('transaction.validation.amount_negative'))
    return
  }
  const transactionTime = toIso(data.value.transactionTime)
  if (!transactionTime) {
    Toast.error(t('transaction.validation.time_invalid'))
    return
  }

  const transactionSpec: TransactionSpec = {
    name: transactionName,
    transactionType: TransactionTypeEnum.Charge,
    priceType: PriceTypeEnum.Standard,
    status: TransactionStatusEnum.Completed,
    originalAmount,
    actualAmount,
    currency: normalizeCurrency(data.value.currency),
    transactionTime,
    paymentMethod: data.value.paymentMethod || undefined,
    paymentAccount: data.value.paymentAccount.trim() || undefined,
    description: data.value.transactionDescription.trim() || undefined,
    subscriptionId: props.subscription.metadata.name,
    accountId: props.subscription.spec.accountId,
    providerId: props.subscription.spec.providerId,
    entitlementStart: startDate,
    entitlementEnd: endDate,
    durationType: DurationTypeEnum.BillingCycle,
  }

  const spec: EntitlementPeriodSpec = {
    name,
    planId: data.value.planId,
    periodType: data.value.periodType,
    source: data.value.source,
    status: data.value.status,
    startDate,
    endDate,
    membershipTier: data.value.membershipTier.trim() || undefined,
    nextBillingDate: toIso(data.value.nextBillingDate),
    autoRenew: data.value.autoRenew,
    description: data.value.description.trim() || undefined,
    subscriptionId: props.subscription.metadata.name,
    accountId: props.subscription.spec.accountId,
    providerId: props.subscription.spec.providerId,
  }

  // 随附会员共用主周期的起止时间与状态，仅套餐不同且不单独产生扣费。
  const includedSpecs = includedPlans.value
    .filter((plan) => selectedIncludedPlanIds.value.includes(plan.metadata.name))
    .map<EntitlementPeriodSpec>((plan) => ({
      ...spec,
      name: t('entitlement.form.plan_included_name', { plan: plan.spec.name }),
      planId: plan.metadata.name,
      membershipTier: plan.spec.name,
      nextBillingDate: undefined,
      estimatedNextBillingAmount: undefined,
      estimatedNextBillingCurrency: undefined,
      autoRenew: false,
      description: t('entitlement.fields.included_with', { name }),
    }))

  saving.value = true
  try {
    if (!createdPeriodId.value) {
      // 同一账户下每个套餐模板只允许一个订阅，重复时引导到已有订阅追加。
      const conflicting = await findSubscriptionUsingPlan(
        props.subscription.spec.accountId,
        props.subscription.spec.providerId,
        data.value.planId,
        props.subscription.metadata.name,
      )
      if (conflicting) {
        Toast.error(
          t('entitlement.error.plan_already_used', {
            plan: selectedPlan.value?.spec.name ?? data.value.planId,
          }),
        )
        return
      }

      const { data: period } = await entitlementPeriodApiClient.createEntitlementPeriod({
        entitlementPeriod: {
          apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
          kind: 'EntitlementPeriod',
          metadata: { generateName: 'entitlement-period-', name: '' },
          spec,
        } as EntitlementPeriod,
      })
      createdPeriodId.value = period.metadata.name
    }

    if (!transactionCreated) {
      await transactionApiClient.createTransaction({
        transaction: {
          apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
          kind: 'Transaction',
          metadata: { generateName: 'transaction-', name: '' },
          spec: {
            ...transactionSpec,
            entitlementPeriodId: createdPeriodId.value,
          },
        } as Transaction,
      })
      transactionCreated = true
    }

    for (const childSpec of includedSpecs) {
      if (!childSpec.planId || createdIncludedPlanIds.has(childSpec.planId)) {
        continue
      }
      const plan = includedPlans.value.find((item) => item.metadata.name === childSpec.planId)
      if (!plan) continue

      // 已有使用该套餐的订阅则追加，否则自动创建随附订阅。
      const target = await ensureSubscriptionUsingPlan({
        planId: childSpec.planId,
        accountId: props.subscription.spec.accountId,
        providerId: props.subscription.spec.providerId,
        providerName: props.references.providers.find(
          (item) => item.metadata.name === props.subscription.spec.providerId,
        )?.spec.displayName,
      })

      // 随附会员从上次结束时间顺延；历史周期可能落在其他重复订阅里，因此同时参考套餐级最晚结束时间。
      const subscriptionStart = await getSubscriptionAppendStart(target.metadata.name, startDate)
      const planStart = await getPlanAppendStart(
        childSpec.planId,
        props.subscription.spec.accountId,
        props.subscription.spec.providerId,
      )
      const appendStart =
        planStart && new Date(planStart).getTime() > new Date(subscriptionStart).getTime()
          ? planStart
          : subscriptionStart
      const appendEnd = new Date(
        new Date(appendStart).getTime() +
          (new Date(endDate).getTime() - new Date(startDate).getTime()),
      ).toISOString()

      await entitlementPeriodApiClient.createEntitlementPeriod({
        entitlementPeriod: {
          apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
          kind: 'EntitlementPeriod',
          metadata: { generateName: 'entitlement-period-', name: '' },
          spec: {
            ...childSpec,
            startDate: appendStart,
            endDate: appendEnd,
            subscriptionId: target.metadata.name,
            accountId: target.spec.accountId,
            providerId: target.spec.providerId,
            parentPeriodId: createdPeriodId.value,
          },
        } as EntitlementPeriod,
      })
      createdIncludedPlanIds.add(childSpec.planId)
    }

    Toast.success(
      includedSpecs.length
        ? t('entitlement.toast.created_with_included', { count: includedSpecs.length })
        : t('entitlement.toast.created'),
    )
    modal.value?.close()
    emit('saved')
    emit('close')
  } catch {
    if (createdPeriodId.value) {
      Toast.error(t('entitlement.error.partial_create'))
      emit('saved')
    } else {
      Toast.error(t('entitlement.error.create_failed'))
    }
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <EditingModal
    ref="modal"
    :title="t('entitlement.action.create')"
    :width="800"
    :saving="saving"
    @submit="submit"
    @close="emit('close')"
  >
    <FormKit
      id="entitlement-period-form"
      ref="form"
      type="form"
      :config="{ validationVisibility: 'submit' }"
      @submit="handleSubmit"
    >
      <FormKit
        v-model="data.name"
        type="text"
        name="name"
        :label="t('entitlement.fields.name')"
        :placeholder="t('entitlement.form.name_placeholder')"
        validation="required"
        :validation-messages="{ required: t('entitlement.validation.name_required') }"
        maxlength="100"
      />

      <div
        class="locked-plan"
        :class="{ 'locked-plan--empty': !selectedPlan }"
        data-test="locked-plan"
      >
        <div class="locked-plan__content flex flex-col">
          <span class="locked-plan__label">{{ t('plan.noun') }}</span>
          <strong class="locked-plan__name">
            {{ selectedPlan ? lockedPlanName : t('common.not_set') }}
          </strong>
          <span class="locked-plan__hint">
            {{
              selectedPlan
                ? t('entitlement.form.included_plan_help')
                : planUnavailableMessage
            }}
          </span>
        </div>
      </div>

      <FormKit
        v-if="selectedPlan"
        v-model="data.planPriceIndex"
        type="select"
        name="planPriceIndex"
        :label="t('plan.section.billing')"
        :options="priceOptions"
        :disabled="priceOptions.length === 0"
        :help="t('entitlement.form.billing_cycle_help')"
      />

      <section v-if="includedPlans.length" class="included-plans">
        <span class="included-plans__title">{{ t('entitlement.fields.included_memberships') }}</span>
        <p class="included-plans__hint">
          {{
            t(
              'entitlement.form.included_memberships_help',
            )
          }}
        </p>
        <FormKit
          v-model="selectedIncludedPlanIds"
          type="checkbox"
          name="includedPlanIds"
          :options="
            includedPlans.map((plan) => ({ label: plan.spec.name, value: plan.metadata.name }))
          "
        />
      </section>

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.periodType"
          type="select"
          name="periodType"
          :label="t('entitlement.fields.period_type')"
          :options="PERIOD_TYPE_OPTIONS"
        />
        <FormKit
          v-model="data.source"
          type="select"
          name="source"
          :label="t('entitlement.fields.source')"
          :options="PERIOD_SOURCE_OPTIONS"
        />
      </div>

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.startDate"
          type="datetime-local"
          name="startDate"
          :label="t('entitlement.fields.start_time')"
          validation="required"
          :validation-messages="{ required: t('entitlement.validation.start_required') }"
        />
        <FormKit
          v-model="data.endDate"
          type="datetime-local"
          name="endDate"
          :label="t('entitlement.fields.end_time')"
          :help="endDateHelp"
          validation="required"
          :validation-messages="{ required: t('entitlement.validation.end_required') }"
        />
      </div>

      <div v-if="endDateManual && calculatedEndDate" class="end-date-reset flex justify-end">
        <button type="button" @click="resetEndDateToCalculated">
          {{ t('entitlement.action.restore_auto_calculation') }}
        </button>
      </div>

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.status"
          type="select"
          name="status"
          :label="t('entitlement.fields.status')"
          :options="ENTITLEMENT_STATUS_OPTIONS"
        />
        <FormKit
          v-model="data.membershipTier"
          type="text"
          name="membershipTier"
          :label="t('entitlement.fields.membership_tier')"
          :placeholder="t('entitlement.form.membership_tier_placeholder')"
          maxlength="50"
        />
      </div>

      <FormKit
        v-model="data.nextBillingDate"
        type="date"
        name="nextBillingDate"
        :label="t('entitlement.fields.next_charge')"
        :help="t('entitlement.form.next_charge_help')"
      />

      <FormKit
        v-model="data.autoRenew"
        type="checkbox"
        name="autoRenew"
        :label="t('entitlement.fields.auto_renew')"
      />

      <FormKit
        v-model="data.description"
        type="textarea"
        name="description"
        :label="t('common.fields.description')"
        auto-height
        maxlength="1000"
      />

      <FormKit
        v-model="data.transactionName"
        type="text"
        name="transactionName"
        :label="t('transaction.fields.name')"
        :placeholder="t('transaction.form.name_placeholder')"
        validation="required"
        :validation-messages="{ required: t('transaction.validation.name_required') }"
        maxlength="100"
      />

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.originalAmount"
          type="number"
          name="originalAmount"
          :label="t('transaction.fields.original_amount')"
          min="0"
          step="0.01"
          validation="required"
          :validation-messages="{ required: t('transaction.validation.original_amount_required') }"
          :help="t('transaction.form.original_amount_help')"
        />
        <FormKit
          v-model="data.actualAmount"
          type="number"
          name="actualAmount"
          :label="t('transaction.fields.amount')"
          min="0"
          step="0.01"
          :help="t('transaction.form.amount_help')"
        />
      </div>

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.currency"
          type="select"
          name="currency"
          :label="t('common.fields.currency')"
          :options="CURRENCY_OPTIONS"
        />
        <FormKit
          v-model="data.transactionTime"
          type="datetime-local"
          name="transactionTime"
          :label="t('transaction.fields.time')"
          validation="required"
          :validation-messages="{ required: t('transaction.validation.time_required') }"
        />
      </div>

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.paymentMethod"
          type="select"
          name="paymentMethod"
          :label="t('resource.payment_method')"
          :options="paymentMethodOptions"
        />
        <FormKit
          v-model="data.paymentAccount"
          type="text"
          name="paymentAccount"
          :label="t('transaction.fields.payment_note')"
          :placeholder="t('account.form.payment_note_placeholder')"
          maxlength="200"
        />
      </div>

      <FormKit
        v-model="data.transactionDescription"
        type="textarea"
        name="transactionDescription"
        :label="t('transaction.fields.description')"
        auto-height
        maxlength="1000"
      />
    </FormKit>
  </EditingModal>
</template>

<style scoped>
.locked-plan {
  margin-bottom: 1rem;
  padding: 0.75rem;
  border: 1px solid var(--ui-color-border);
  border-radius: var(--ui-radius-md);
  background-color: var(--ui-color-surface-hover-subtle);
}

.locked-plan--empty {
  border-color: var(--ui-color-danger-soft);
  background-color: var(--ui-color-danger-soft);
}

.locked-plan__content {
  /* display: flex flex-direction 已迁移至模板 flex flex-col */
  gap: 0.125rem;
}

.locked-plan__label {
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.locked-plan__name {
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
}

.locked-plan__hint {
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.included-plans {
  margin-bottom: 0.75rem;
  padding: 0.75rem;
  border: 1px solid var(--ui-color-border);
  border-radius: var(--ui-radius-md);
  background-color: var(--ui-color-surface-hover-subtle);
}

.included-plans__title {
  color: var(--ui-color-foreground);
  font-size: 0.8125rem;
  font-weight: 600;
}

.included-plans__hint {
  margin: 0.25rem 0 0.5rem;
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.end-date-reset {
  /* display: flex justify-content 已迁移至模板 flex justify-end */
  margin-top: -0.5rem;
  margin-bottom: 0.5rem;
}

.end-date-reset button {
  padding: 0;
  font-size: 0.75rem;
  color: var(--ui-color-foreground-secondary);
  cursor: pointer;
  background: none;
  border: none;
  text-decoration: underline;
}

.end-date-reset button:hover {
  color: var(--ui-color-foreground);
}
</style>
