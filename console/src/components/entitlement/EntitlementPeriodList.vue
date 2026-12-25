<script setup lang="ts">
import ListCardShell from '@/components/shared/ListCardShell.vue'
import {
  periodTypeLabel,
  periodSourceLabel,
  entitlementStatusLabel,
  effectiveEntitlementStatus,
} from '@/domain/transaction'
import { planLabel } from '@/domain/references'
import type { ReferenceNameMaps } from '@/domain/references'
import { t } from '@/locales'
import { VEntity, VEntityContainer, VEntityField, VDropdownItem } from '@halo-dev/components'
import type { EntitlementPeriod } from '@/api/generated'
import { formatDate } from '@/utils/date'
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    /** 当前页权益周期，排序与分页由后端完成。 */
    periods: EntitlementPeriod[]
    total: number
    page: number
    size: number
    names?: ReferenceNameMaps
    loading?: boolean
    emptyMessage?: string
  }>(),
  { loading: false },
)

const resolvedEmptyMessage = computed(() => props.emptyMessage ?? t('entitlement.empty.title'))

const planNames = computed(() => props.names?.plans ?? new Map<string, string>())

const emit = defineEmits<{
  (event: 'edit', period: EntitlementPeriod): void
  (event: 'delete', period: EntitlementPeriod): void
  (event: 'update:page', value: number): void
  (event: 'update:size', value: number): void
}>()

/** 起止同年时省略结束日期的年份，缩短有效期列的展示宽度。 */
function formatDateRange(start?: string, end?: string): string {
  const s = formatDate(start)
  const e = formatDate(end)
  if (s === '—') return e
  if (e === '—') return s
  const sameYear = Boolean(
    start && end && new Date(start).getFullYear() === new Date(end).getFullYear(),
  )
  return sameYear ? `${s} – ${e.replace(/^\d{4}-/, '')}` : `${s} – ${e}`
}

function calcDays(start?: string, end?: string): number | null {
  if (!start || !end) return null
  try {
    const ms = new Date(end).getTime() - new Date(start).getTime()
    return Math.round(ms / (1000 * 60 * 60 * 24))
  } catch {
    return null
  }
}

function planTitle(period: EntitlementPeriod): string {
  return period.spec.planId ? planLabel(planNames.value, period.spec.planId, '—') : '—'
}

/** 会员等级并入套餐列描述，减少行内字段数量。 */
function planDescription(period: EntitlementPeriod): string {
  const tier = period.spec.membershipTier
  return tier ? t('entitlement.fields.plan_with_tier', { tier }) : t('entitlement.fields.plan')
}

/** 时长并入有效期列描述。 */
function rangeDescription(period: EntitlementPeriod): string {
  const days = calcDays(period.spec.startDate, period.spec.endDate)
  return days !== null ? t('entitlement.fields.validity_with_days', { days }) : t('entitlement.fields.validity')
}

/**
 * 展示用状态：时间不在有效期内时按已过期处理，不依赖后端状态落库时机。
 */
function displayStatus(period: EntitlementPeriod): string | undefined {
  return effectiveEntitlementStatus(period.spec)
}

function statusClass(status?: string): string {
  switch (status) {
    case 'active':
      return 'status-active'
    case 'expired':
      return 'status-expired'
    case 'pending':
      return 'status-pending'
    case 'revoked':
    case 'paused':
      return 'status-inactive'
    default:
      return ''
  }
}
</script>

<template>
  <ListCardShell
    :title="t('entitlement.noun')"
    :items="periods"
    :total="total"
    :page="page"
    :size="size"
    :loading="loading"
    :empty-message="resolvedEmptyMessage"
    :unit="t('common.units.count')"
    @update:page="emit('update:page', $event)"
    @update:size="emit('update:size', $event)"
  >
    <template #actions>
      <slot name="actions" />
    </template>

    <template #default="{ items }">
      <VEntityContainer class="detail-list">
        <VEntity v-for="ep in items" :key="ep.metadata.name">
          <template #start>
            <div class="lead flex items-center gap-3 min-w-0">
              <span class="type-badge shrink-0">{{ periodTypeLabel(ep.spec.periodType) }}</span>
              <VEntityField
                :title="ep.spec.name"
                :description="periodSourceLabel(ep.spec.source)"
                max-width="20rem"
              />
              <span v-if="ep.spec.parentPeriodId" class="mini-badge shrink-0">
                {{ t('entitlement.badge.included') }}
              </span>
              <span v-if="ep.spec.autoRenew" class="mini-badge shrink-0 mini-badge--info">
                {{ t('enum.auto_renewal') }}
              </span>
            </div>
          </template>
          <template #end>
            <div class="row-fields row-fields--periods flex-1 min-w-0 grid items-start">
              <VEntityField :title="planTitle(ep)" :description="planDescription(ep)" />
              <VEntityField
                :title="formatDateRange(ep.spec.startDate, ep.spec.endDate)"
                :description="rangeDescription(ep)"
              />
              <VEntityField
                :title="entitlementStatusLabel(displayStatus(ep))"
                :description="t('common.fields.status')"
                :class="statusClass(displayStatus(ep))"
              />
            </div>
          </template>

          <template #dropdownItems>
            <VDropdownItem @click="emit('edit', ep)">{{ t('common.actions.edit') }}</VDropdownItem>
            <VDropdownItem
              v-if="!ep.spec.parentPeriodId"
              color="danger"
              @click="emit('delete', ep)"
            >
              {{ t('common.actions.delete') }}
            </VDropdownItem>
          </template>
        </VEntity>
      </VEntityContainer>
    </template>
  </ListCardShell>
</template>

<style scoped>
/* VEntityContainer 让行按真实表格布局铺满卡片宽度，行间由 divide-y 分隔。 */
.detail-list {
  padding: 0 0 0.25rem;
}

/* VEntity 的两个 td 默认按内容收缩，导致字段挤在行左侧、右侧大片留白；
   固定左右分区宽度后，右列字段铺满剩余空间。 */
.detail-list :deep(.entity-start-wrapper) {
  width: 40%;
}

.detail-list :deep(.entity-end-wrapper) {
  width: 60%;
}

/* 主信息区：类型徽章 + 名称/来源 + 状态小徽章。 */
.lead {
  /* display: flex align-items gap min-width 已迁移至模板 flex items-center gap-3 min-w-0 */
}

.type-badge {
  /* flex-shrink: 0 已迁移至模板 shrink-0 */
  padding: 0.125rem 0.5rem;
  border-radius: var(--ui-radius-3xl);
  background-color: var(--ui-color-surface-muted);
  color: var(--ui-color-foreground-secondary);
  font-size: 0.7rem;
  font-weight: 500;
  white-space: nowrap;
}

.mini-badge {
  /* flex-shrink: 0 已迁移至模板 shrink-0 */
  padding: 0.0625rem 0.375rem;
  border-radius: var(--ui-radius-3xl);
  background-color: var(--ui-color-primary-soft);
  color: var(--ui-color-primary-strong);
  font-size: 0.625rem;
  font-weight: 500;
}

.mini-badge--info {
  background-color: var(--ui-color-info-soft);
  color: var(--ui-color-info-strong);
}

/* 右侧字段列：固定列宽的表格化布局，列间对齐，铺满行宽不留白。 */
.row-fields {
  /* flex: 1 min-width display grid align-items 已迁移至模板 flex-1 min-w-0 grid items-start */
  gap: 0.25rem 1rem;
}

.row-fields--periods {
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.6fr) minmax(0, 0.9fr);
}

@media (max-width: 48rem) {
  .row-fields--periods {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.status-active :deep(.entity-field-title) {
  color: var(--ui-color-success-strong);
}

.status-expired :deep(.entity-field-title) {
  color: var(--ui-color-danger-strong);
}

.status-pending :deep(.entity-field-title) {
  color: var(--ui-color-warning-strong);
}

.status-inactive :deep(.entity-field-title) {
  color: var(--ui-color-foreground-muted);
}
</style>
