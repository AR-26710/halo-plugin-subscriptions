<script setup lang="ts">
import { entitlementPeriodApiClient } from '@/api'
import { syncPeriodChildren } from '@/api/console'
import EditingModal from '@/components/shared/EditingModal.vue'
import type { ReferenceNameMaps } from '@/domain/references'
import {
  ENTITLEMENT_STATUS_OPTIONS,
  PERIOD_SOURCE_OPTIONS,
  PERIOD_TYPE_OPTIONS,
} from '@/domain/transaction'
import type { EntitlementPeriod, EntitlementPeriodSpec } from '@/api/generated'
import { t } from '@/locales'
import { Toast } from '@halo-dev/components'
import { ref, useTemplateRef } from 'vue'

const props = defineProps<{
  period: EntitlementPeriod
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

const spec = props.period.spec

const data = ref({
  name: spec.name ?? '',
  periodType: spec.periodType ?? 'regular',
  source: spec.source ?? 'purchase',
  status: spec.status ?? 'active',
  startDate: toLocalInput(spec.startDate),
  endDate: toLocalInput(spec.endDate),
  membershipTier: spec.membershipTier ?? '',
  nextBillingDate: spec.nextBillingDate ? toLocalInput(spec.nextBillingDate).slice(0, 10) : '',
  autoRenew: spec.autoRenew ?? false,
  description: spec.description ?? '',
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

  const startDate = toIso(data.value.startDate)
  if (!startDate) {
    Toast.error(t('entitlement.validation.start_invalid_short'))
    return
  }

  const endDate = toIso(data.value.endDate)
  if (endDate && new Date(endDate) <= new Date(startDate)) {
    Toast.error(t('entitlement.validation.end_after_start'))
    return
  }

  const updatedSpec: EntitlementPeriodSpec = {
    ...props.period.spec,
    name,
    periodType: data.value.periodType as EntitlementPeriodSpec['periodType'],
    source: data.value.source as EntitlementPeriodSpec['source'],
    status: data.value.status as EntitlementPeriodSpec['status'],
    startDate,
    endDate: endDate,
    membershipTier: data.value.membershipTier.trim() || undefined,
    nextBillingDate: data.value.nextBillingDate ? toIso(data.value.nextBillingDate) : undefined,
    autoRenew: data.value.autoRenew,
    description: data.value.description.trim() || undefined,
  }

  saving.value = true
  try {
    await entitlementPeriodApiClient.updateEntitlementPeriod({
      name: props.period.metadata.name,
      entitlementPeriod: {
        ...props.period,
        spec: updatedSpec,
      } as EntitlementPeriod,
    })

    // 主周期时间或状态变化时同步随附会员，保持组合权益一致。
    if (!props.period.spec.parentPeriodId) {
      try {
        await syncPeriodChildren(props.period.metadata.name, {
          startDate,
          endDate,
          status: updatedSpec.status,
          source: updatedSpec.source,
        })
      } catch {
        Toast.warning(t('entitlement.error.included_sync_failed'))
      }
    }

    Toast.success(t('entitlement.toast.updated'))
    modal.value?.close()
    emit('saved')
    emit('close')
  } catch {
    Toast.error(t('entitlement.error.update_failed'))
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <EditingModal
    ref="modal"
    :title="t('entitlement.action.edit')"
    :width="800"
    :is-editing="true"
    :saving="saving"
    @submit="submit"
    @close="emit('close')"
  >
    <FormKit
      id="entitlement-period-edit-form"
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
        />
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

      <div class="form-grid form-grid--split">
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
      </div>

      <FormKit
        v-model="data.description"
        type="textarea"
        name="description"
        :label="t('common.fields.description')"
        auto-height
        maxlength="1000"
      />
    </FormKit>
  </EditingModal>
</template>
