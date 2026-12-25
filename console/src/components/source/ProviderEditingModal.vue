<script setup lang="ts">
import { providerApiClient } from '@/api'
import type { Provider, ProviderSpec } from '@/api/generated'
import EditingModal from '@/components/shared/EditingModal.vue'
import IconField from '@/components/shared/IconField.vue'
import { t } from '@/locales'
import { Toast } from '@halo-dev/components'
import { computed, ref, useTemplateRef } from 'vue'

const props = defineProps<{
  provider?: Provider
}>()

const emit = defineEmits<{
  (event: 'saved', provider: Provider, created: boolean): void
  (event: 'close'): void
}>()

const modal = useTemplateRef<InstanceType<typeof EditingModal> | null>('modal')
const form = useTemplateRef<{ node?: { submit: () => void } } | null>('form')
const saving = ref(false)
const isEditing = computed(() => Boolean(props.provider))
const title = computed(() => (isEditing.value ? t('provider.action.edit') : t('provider.action.create')))
const formData = ref<ProviderSpec>({
  displayName: props.provider?.spec.displayName || '',
  website: props.provider?.spec.website || '',
  iconImage: props.provider?.spec.iconImage || '',
  description: props.provider?.spec.description || '',
})

function submitForm() {
  form.value?.node?.submit()
}

async function handleSubmit() {
  if (saving.value) return

  const displayName = formData.value.displayName.trim()
  if (!displayName) {
    Toast.error(t('common.validation.display_name_required'))
    return
  }

  const spec: ProviderSpec = {
    displayName,
    website: formData.value.website?.trim() || undefined,
    iconImage: formData.value.iconImage?.trim() || undefined,
    description: formData.value.description?.trim() || undefined,
  }

  saving.value = true
  try {
    const { data } = props.provider
      ? await providerApiClient.updateProvider({
          name: props.provider.metadata.name,
          provider: {
            ...props.provider,
            spec,
          },
        })
      : await providerApiClient.createProvider({
          provider: {
            apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
            kind: 'Provider',
            metadata: {
              generateName: 'provider-',
              name: '',
            },
            spec,
          },
        })

    Toast.success(isEditing.value ? t('provider.toast.updated') : t('provider.toast.created'))
    emit('saved', data, !isEditing.value)
    modal.value?.close()
    emit('close')
  } catch {
    Toast.error(isEditing.value ? t('provider.error.update_failed') : t('provider.error.create_failed'))
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <EditingModal
    ref="modal"
    :title="title"
    :saving="saving"
    @submit="submitForm"
    @close="emit('close')"
  >
    <FormKit
      id="subscription-provider-form"
      ref="form"
      type="form"
      :config="{ validationVisibility: 'submit' }"
      @submit="handleSubmit"
    >
      <FormKit
        v-model="formData.displayName"
        type="text"
        name="displayName"
        :label="t('common.fields.display_name')"
        :placeholder="t('provider.form.name_placeholder')"
        validation="required"
        :validation-messages="{ required: t('common.validation.display_name_required') }"
      />
      <FormKit
        v-model="formData.website"
        type="url"
        name="website"
        :label="t('provider.fields.website')"
        placeholder="https://example.com"
      />
      <IconField
        :image-value="formData.iconImage || ''"
        :label="t('provider.fields.icon')"
        @update:image-value="formData.iconImage = $event"
      />
      <FormKit
        v-model="formData.description"
        type="textarea"
        name="description"
        :label="t('common.fields.description')"
        rows="4"
        auto-height
      />
    </FormKit>
  </EditingModal>
</template>
