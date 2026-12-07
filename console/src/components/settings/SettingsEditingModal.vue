<script setup lang="ts">
import { savePlanSettings, saveSettingsResource } from '@/api/settings'
import EditingModal from '@/components/shared/EditingModal.vue'
import {
  RESOURCE_CONFIGS,
  SETTINGS_FIELD_VISIBILITY,
  createEmptyPlanForm,
  createEmptySettingsForm,
  normalizeAmount,
  toPlanForm,
  toSettingsForm,
} from '@/domain/settings'
import type { PlanFormData, Resource, SettingsFormData, SettingsKind } from '@/domain/settings'
import type { Plan, Provider } from '@/api/generated'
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
const title = computed(() => `${isEditing.value ? '编辑' : '新增'}${config.value.label}`)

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
      Toast.error('请填写套餐名称')
      return false
    }
    if (data.prices.length === 0) {
      Toast.error('请至少添加一个计费周期')
      return false
    }
    for (const price of data.prices) {
      const amount = normalizeAmount(price.standardPrice)
      if (amount !== undefined && amount < 0) {
        Toast.error('标准价格不能小于 0')
        return false
      }
      if (price.billingCycle === 'custom') {
        const interval = normalizeAmount(price.customInterval)
        if (interval === undefined || !Number.isInteger(interval) || interval <= 0) {
          Toast.error('自定义计费周期需填写大于 0 的整数')
          return false
        }
      }
    }
    return true
  }

  const visibility = SETTINGS_FIELD_VISIBILITY[props.kind]
  const data = formData.value
  if (visibility.name && !data.name.trim()) {
    Toast.error('请填写名称')
    return false
  }
  if (visibility.displayName && !data.displayName.trim()) {
    Toast.error('请填写显示名称')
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
    Toast.success(`${config.value.label}已${isEditing.value ? '更新' : '创建'}`)
    emit('saved')
    modal.value?.close()
    emit('close')
  } catch {
    Toast.error(`${config.value.label}保存失败，请稍后重试。`)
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
