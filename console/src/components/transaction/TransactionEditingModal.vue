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
import { t } from '@/locales'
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
  { label: t('common.not_set'), value: '' },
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

    Toast.success(t('transaction.toast.updated'))
    modal.value?.close()
    emit('saved')
    emit('close')
  } catch {
    Toast.error(t('transaction.error.update_failed'))
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <EditingModal
    ref="modal"
    :title="t('transaction.action.edit')"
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
        :label="t('transaction.fields.name')"
        :placeholder="t('transaction.form.name_placeholder')"
        validation="required"
        :validation-messages="{ required: t('transaction.validation.name_required') }"
        maxlength="100"
      />

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.transactionType"
          type="select"
          name="transactionType"
          :label="t('transaction.fields.type')"
          :options="TRANSACTION_TYPE_OPTIONS"
        />
        <FormKit
          v-model="data.priceType"
          type="select"
          name="priceType"
          :label="t('transaction.fields.price_type')"
          :options="PRICE_TYPE_OPTIONS"
        />
      </div>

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

      <FormKit
        v-model="data.status"
        type="select"
        name="status"
        :label="t('transaction.fields.status')"
        :options="TRANSACTION_STATUS_OPTIONS"
      />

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

      <div class="form-grid form-grid--split">
        <FormKit
          v-model="data.transactionReference"
          type="text"
          name="transactionReference"
          :label="t('transaction.fields.reference')"
          :placeholder="t('transaction.form.reference_placeholder')"
          maxlength="200"
        />
        <FormKit
          v-model="data.externalTransactionId"
          type="text"
          name="externalTransactionId"
          :label="t('transaction.fields.external_id')"
          :placeholder="t('transaction.form.external_id_placeholder')"
          maxlength="200"
        />
      </div>

      <FormKit
        v-model="data.description"
        type="textarea"
        name="description"
        :label="t('transaction.fields.description')"
        auto-height
        maxlength="1000"
      />
    </FormKit>
  </EditingModal>
</template>
