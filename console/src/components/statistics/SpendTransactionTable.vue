<script setup lang="ts">
import { transactionStatusLabel } from '@/domain/transaction'
import { t } from '@/locales'
import { VButton, VEmpty, VPagination } from '@halo-dev/components'
import { formatAmount } from '@/utils/amount'
import type { TransactionRow } from './types'

withDefaults(
  defineProps<{
    /** 当前页明细数据，筛选、排序与分页均由后端完成。 */
    rows: readonly TransactionRow[]
    total: number
    page: number
    size: number
    loading?: boolean
    error?: boolean
  }>(),
  { loading: false, error: false },
)

const emit = defineEmits<{
  (event: 'retry'): void
  (event: 'update:page', value: number): void
  (event: 'update:size', value: number): void
}>()

const sizeOptions = [10, 20, 50]

function handlePageChange(value: number) {
  emit('update:page', value)
}

function handleSizeChange(value: number) {
  emit('update:size', value)
}

function statusClass(status?: string): string {
  switch (status) {
    case 'completed':
      return 'is-success'
    case 'refunded':
    case 'partially_refunded':
      return 'is-info'
    case 'pending':
    case 'processing':
      return 'is-warning'
    case 'failed':
    case 'cancelled':
      return 'is-danger'
    default:
      return 'is-neutral'
  }
}
</script>

<template>
  <div class="stat-table-wrap min-w-0">
    <div v-if="error" class="stat-table-error flex items-center justify-center gap-3">
      <span>{{ t('statistics.table.error.load_failed') }}</span>
      <VButton size="sm" @click="emit('retry')">{{ t('common.actions.retry') }}</VButton>
    </div>
    <VEmpty
      v-else-if="!loading && !rows.length"
      :title="t('statistics.table.empty')"
      :message="t('statistics.table.empty.description')"
    />
    <template v-else>
      <div class="stat-table-scroll">
        <table class="stat-table w-full">
          <thead>
            <tr>
              <th>{{ t('common.fields.time') }}</th>
              <th>{{ t('statistics.table.column.transaction') }}</th>
              <th class="col-subscription">{{ t('subscription.noun') }}</th>
              <th class="col-provider">{{ t('provider.noun') }}</th>
              <th class="col-type">{{ t('common.fields.type') }}</th>
              <th class="numeric">{{ t('common.fields.amount') }}</th>
              <th>{{ t('common.fields.status') }}</th>
            </tr>
          </thead>
          <tbody v-if="loading">
            <tr v-for="index in 5" :key="index" aria-hidden="true">
              <td colspan="7"><div class="stat-skel-bar"></div></td>
            </tr>
          </tbody>
          <tbody v-else>
            <tr v-for="row in rows" :key="row.id" class="stat-table-row">
              <td class="stat-table-time">{{ row.time }}</td>
              <td class="stat-ellipsis stat-strong" :title="row.name">{{ row.name }}</td>
              <td class="col-subscription stat-ellipsis" :title="row.subscription">
                {{ row.subscription }}
              </td>
              <td class="col-provider stat-ellipsis" :title="row.provider">{{ row.provider }}</td>
              <td class="col-type">{{ row.type }}</td>
              <td class="numeric" :class="{ 'is-refund': (row.amount ?? 0) < 0 }">
                {{ formatAmount(row.amount, row.currency) }}
              </td>
              <td>
                <span class="stat-status inline-flex items-center" :class="statusClass(row.status)">
                  {{ transactionStatusLabel(row.status) }}
                </span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-if="!loading" class="stat-table-footer flex items-center justify-between gap-3">
        <span>{{ t('common.list.total_items', { count: total }) }}</span>
        <VPagination
          v-if="total > 0"
          :page="page"
          :size="size"
          :total="total"
          :size-options="sizeOptions"
          :show-total="false"
          :size-label="t('common.pagination.items_per_page')"
          @update:page="handlePageChange"
          @update:size="handleSizeChange"
        />
      </div>
    </template>
  </div>
</template>

<style scoped>
.stat-table-wrap {
  /* min-width: 0 已迁移至模板 min-w-0 */
}
.stat-table-scroll {
  overflow-x: auto;
}
.stat-table {
  /* width: 100% 已迁移至模板 w-full */
  border-collapse: collapse;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}
.stat-table th {
  padding: 7px 9px 6px;
  border-bottom: 1px solid var(--ui-color-border);
  background: var(--ui-color-surface-hover-subtle);
  color: var(--ui-color-foreground-muted);
  font-size: 10.5px;
  font-weight: 600;
  letter-spacing: 0.04em;
  text-align: left;
  white-space: nowrap;
}
.stat-table td {
  padding: 6px 9px;
  border-top: 1px solid var(--ui-color-border);
  color: var(--ui-color-foreground-secondary);
  white-space: nowrap;
}
.stat-table tbody:first-of-type td {
  border-top: 0;
}
.stat-table .numeric {
  text-align: right;
}
.stat-table-row:hover {
  background: var(--ui-color-surface-hover-subtle);
}
.stat-table-time {
  color: var(--ui-color-foreground-muted);
}
.stat-ellipsis {
  max-width: 220px;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.stat-strong {
  color: var(--ui-color-foreground);
  font-weight: 500;
}
.stat-table .is-refund {
  color: var(--ui-color-success-strong);
}
.stat-status {
  /* display: inline-flex align-items: center 已迁移至模板 inline-flex items-center */
  padding: 2px 8px;
  border-radius: var(--ui-radius-3xl);
  font-size: 11px;
  font-weight: 500;
  white-space: nowrap;
}
.stat-status.is-success {
  background: var(--ui-color-success-soft);
  color: var(--ui-color-success-strong);
}
.stat-status.is-info {
  background: var(--ui-color-info-soft);
  color: var(--ui-color-info-strong);
}
.stat-status.is-warning {
  background: var(--ui-color-warning-soft);
  color: var(--ui-color-warning-strong);
}
.stat-status.is-danger {
  background: var(--ui-color-danger-soft);
  color: var(--ui-color-danger-strong);
}
.stat-status.is-neutral {
  background: var(--ui-color-surface-muted);
  color: var(--ui-color-foreground-secondary);
}
.stat-skel-bar {
  height: 14px;
  border-radius: var(--ui-radius-sm);
  background: var(--ui-color-surface-muted);
  animation: stat-skel-pulse 1.2s ease-in-out infinite;
}
.stat-table-error {
  /* display: flex align-items: center justify-content: center gap 已迁移至模板 flex items-center justify-center gap-3 */
  padding: 40px 0;
  color: var(--ui-color-foreground-muted);
  font-size: 13px;
}
.stat-table-footer {
  /* display: flex align-items: center justify-content: space-between gap 已迁移至模板 flex items-center justify-between gap-3 */
  padding: 14px 20px;
  color: var(--ui-color-foreground-subtle);
  font-size: 11px;
}
@keyframes stat-skel-pulse {
  50% {
    opacity: 0.5;
  }
}
@media (max-width: 1279px) {
  .col-provider {
    display: none;
  }
}
@media (max-width: 1023px) {
  .col-type {
    display: none;
  }
}
@media (max-width: 767px) {
  .col-subscription {
    display: none;
  }
  .stat-ellipsis {
    max-width: 140px;
  }
}
</style>
