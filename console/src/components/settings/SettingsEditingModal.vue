<script setup lang="ts">
import { savePlanSettings, saveSettingsResource } from '@/api/settings'
import EditingModal from '@/components/shared/EditingModal.vue'
import {
  RESOURCE_CONFIGS,
  SETTINGS_FIELD_VISIBILITY,
  createEmptyPlanForm,
  createEmptySettingsForm,
  toPlanForm,
  toSettingsForm,
} from '@/domain/settings'
import type { PlanFormData, Resource, SettingsFormData, SettingsKind } from '@/domain/settings'
import type { Plan, Provider } from '@/api/generated'
import { normalizeAmount } from '@/utils/amount'
import { t } from '@/locales'
import { Toast } from '@halo-dev/components'
import { computed, ref, useTemplateRef } from 'vue'
import PlanSettingsFields from './PlanSettingsFields.vue'
import SettingsFormFields from './SettingsFormFields.vue'

const props = defineProps<{
  kind: SettingsKind
  resource?: Resource
  provider?: Provider
}>()

const emit = defineEmits<{
  (event: 'saved'): void
  (event: 'delete'): void
  (event: 'close'): void
}>()

const modal = useTemplateRef<InstanceType<typeof EditingModal> | null>('modal')
const form = useTemplateRef<{ node?: { submit: () => void } } | null>('form')
const saving = ref(false)

const isEditing = computed(() => Boolean(props.resource))
const currentPlanName = computed(() => (props.resource as Plan | undefined)?.metadata.name)
const config = computed(() => RESOURCE_CONFIGS[props.kind])
const title = computed(() =>
  isEditing.value
    ? t('settings.action.edit', { label: config.value.label })
    : t('settings.action.create', { label: config.value.label }),
)

const formData = ref<SettingsFormData>(
  props.kind !== 'Plan' && props.resource
    ? toSettingsForm(props.resource)
    : createEmptySettingsForm(),
)
const planForm = ref<PlanFormData>(
  props.kind === 'Plan' && props.resource
    ? toPlanForm(props.resource as Plan)
    : createEmptyPlanForm(props.provider?.metadata.name || ''),
)

function submitForm() {
  form.value?.node?.submit()
}

function validateForm(): boolean {
  if (props.kind === 'Plan') {
    const data = planForm.value
    if (!data.name.trim()) {
      Toast.error(t('plan.validation.name_required'))
      return false
    }
    if (data.prices.length === 0) {
      Toast.error(t('plan.validation.billing_cycle_required'))
      return false
    }
    for (const price of data.prices) {
      const amount = normalizeAmount(price.standardPrice)
      if (amount !== undefined && amount < 0) {
        Toast.error(t('plan.validation.standard_price_negative'))
        return false
      }
      if (price.billingCycle === 'custom') {
        const interval = normalizeAmount(price.customInterval)
        if (interval === undefined || !Number.isInteger(interval) || interval <= 0) {
          Toast.error(t('plan.validation.custom_interval_invalid'))
          return false
        }
      }
    }
    return true
  }

  const visibility = SETTINGS_FIELD_VISIBILITY[props.kind]
  const data = formData.value
  if (visibility.name && !data.name.trim()) {
    Toast.error(t('common.validation.name_required'))
    return false
  }
  if (visibility.displayName && !data.displayName.trim()) {
    Toast.error(t('common.validation.display_name_required'))
    return false
  }
  return true
}

async function handleSubmit() {
  if (saving.value || !validateForm()) {
    return
  }
  saving.value = true
  try {
    if (props.kind === 'Plan') {
      await savePlanSettings(props.resource as Plan | undefined, planForm.value)
    } else {
      await saveSettingsResource(
        props.kind,
        props.resource as Exclude<Resource, Plan> | undefined,
        formData.value,
      )
    }
    Toast.success(
      isEditing.value
        ? t('settings.toast.updated', { label: config.value.label })
        : t('settings.toast.created', { label: config.value.label }),
    )
    emit('saved')
    modal.value?.close()
    emit('close')
  } catch {
    Toast.error(t('settings.error.save_failed', { label: config.value.label }))
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <EditingModal
    ref="modal"
    :title="title"
    :is-editing="isEditing"
    :saving="saving"
    :width="kind === 'Plan' ? 800 : 600"
    @submit="submitForm"
    @delete="emit('delete')"
    @close="emit('close')"
  >
    <FormKit
      :key="resource?.metadata.name || 'new'"
      id="subscription-settings-form"
      ref="form"
      type="form"
      :config="{ validationVisibility: 'submit' }"
      @submit="handleSubmit"
    >
      <PlanSettingsFields
        v-if="kind === 'Plan'"
        v-model="planForm"
        :provider="provider"
        :current-plan-name="currentPlanName"
      />
      <SettingsFormFields v-else v-model="formData" :kind="kind" />
    </FormKit>
  </EditingModal>
</template>
