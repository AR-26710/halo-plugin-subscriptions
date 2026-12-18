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
  name: `${initialPlanName} 权益`,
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
  transactionName: `${initialPlanName} 扣费`,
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
    ? '当前订阅的套餐模板不可用，请检查订阅配置或稍后重试'
    : '当前订阅未设置套餐模板，请先编辑订阅选择套餐模板',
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
    )} · ${currency} ${price.standardPrice ?? '未记录'}`,
    value: String(index),
  }))
})

const paymentMethodOptions = computed(() => [
  { label: '未设置', value: '' },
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
  if (!price) return '当前套餐模板未配置计费周期，请手动填写结束时间'
  if (!data.value.startDate) return '选择开始时间后自动计算，也可手动修改'
  const cycle = billingCycleLabel(
    price.billingCycle,
    price.customInterval,
    price.customIntervalUnit,
  )
  if (endDateManual.value) {
    return `已手动修改，与计费周期（${cycle}）的计算结果不同；调整开始时间或计费周期会重新自动计算`
  }
  return calculatedEndDate.value
    ? `根据所选计费周期（${cycle}）自动计算，可手动修改`
    : `当前计费周期（${cycle}）无法自动计算结束时间，请手动填写`
})

function submit() {
  form.value?.node?.submit()
}

async function handleSubmit() {
  if (saving.value) return
  const name = data.value.name.trim()
  if (!name) {
    Toast.error('请填写权益周期名称')
    return
  }
  if (!selectedPlan.value) {
    Toast.error(planUnavailableMessage.value)
    return
  }
  if (!selectedPrice.value) {
    Toast.error('当前套餐模板未配置计费周期')
    return
  }
  const startDate = toIso(data.value.startDate)
  if (!startDate) {
    Toast.error('请填写有效的权益开始时间')
    return
  }
  const endDate = toIso(data.value.endDate)
  if (!endDate) {
    Toast.error('请填写有效的权益结束时间')
    return
  }
  if (new Date(endDate) <= new Date(startDate)) {
    Toast.error('结束时间必须晚于开始时间')
    return
  }

  const transactionName = data.value.transactionName.trim()
  if (!transactionName) {
    Toast.error('请填写交易名称')
    return
  }
  const originalAmount = normalizeAmount(data.value.originalAmount)
  if (originalAmount === undefined || originalAmount < 0) {
    Toast.error('请填写有效的原价（优惠前）')
    return
  }
  const actualAmount = normalizeAmount(data.value.actualAmount)
  if (actualAmount !== undefined && actualAmount < 0) {
    Toast.error('实付金额不能为负数')
    return
  }
  const transactionTime = toIso(data.value.transactionTime)
  if (!transactionTime) {
    Toast.error('请填写有效的交易时间')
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
      name: `${plan.spec.name}（随附）`,
      planId: plan.metadata.name,
      membershipTier: plan.spec.name,
      nextBillingDate: undefined,
      estimatedNextBillingAmount: undefined,
      estimatedNextBillingCurrency: undefined,
      autoRenew: false,
      description: `随附于「${name}」`,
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
          `该账户下已存在使用「${selectedPlan.value?.spec.name ?? data.value.planId}」套餐的订阅，请在该订阅中追加权益周期。`,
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
        ? `权益周期、${includedSpecs.length} 个随附会员和扣费记录已创建`
        : '权益周期和扣费记录已创建',
    )
    modal.value?.close()
    emit('saved')
    emit('close')
  } catch {
    if (createdPeriodId.value) {
      Toast.error('权益周期已创建，但随附会员或扣费记录创建失败，请再次保存以重试。')
      emit('saved')
    } else {
      Toast.error('权益周期创建失败，请重试。')
    }
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <EditingModal
    ref="modal"
    title="添加权益周期"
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
        label="权益周期名称"
        placeholder="例如：11 月权益期"
        validation="required"
        :validation-messages="{ required: '请填写权益周期名称' }"
        maxlength="100"
      />

      <div
        class="locked-plan"
        :class="{ 'locked-plan--empty': !selectedPlan }"
        data-test="locked-plan"
      >
        <div class="locked-plan__content flex flex-col">
          <span class="locked-plan__label">套餐模板</span>
          <strong class="locked-plan__name">
            {{ selectedPlan ? lockedPlanName : '未设置' }}
          </strong>
          <span class="locked-plan__hint">
            {{
              selectedPlan
                ? '在新增订阅时选择，保存后不可修改；按下方计费周期自动计算权益结束时间'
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
        label="计费周期与价格"
        :options="priceOptions"
        :disabled="priceOptions.length === 0"
        help="选择本次权益对应的计费周期"
      />

      <section v-if="includedPlans.length" class="included-plans">
        <span class="included-plans__title">随附会员</span>
        <p class="included-plans__hint">
          该套餐开通后会自动创建对应会员的订阅；若账户下已有使用该套餐的订阅，则从该订阅上一周期的结束时间顺延追加，首次开通时与主周期一致。随附会员不额外产生扣费。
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
          label="周期类型"
          :options="PERIOD_TYPE_OPTIONS"
        />
        <FormKit
          v-model="data.source"
          type="select"
          name="source"
          label="权益来源"
          :options="PERIOD_SOURCE_OPTIONS"
        />
      </div>

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.startDate"
          type="datetime-local"
          name="startDate"
          label="开始时间"
          validation="required"
          :validation-messages="{ required: '请填写开始时间' }"
        />
        <FormKit
          v-model="data.endDate"
          type="datetime-local"
          name="endDate"
          label="结束时间"
          :help="endDateHelp"
          validation="required"
          :validation-messages="{ required: '请填写结束时间' }"
        />
      </div>

      <div v-if="endDateManual && calculatedEndDate" class="end-date-reset flex justify-end">
        <button type="button" @click="resetEndDateToCalculated">恢复按计费周期自动计算</button>
      </div>

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.status"
          type="select"
          name="status"
          label="权益状态"
          :options="ENTITLEMENT_STATUS_OPTIONS"
        />
        <FormKit
          v-model="data.membershipTier"
          type="text"
          name="membershipTier"
          label="会员等级"
          placeholder="例如：高级会员"
          maxlength="50"
        />
      </div>

      <FormKit
        v-model="data.nextBillingDate"
        type="date"
        name="nextBillingDate"
        label="预计下次扣费"
        help="选填，仅作为预测参考"
      />

      <FormKit v-model="data.autoRenew" type="checkbox" name="autoRenew" label="到期后自动续费" />

      <FormKit
        v-model="data.description"
        type="textarea"
        name="description"
        label="描述"
        auto-height
        maxlength="1000"
      />

      <FormKit
        v-model="data.transactionName"
        type="text"
        name="transactionName"
        label="交易名称"
        placeholder="例如：11 月自动续费"
        validation="required"
        :validation-messages="{ required: '请填写交易名称' }"
        maxlength="100"
      />

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.originalAmount"
          type="number"
          name="originalAmount"
          label="原价（优惠前）"
          min="0"
          step="0.01"
          validation="required"
          :validation-messages="{ required: '请填写原价（优惠前）' }"
          help="默认取套餐模板标准价格，可修改"
        />
        <FormKit
          v-model="data.actualAmount"
          type="number"
          name="actualAmount"
          label="实付金额"
          min="0"
          step="0.01"
          help="选填，免费权益填写 0"
        />
      </div>

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.currency"
          type="select"
          name="currency"
          label="币种"
          :options="CURRENCY_OPTIONS"
        />
        <FormKit
          v-model="data.transactionTime"
          type="datetime-local"
          name="transactionTime"
          label="交易时间"
          validation="required"
          :validation-messages="{ required: '请填写交易时间' }"
        />
      </div>

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.paymentMethod"
          type="select"
          name="paymentMethod"
          label="付款方式"
          :options="paymentMethodOptions"
        />
        <FormKit
          v-model="data.paymentAccount"
          type="text"
          name="paymentAccount"
          label="付款账户备注"
          placeholder="例如：招商信用卡"
          maxlength="200"
        />
      </div>

      <FormKit
        v-model="data.transactionDescription"
        type="textarea"
        name="transactionDescription"
        label="交易描述"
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
