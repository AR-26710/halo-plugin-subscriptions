<script setup lang="ts">
import type { SpendRankEntry } from '@/domain/statistics'
import { getLocale, t } from '@/locales'
import { computed } from 'vue'
import { formatAmount } from '@/utils/amount'
import type { StatMetric } from './types'
import { statCategoryColor } from './types'

const props = withDefaults(
  defineProps<{
    entries: readonly SpendRankEntry[]
    categories: readonly string[]
    metric: StatMetric
    currency?: string
    highlightKey?: string | null
  }>(),
  { currency: 'CNY', highlightKey: null },
)

const emit = defineEmits<{
  select: [key: string]
  highlight: [key: string | null]
}>()

function entryValue(entry: SpendRankEntry): number {
  return props.metric === 'amount' ? entry.amount : entry.transactionCount
}

const maxValue = computed(() => Math.max(1, ...props.entries.map((entry) => entryValue(entry))))

function colorOf(key: string): string {
  return statCategoryColor(key, props.categories)
}

function valueOf(entry: SpendRankEntry): string {
  return props.metric === 'amount'
    ? formatAmount(entry.amount, props.currency)
    : t('statistics.rank.count', { count: entry.transactionCount.toLocaleString(getLocale()) })
}

function barWidth(entry: SpendRankEntry): string {
  return `${Math.max(1.5, (Math.max(0, entryValue(entry)) / maxValue.value) * 100)}%`
}

function interactive(entry: SpendRankEntry): boolean {
  return !entry.other && Boolean(entry.key)
}

function onHighlight(entry: SpendRankEntry, key: string | null) {
  if (interactive(entry)) emit('highlight', key)
}
</script>

<template>
  <div class="stat-rank flex flex-col min-w-0" role="list" :aria-label="t('statistics.rank.title')">
    <button
      v-for="entry in props.entries"
      :key="entry.key || '__unknown__'"
      type="button"
      role="listitem"
      class="stat-rank-item flex flex-col min-w-0"
      :class="{
        'is-dimmed': props.highlightKey != null && props.highlightKey !== entry.key,
        'is-static': !interactive(entry),
      }"
      :disabled="!interactive(entry)"
      @click="emit('select', entry.key)"
      @mouseenter="onHighlight(entry, entry.key)"
      @mouseleave="onHighlight(entry, null)"
      @focus="onHighlight(entry, entry.key)"
      @blur="onHighlight(entry, null)"
    >
      <span class="stat-rank-head flex items-center min-w-0">
        <i class="stat-rank-swatch shrink-0" :style="{ background: colorOf(entry.key) }"></i>
        <span class="stat-rank-name min-w-0" :title="entry.label">{{ entry.label }}</span>
        <span class="stat-rank-value shrink-0 ml-auto">{{ valueOf(entry) }}</span>
      </span>
      <span class="stat-rank-bar" aria-hidden="true">
        <i :style="{ width: barWidth(entry), background: colorOf(entry.key) }"></i>
      </span>
      <span class="stat-rank-sub">
        {{
          t('statistics.rank.item_tooltip', {
            count: entry.transactionCount.toLocaleString(getLocale()),
            share: Math.round(entry.share * 100),
          })
        }}
      </span>
    </button>
    <p v-if="!props.entries.length" class="stat-rank-empty">{{ t('statistics.empty.no_data') }}</p>
  </div>
</template>

<style scoped>
.stat-rank {
  /* display: flex flex-direction: column min-width: 0 已迁移至模板 flex flex-col min-w-0 */
  gap: 2px;
}
.stat-rank-item {
  /* display: flex flex-direction: column min-width: 0 已迁移至模板 flex flex-col min-w-0 */
  gap: 3px;
  padding: 6px 8px;
  border: 0;
  border-radius: var(--ui-radius-md);
  background: transparent;
  text-align: left;
  cursor: pointer;
  transition:
    background 0.12s,
    opacity 0.12s;
}
.stat-rank-item:hover:not(.is-static),
.stat-rank-item:focus-visible {
  background: var(--ui-color-surface-hover-subtle);
  outline: none;
}
.stat-rank-item.is-dimmed {
  opacity: 0.35;
}
.stat-rank-item.is-static {
  cursor: default;
}
.stat-rank-head {
  /* display: flex align-items: center min-width: 0 已迁移至模板 flex items-center min-w-0 */
  gap: 6px;
}
.stat-rank-swatch {
  /* flex: none 已迁移至模板 shrink-0 */
  width: 8px;
  height: 8px;
  border-radius: var(--ui-radius-xs);
}
.stat-rank-name {
  /* min-width: 0 已迁移至模板 min-w-0 */
  overflow: hidden;
  color: var(--ui-color-foreground);
  font-size: 12px;
  font-weight: 500;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.stat-rank-value {
  /* flex: none margin-left: auto 已迁移至模板 shrink-0 ml-auto */
  color: var(--ui-color-foreground);
  font-size: 12px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
.stat-rank-bar {
  display: block;
  height: 4px;
  overflow: hidden;
  border-radius: var(--ui-radius-xs);
  background: var(--ui-color-surface-muted);
}
.stat-rank-bar i {
  display: block;
  height: 100%;
  border-radius: var(--ui-radius-xs);
}
.stat-rank-sub {
  overflow: hidden;
  color: var(--ui-color-foreground-muted);
  font-size: 11px;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.stat-rank-empty {
  padding: 24px 0;
  color: var(--ui-color-foreground-subtle);
  font-size: 12px;
  text-align: center;
}
</style>
