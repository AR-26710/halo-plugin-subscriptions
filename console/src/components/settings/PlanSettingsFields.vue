<script setup lang="ts">
import { useSubscriptionReferences } from '@/composables/use-subscription-references'
import { BILLING_CYCLE_OPTIONS, CUSTOM_INTERVAL_UNIT_OPTIONS } from '@/domain/billing'
import { CURRENCY_OPTIONS } from '@/domain/currency'
import { toNameReferenceOptions, toReferenceOptions } from '@/domain/references'
import { PAYMENT_TYPE_OPTIONS, RENEWAL_TYPE_OPTIONS } from '@/domain/subscription'
import { createEmptyPlanPrice } from '@/domain/settings'
import type { PlanFormData } from '@/domain/settings'
import type { Provider } from '@/api/generated'
import { VAlert, VButton } from '@halo-dev/components'
import { computed, onMounted } from 'vue'

const data = defineModel<PlanFormData>({ required: true })

const props = defineProps<{
  provider?: Provider
  currentPlanName?: string
}>()

const {
  references,
  loading: referencesLoading,
  error: referencesError,
  loadReferences,
} = useSubscriptionReferences()

const providerOptions = computed(() => [
  { label: '未设置', value: '' },
  ...toNameReferenceOptions(
    references.value.providers,
    data.value.providerId,
    (provider) => provider.spec.displayName,
  ),
])

const categoryOptions = computed(() => [
  { label: '未设置', value: '' },
  ...toReferenceOptions(
    references.value.categories,
    data.value.categoryId,
    (category) => category.spec.displayName,
  ),
])

const modelOptions = computed(() => [
  { label: '未设置', value: '' },
  ...toReferenceOptions(
    references.value.models,
    data.value.modelId,
    (model) => model.spec.displayName,
  ),
])

const benefitTypeOptions = computed(() =>
  toReferenceOptions(
    references.value.benefitTypes,
    data.value.benefitTypes,
    (benefitType) => benefitType.spec.displayName,
  ),
)

const tagOptions = computed(() =>
  toReferenceOptions(references.value.tags, data.value.tags, (tag) => tag.spec.name),
)

/** 随附会员：同供应商下的其他套餐模板，避免引用自身。 */
const includedPlanOptions = computed(() =>
  toNameReferenceOptions(
    references.value.plans.filter(
      (plan) =>
        plan.metadata.name !== props.currentPlanName &&
        (!data.value.providerId || plan.spec.providerId === data.value.providerId),
    ),
    data.value.includedPlanIds,
    (plan) => plan.spec.name,
  ),
)

function retryReferences() {
  if (referencesLoading.value) {
    return
  }
  void loadReferences()
}

function addPrice() {
  data.value.prices.push(createEmptyPlanPrice())
}

function removePrice(index: number) {
  data.value.prices.splice(index, 1)
}

onMounted(() => {
  if (props.provider) {
    data.value.providerId = props.provider.metadata.name
  }
  void loadReferences()
})
</script>

<template>
  <VAlert v-if="referencesLoading" color="info" title="正在加载套餐配置" :closable="false" />
  <VAlert
    v-else-if="referencesError"
    color="danger"
    title="套餐配置加载失败"
    :description="referencesError"
    :closable="false"
  >
    <template #actions>
      <VButton size="sm" @click="retryReferences">重试</VButton>
    </template>
  </VAlert>

  <div class="form-grid form-grid--split">
    <FormKit
      v-model="data.name"
      type="text"
      name="planName"
      label="套餐名称"
      validation="required"
      maxlength="100"
      :validation-messages="{ required: '请填写套餐名称' }"
    />
    <FormKit
      v-if="!props.provider"
      v-model="data.providerId"
      type="select"
      name="planProviderId"
      label="供应商"
      :options="providerOptions"
      help="对应订阅来源，用于在订阅表单中按来源筛选套餐"
    />
  </div>

  <FormKit
    v-model="data.description"
    type="textarea"
    name="planDescription"
    label="套餐描述"
    rows="3"
    maxlength="1000"
  />

  <div class="form-grid form-grid--split">
    <FormKit
      v-model="data.categoryId"
      type="select"
      name="planCategoryId"
      label="业务分类"
      :options="categoryOptions"
    />
    <FormKit
      v-model="data.modelId"
      type="select"
      name="planModelId"
      label="商业模式"
      :options="modelOptions"
    />
  </div>

  <div class="form-grid form-grid--split">
    <FormKit
      v-model="data.benefitTypes"
      type="select"
      name="planBenefitTypes"
      label="权益类型"
      :options="benefitTypeOptions"
      multiple
      help="可多选"
    />

    <FormKit
      v-model="data.tags"
      type="select"
      name="planTags"
      label="套餐标签"
      :options="tagOptions"
      multiple
      help="可多选"
    />
  </div>

  <div class="form-grid form-grid--split">
    <FormKit
      v-model="data.currency"
      type="select"
      name="planCurrency"
      label="币种"
      :options="CURRENCY_OPTIONS"
    />
    <FormKit
      v-model="data.renewalType"
      type="select"
      name="planRenewalType"
      label="续费机制"
      :options="RENEWAL_TYPE_OPTIONS"
    />
  </div>

  <section class="price-section">
    <div class="price-section__header flex flex-wrap items-start justify-between gap-3">
      <div>
        <span class="price-section__title">计费周期与价格</span>
        <p class="price-section__hint">
          同一套餐可配置多个计费周期，添加权益周期时按周期选用，无需为每个周期单独创建模板。
        </p>
      </div>
      <VButton size="sm" color="neutral" variant="solid" @click="addPrice">添加计费周期</VButton>
    </div>

    <p v-if="data.prices.length === 0" class="price-section__empty">
      还没有计费周期，请至少添加一个。
    </p>

    <div v-for="(price, index) in data.prices" :key="index" class="price-row">
      <div class="price-row__fields grid items-start gap-3">
        <FormKit
          v-model="price.billingCycle"
          type="select"
          :name="`planPriceCycle-${index}`"
          label="计费周期"
          :options="BILLING_CYCLE_OPTIONS"
        />
        <FormKit
          v-model="price.standardPrice"
          type="number"
          :name="`planPriceAmount-${index}`"
          label="标准价格（参考）"
          placeholder="未记录"
          min="0"
          step="0.01"
        />
      </div>
      <div v-if="price.billingCycle === 'custom'" class="price-row__fields grid items-start gap-3">
        <FormKit
          v-model="price.customInterval"
          type="number"
          :name="`planPriceInterval-${index}`"
          label="自定义周期数值"
          min="1"
          step="1"
        />
        <FormKit
          v-model="price.customIntervalUnit"
          type="select"
          :name="`planPriceIntervalUnit-${index}`"
          label="自定义周期单位"
          :options="CUSTOM_INTERVAL_UNIT_OPTIONS"
        />
      </div>
      <VButton size="sm" color="neutral" variant="solid" class="price-row__remove" @click="removePrice(index)">
        移除
      </VButton>
    </div>
  </section>

  <div class="form-grid form-grid--split">
    <FormKit
      v-model="data.paymentType"
      type="select"
      name="planPaymentType"
      label="付款机制"
      :options="PAYMENT_TYPE_OPTIONS"
    />
    <FormKit
      v-model="data.tierOrder"
      type="text"
      name="planTierOrder"
      label="会员等级顺序"
      maxlength="50"
      placeholder="例如：1"
      help="用于会员等级排序，数字越小越靠前"
    />
  </div>

  <FormKit
    v-model="data.includedPlanIds"
    type="select"
    name="planIncludedPlanIds"
    label="随附会员"
    :options="includedPlanOptions"
    multiple
    :disabled="includedPlanOptions.length === 0"
    help="开通该套餐时会自动生成这些会员的权益周期，例如大会员随附超级会员与豪华黄钻"
  />

  <div class="plan-switches flex flex-wrap items-center py-4">
    <FormKit
      v-model="data.isMembershipTier"
      type="checkbox"
      name="planIsMembershipTier"
      label="作为会员等级"
    />
    <FormKit v-model="data.isActive" type="checkbox" name="planIsActive" label="当前有效" />
  </div>
</template>

<style scoped>
.plan-switches {
  /* display: flex flex-wrap align-items padding-block 已迁移至模板 flex flex-wrap items-center py-4 */
  gap: 0.5rem 1.5rem;
}

/*
 * 同两列栅格的问题：Halo 主题给每个字段加了 `py-4 first:pt-0 last:pb-0`，
 * 横排时第二个字段不是 first-child，顶部会多出 16px 导致与第一个错位。
 */
.plan-switches > :deep(.formkit-outer) {
  padding-block: 0;
}

.price-section {
  padding-top: 0.75rem;
  border-top: 1px solid var(--ui-color-border);
}

.price-section__header {
  /* display: flex flex-wrap align-items justify-content gap 已迁移至模板 flex flex-wrap items-start justify-between gap-3 */
}

.price-section__title {
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
  font-weight: 600;
}

.price-section__hint {
  margin: 0.25rem 0 0;
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.price-section__empty {
  margin: 0.75rem 0 0;
  color: var(--ui-color-foreground-subtle);
  font-size: 0.8125rem;
}

.price-row {
  margin-top: 0.75rem;
  padding: 0.75rem;
  border: 1px solid var(--ui-color-border);
  border-radius: var(--ui-radius-md);
  background-color: var(--ui-color-surface-hover-subtle);
}

.price-row__fields {
  /* display: grid align-items gap 已迁移至模板 grid items-start gap-3 */
  grid-template-columns: minmax(0, 1fr);
}

.price-row__remove {
  margin-top: 0.5rem;
}

@container (min-width: 40rem) {
  .price-row__fields {
    grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  }

  /* 主题的 py-4 + first:pt-0 会让右列字段比左列下沉 16px，这里恢复对称内边距 */
  .price-row__fields > :deep(.formkit-outer) {
    padding-block: 1rem;
  }
}
</style>
