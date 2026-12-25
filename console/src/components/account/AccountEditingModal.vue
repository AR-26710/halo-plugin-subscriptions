<script setup lang="ts">
import { accountApiClient } from '@/api'
import { fetchReferences } from '@/api/console'
import type { Account, AccountSpec, Provider } from '@/api/generated'
import EditingModal from '@/components/shared/EditingModal.vue'
import IconField from '@/components/shared/IconField.vue'
import { CURRENCY_OPTIONS } from '@/domain/currency'
import { excludeDeletingResources } from '@/domain/references'
import { t } from '@/locales'
import { VAlert } from '@halo-dev/components'
import { Toast } from '@halo-dev/components'
import { computed, onMounted, ref, useTemplateRef } from 'vue'

const props = defineProps<{
  account?: Account
  preselectedProviderId?: string
}>()

const emit = defineEmits<{
  (event: 'saved', account: Account, created: boolean): void
  (event: 'close'): void
}>()

const modal = useTemplateRef<InstanceType<typeof EditingModal> | null>('modal')
const form = useTemplateRef<{ node?: { submit: () => void } } | null>('form')
const saving = ref(false)
const loadingProviders = ref(false)
const loadError = ref('')
const providers = ref<Provider[]>([])

const isEditing = computed(() => Boolean(props.account))
const title = computed(() => (isEditing.value ? t('account.action.edit') : t('account.action.create')))

function defaultFormData(): AccountSpec {
  return {
    name: '',
    providerId: props.preselectedProviderId || '',
    accountIdentifier: '',
    avatarImage: '',
    profileUrl: '',
    description: '',
    defaultPaymentMethod: '',
    defaultPaymentAccount: '',
    defaultCurrency: 'CNY',
    tags: [],
    notes: '',
  }
}

const formData = ref<AccountSpec>({
  ...defaultFormData(),
  ...props.account?.spec,
})

const providerOptions = computed(() => [
  { label: t('account.form.provider_placeholder'), value: '' },
  ...providers.value.map((p) => ({
    label: p.spec.displayName,
    value: p.metadata.name,
  })),
])

async function loadProviders() {
  loadingProviders.value = true
  loadError.value = ''
  try {
    const payload = await fetchReferences()
    providers.value = excludeDeletingResources(payload.providers)
  } catch {
    loadError.value = t('account.error.providers_load_failed')
  } finally {
    loadingProviders.value = false
  }
}

function submitForm() {
  form.value?.node?.submit()
}

async function handleSubmit() {
  if (saving.value) return

  const name = formData.value.name.trim()
  if (!name) {
    Toast.error(t('account.validation.display_name_required'))
    return
  }
  if (!formData.value.providerId) {
    Toast.error(t('account.validation.provider_required'))
    return
  }

  const spec: AccountSpec = {
    name,
    providerId: formData.value.providerId,
    accountIdentifier: formData.value.accountIdentifier?.trim() || undefined,
    avatarImage: formData.value.avatarImage?.trim() || undefined,
    profileUrl: formData.value.profileUrl?.trim() || undefined,
    description: formData.value.description?.trim() || undefined,
    defaultPaymentMethod: formData.value.defaultPaymentMethod?.trim() || undefined,
    defaultPaymentAccount: formData.value.defaultPaymentAccount?.trim() || undefined,
    defaultCurrency: formData.value.defaultCurrency || 'CNY',
    tags: formData.value.tags?.filter((t) => t && t.trim()),
    notes: formData.value.notes?.trim() || undefined,
  }

  saving.value = true
  try {
    const { data } = props.account
      ? await accountApiClient.updateAccount({
          name: props.account.metadata.name,
          account: {
            ...props.account,
            spec,
          },
        })
      : await accountApiClient.createAccount({
          account: {
            apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
            kind: 'Account',
            metadata: {
              generateName: 'account-',
              name: '',
            },
            spec,
          },
        })

    Toast.success(isEditing.value ? t('account.toast.updated') : t('account.toast.created'))
    emit('saved', data, !isEditing.value)
    modal.value?.close()
    emit('close')
  } catch {
    Toast.error(isEditing.value ? t('account.error.update_failed') : t('account.error.create_failed'))
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  void loadProviders()
})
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
      id="subscription-account-form"
      ref="form"
      type="form"
      :config="{ validationVisibility: 'submit' }"
      @submit="handleSubmit"
    >
      <VAlert
        v-if="loadError"
        color="danger"
        :title="loadError"
        :closable="false"
        size="sm"
        style="margin-bottom: 0.75rem"
      />

      <FormKit
        v-model="formData.name"
        type="text"
        name="name"
        :label="t('common.fields.display_name')"
        :placeholder="t('account.form.display_name_placeholder')"
        validation="required"
        :validation-messages="{ required: t('account.validation.display_name_required') }"
        maxlength="100"
      />

      <FormKit
        v-model="formData.providerId"
        type="select"
        name="providerId"
        :label="t('account.fields.provider')"
        :options="providerOptions"
        :disabled="loadingProviders || providers.length === 0"
        :help="
          providers.length === 0 && !loadingProviders
            ? t('account.form.provider_empty')
            : t('account.form.provider_help')
        "
        validation="required"
        :validation-messages="{ required: t('account.validation.provider_required') }"
      />

      <FormKit
        v-model="formData.accountIdentifier"
        type="text"
        name="accountIdentifier"
        :label="t('account.fields.identifier')"
        :placeholder="t('account.form.identifier_placeholder')"
        :help="t('account.form.identifier_help')"
        maxlength="200"
      />

      <IconField
        :image-value="formData.avatarImage || ''"
        name="avatarImage"
        :label="t('account.fields.avatar')"
        :help="t('account.form.avatar_help')"
        @update:image-value="formData.avatarImage = $event"
      />

      <FormKit
        v-model="formData.profileUrl"
        type="url"
        name="profileUrl"
        :label="t('account.fields.profile_url')"
        placeholder="https://platform.com/user/xxx"
        maxlength="500"
      />

      <FormKit
        v-model="formData.description"
        type="textarea"
        name="description"
        :label="t('common.fields.description')"
        rows="3"
        auto-height
        maxlength="1000"
      />

      <FormKit
        v-model="formData.defaultPaymentMethod"
        type="text"
        name="defaultPaymentMethod"
        :label="t('account.fields.default_payment_method')"
        :placeholder="t('account.form.payment_account_placeholder')"
        maxlength="64"
      />

      <FormKit
        v-model="formData.defaultPaymentAccount"
        type="text"
        name="defaultPaymentAccount"
        :label="t('account.fields.payment_account_note')"
        :placeholder="t('account.form.payment_note_placeholder')"
        maxlength="200"
      />

      <FormKit
        v-model="formData.defaultCurrency"
        type="select"
        name="defaultCurrency"
        :label="t('account.fields.default_currency')"
        :options="CURRENCY_OPTIONS"
      />

      <FormKit
        v-model="formData.tags"
        type="tags"
        name="tags"
        :label="t('resource.tag')"
        :placeholder="t('common.form.tags_placeholder')"
      />

      <FormKit
        v-model="formData.notes"
        type="textarea"
        name="notes"
        :label="t('common.fields.notes')"
        rows="3"
        auto-height
        maxlength="2000"
      />
    </FormKit>
  </EditingModal>
</template>
