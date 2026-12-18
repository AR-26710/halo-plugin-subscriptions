<script setup lang="ts">
import { accountApiClient } from '@/api'
import { fetchReferences } from '@/api/console'
import type { Account, AccountSpec, Provider } from '@/api/generated'
import EditingModal from '@/components/shared/EditingModal.vue'
import IconField from '@/components/shared/IconField.vue'
import { CURRENCY_OPTIONS } from '@/domain/currency'
import { excludeDeletingResources } from '@/domain/references'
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
const title = computed(() => (isEditing.value ? '编辑平台账户' : '新增平台账户'))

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
  { label: '请选择供应商', value: '' },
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
    loadError.value = '供应商列表加载失败，请重试。'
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
    Toast.error('请填写账户显示名称')
    return
  }
  if (!formData.value.providerId) {
    Toast.error('请选择所属供应商')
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

    Toast.success(isEditing.value ? '账户已更新' : '账户已创建')
    emit('saved', data, !isEditing.value)
    modal.value?.close()
    emit('close')
  } catch {
    Toast.error(isEditing.value ? '账户更新失败，请重试。' : '账户创建失败，请重试。')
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
        label="显示名称"
        placeholder="例如：我的主账号"
        validation="required"
        :validation-messages="{ required: '请填写账户显示名称' }"
        maxlength="100"
      />

      <FormKit
        v-model="formData.providerId"
        type="select"
        name="providerId"
        label="所属供应商"
        :options="providerOptions"
        :disabled="loadingProviders || providers.length === 0"
        :help="
          providers.length === 0 && !loadingProviders
            ? '暂无供应商，请先在来源配置中创建。'
            : '选择该账户所属的订阅服务供应商'
        "
        validation="required"
        :validation-messages="{ required: '请选择所属供应商' }"
      />

      <FormKit
        v-model="formData.accountIdentifier"
        type="text"
        name="accountIdentifier"
        label="账户标识"
        placeholder="例如：user@example.com 或 13800000000"
        help="平台账户标识，如邮箱、手机号、用户名或用户 ID"
        maxlength="200"
      />

      <IconField
        :image-value="formData.avatarImage || ''"
        name="avatarImage"
        label="账户头像"
        help="可上传或从附件库选择头像图片。"
        @update:image-value="formData.avatarImage = $event"
      />

      <FormKit
        v-model="formData.profileUrl"
        type="url"
        name="profileUrl"
        label="个人主页"
        placeholder="https://platform.com/user/xxx"
        maxlength="500"
      />

      <FormKit
        v-model="formData.description"
        type="textarea"
        name="description"
        label="描述"
        rows="3"
        auto-height
        maxlength="1000"
      />

      <FormKit
        v-model="formData.defaultPaymentMethod"
        type="text"
        name="defaultPaymentMethod"
        label="默认付款方式"
        placeholder="例如：支付宝 / 微信支付"
        maxlength="64"
      />

      <FormKit
        v-model="formData.defaultPaymentAccount"
        type="text"
        name="defaultPaymentAccount"
        label="默认付款账户备注"
        placeholder="例如：招商信用卡"
        maxlength="200"
      />

      <FormKit
        v-model="formData.defaultCurrency"
        type="select"
        name="defaultCurrency"
        label="默认币种"
        :options="CURRENCY_OPTIONS"
      />

      <FormKit
        v-model="formData.tags"
        type="tags"
        name="tags"
        label="标签"
        placeholder="按回车添加标签"
      />

      <FormKit
        v-model="formData.notes"
        type="textarea"
        name="notes"
        label="备注"
        rows="3"
        auto-height
        maxlength="2000"
      />
    </FormKit>
  </EditingModal>
</template>
