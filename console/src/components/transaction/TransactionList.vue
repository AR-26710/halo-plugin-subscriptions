<script setup lang="ts">
import ListCardShell from '@/components/shared/ListCardShell.vue'
import { transactionStatusLabel, transactionTypeLabel, priceTypeLabel } from '@/domain/transaction'
import { t } from '@/locales'
import { formatAmount } from '@/utils/amount'
import { formatDateTime } from '@/utils/date'
import { VEntity, VEntityContainer, VEntityField, VDropdownItem } from '@halo-dev/components'
import type { ReferenceNameMaps } from '@/domain/references'
import { referenceLabel } from '@/domain/references'
import type { Transaction } from '@/api/generated'

withDefaults(
  defineProps<{
    /** 当前页交易记录，排序与分页由后端完成。 */
    transactions: Transaction[]
    total: number
    page: number
    size: number
    names: ReferenceNameMaps
    loading?: boolean
    emptyMessage?: string
  }>(),
  { loading: false },
)

const emit = defineEmits<{
  (event: 'edit', transaction: Transaction): void
  (event: 'delete', transaction: Transaction): void
  (event: 'update:page', value: number): void
  (event: 'update:size', value: number): void
}>()

/** 价格类型并入金额列描述，减少行内字段数量。 */
function amountDescription(transaction: Transaction): string {
  const base = transaction.spec.transactionType === 'charge' ? t('transaction.fields.paid') : t('common.fields.amount')
  return transaction.spec.priceType
    ? `${base} · ${priceTypeLabel(transaction.spec.priceType)}`
    : base
}

function statusClass(status?: string): string {
  switch (status) {
    case 'completed':
      return 'status-completed'
    case 'refunded':
    case 'partially_refunded':
      return 'status-refund'
    case 'failed':
    case 'cancelled':
      return 'status-failed'
    default:
      return ''
  }
}
</script>

<template>
  <ListCardShell
    :title="t('subscription.detail.transaction_history')"
    :items="transactions"
    :total="total"
    :page="page"
    :size="size"
    :loading="loading"
    :empty-message="emptyMessage ?? t('transaction.empty.title')"
    :unit="t('common.units.items')"
    @update:page="emit('update:page', $event)"
    @update:size="emit('update:size', $event)"
  >
    <template #actions>
      <slot name="actions" />
    </template>

    <template #default="{ items }">
      <VEntityContainer class="detail-list pb-1">
        <VEntity v-for="tx in items" :key="tx.metadata.name">
          <template #start>
            <div class="lead flex items-center gap-3 min-w-0">
              <span class="type-badge shrink-0 px-2 py-0.5 rounded-3xl">{{ transactionTypeLabel(tx.spec.transactionType) }}</span>
              <VEntityField
                :title="tx.spec.name"
                :description="tx.spec.description || formatDateTime(tx.spec.transactionTime)"
                max-width="20rem"
              />
            </div>
          </template>
          <template #end>
            <div class="row-fields flex-1 min-w-0 grid items-start">
              <VEntityField
                :title="formatAmount(tx.spec.actualAmount, tx.spec.currency)"
                :description="amountDescription(tx)"
                class="amount-field"
              />
              <VEntityField
                :title="referenceLabel(names.paymentMethods, tx.spec.paymentMethod, '—')"
                :description="t('resource.payment_method')"
              />
              <VEntityField
                :title="formatDateTime(tx.spec.transactionTime)"
                :description="t('transaction.fields.time')"
              />
              <VEntityField
                :title="transactionStatusLabel(tx.spec.status)"
                :description="t('common.fields.status')"
                :class="statusClass(tx.spec.status)"
              />
            </div>
          </template>

          <template #dropdownItems>
            <VDropdownItem @click="emit('edit', tx)">{{ t('common.actions.edit') }}</VDropdownItem>
            <VDropdownItem color="danger" @click="emit('delete', tx)">{{ t('common.actions.delete') }}</VDropdownItem>
          </template>
        </VEntity>
      </VEntityContainer>
    </template>
  </ListCardShell>
</template>

<style scoped>
/* 同 EntitlementPeriodList：VEntityContainer 铺满卡片宽度，行间 divide-y 分隔。 */
/* pb-1 已迁移至模板 */
.detail-list {
}

.detail-list :deep(.entity-start-wrapper) {
  width: 40%;
}

.detail-list :deep(.entity-end-wrapper) {
  width: 60%;
}

/* 主信息区：类型徽章 + 名称/描述。 */
/* flex items-center gap-3 min-w-0 已迁移至模板 */
.lead {
}

/* shrink-0 px-2 py-0.5 rounded-3xl 已迁移至模板 */
.type-badge {
  background-color: var(--ui-color-surface-muted);
  color: var(--ui-color-foreground-secondary);
  font-size: 0.7rem;
  font-weight: 500;
  white-space: nowrap;
}

/* 右侧字段列：固定列宽的表格化布局，列间对齐，铺满行宽不留白。 */
/* flex-1 min-w-0 grid items-start 已迁移至模板 */
.row-fields {
  gap: 0.25rem 1rem; /* 非 Tailwind scale 值 */
}

.row-fields--transactions {
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) minmax(0, 1.4fr) minmax(0, 0.9fr);
}

@media (max-width: 48rem) {
  .row-fields--transactions {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.amount-field :deep(.entity-field-title) {
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}

.status-completed :deep(.entity-field-title) {
  color: var(--ui-color-success-strong);
}

.status-refund :deep(.entity-field-title) {
  color: var(--ui-color-warning-strong);
}

.status-failed :deep(.entity-field-title) {
  color: var(--ui-color-danger-strong);
}
</style>
