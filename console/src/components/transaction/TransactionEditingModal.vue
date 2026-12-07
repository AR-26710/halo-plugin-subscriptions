<script setup lang="ts">
import { transactionApiClient } from '@/api'
import EditingModal from '@/components/shared/EditingModal.vue'
import { CURRENCY_OPTIONS, normalizeCurrency } from '@/domain/currency'
import type { ReferenceNameMaps, SubscriptionReferences } from '@/domain/references'
import { toReferenceOptions } from '@/domain/references'
import {
  PRICE_TYPE_OPTIONS,
  TRANSACTION_STATUS_OPTIONS,
  TRANSACTION_TYPE_OPTIONS,
} from '@/domain/transaction'
import type {
  Subscription,
  Transaction,
  TransactionSpec,
  TransactionSpecCurrencyEnum,
} from '@/api/generated'
import { Toast } from '@halo-dev/components'
import { computed, ref, useTemplateRef } from 'vue'

const props = defineProps<{
  transaction: Transaction
  subscription: Subscription
  references?: SubscriptionReferences
  names?: ReferenceNameMaps
}>()

const emit = defineEmits<{
  (event: 'saved'): void
  (event: 'close'): void
}>()

const modal = useTemplateRef<InstanceType<typeof EditingModal> | null>('modal')
// eslint-disable-next-line @typescript-eslint/no-explicit-any
const form = useTemplateRef<any>('form')
const saving = ref(false)

function toLocalInput(iso?: string): string {
  if (!iso) return ''
  try {
    const d = new Date(iso)
    if (Number.isNaN(d.getTime())) return ''
    const pad = (value: number) => String(value).padStart(2, '0')
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(
      d.getHours(),
    )}:${pad(d.getMinutes())}`
  } catch {
    return ''
  }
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

function safeCurrency(value?: string): TransactionSpecCurrencyEnum {
  const v = value as TransactionSpecCurrencyEnum | undefined
  if (v && CURRENCY_OPTIONS.some((o) => o.value === v)) return v
  return normalizeCurrency()
}

const spec = props.transaction.spec

const data = ref({
  name: spec.name ?? '',
  transactionType: spec.transactionType ?? 'charge',
  priceType: spec.priceType ?? 'standard',
  status: spec.status ?? 'completed',
  originalAmount: spec.originalAmount as number | undefined,
  actualAmount: spec.actualAmount as number | undefined,
  currency: safeCurrency(spec.currency),
  transactionTime: toLocalInput(spec.transactionTime),
  paymentMethod: spec.paymentMethod ?? '',
  paymentAccount: spec.paymentAccount ?? '',
  transactionReference: spec.transactionReference ?? '',
  externalTransactionId: spec.externalTransactionId ?? '',
  description: spec.description ?? '',
})

const paymentMethodOptions = computed(() => [
  { label: '未设置', value: '' },
  ...toReferenceOptions(
    props.references?.paymentMethods ?? [],
    undefined,
    (item) => item.spec.name,
  ),
])

function submit() {
  form.value?.node?.submit()
}

async function handleSubmit() {
  if (saving.value) return

  const name = data.value.name.trim()
  if (!name) {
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

  const updatedSpec: TransactionSpec = {
    ...props.transaction.spec,
    name,
    transactionType: data.value.transactionType as TransactionSpec['transactionType'],
    priceType: data.value.priceType as TransactionSpec['priceType'],
    status: data.value.status as TransactionSpec['status'],
    originalAmount,
    actualAmount,
    currency: safeCurrency(data.value.currency),
    transactionTime,
    paymentMethod: data.value.paymentMethod || undefined,
    paymentAccount: data.value.paymentAccount.trim() || undefined,
    transactionReference: data.value.transactionReference.trim() || undefined,
    externalTransactionId: data.value.externalTransactionId.trim() || undefined,
    description: data.value.description.trim() || undefined,
  }

  saving.value = true
  try {
    await transactionApiClient.updateTransaction({
      name: props.transaction.metadata.name,
      transaction: {
        ...props.transaction,
        spec: updatedSpec,
      } as Transaction,
    })

    Toast.success('交易记录已更新')
    modal.value?.close()
    emit('saved')
    emit('close')
  } catch {
    Toast.error('交易记录更新失败，请重试。')
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <EditingModal
    ref="modal"
    title="编辑交易记录"
    :width="800"
    :is-editing="true"
    :saving="saving"
    @submit="submit"
    @close="emit('close')"
  >
    <FormKit
      id="transaction-editing-form"
      ref="form"
      type="form"
      :config="{ validationVisibility: 'submit' }"
      @submit="handleSubmit"
    >
      <FormKit
        v-model="data.name"
        type="text"
        name="name"
        label="交易名称"
        placeholder="例如：11 月自动续费"
        validation="required"
        :validation-messages="{ required: '请填写交易名称' }"
        maxlength="100"
      />

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.transactionType"
          type="select"
          name="transactionType"
          label="交易类型"
          :options="TRANSACTION_TYPE_OPTIONS"
        />
        <FormKit
          v-model="data.priceType"
          type="select"
          name="priceType"
          label="价格类型"
          :options="PRICE_TYPE_OPTIONS"
        />
      </div>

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

      <FormKit
        v-model="data.status"
        type="select"
        name="status"
        label="交易状态"
        :options="TRANSACTION_STATUS_OPTIONS"
      />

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

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.transactionReference"
          type="text"
          name="transactionReference"
          label="交易参考编号"
          placeholder="例如：支付单号、订单号"
          maxlength="200"
        />
        <FormKit
          v-model="data.externalTransactionId"
          type="text"
          name="externalTransactionId"
          label="外部交易 ID"
          placeholder="例如：PayPal 交易号、Stripe PaymentIntent ID"
          maxlength="200"
        />
      </div>

      <FormKit
        v-model="data.description"
        type="textarea"
        name="description"
        label="交易描述"
        auto-height
        maxlength="1000"
      />
    </FormKit>
  </EditingModal>
</template>
