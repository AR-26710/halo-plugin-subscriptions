<script setup lang="ts">
import type { SpendHeatmapCell, SpendHeatmapData } from '@/domain/statistics'
import { getLocale, t } from '@/locales'
import { formatAmount } from '@/utils/amount'
import { computed, nextTick, onMounted, ref, watch } from 'vue'

const props = withDefaults(defineProps<{ data: SpendHeatmapData; currency?: string }>(), {
  currency: 'CNY',
})

const weekdayLabels = computed(() => [t('statistics.weekday.mon'), '', t('statistics.weekday.wed'), '', t('statistics.weekday.fri'), '', t('statistics.weekday.sun')])
const scroller = ref<HTMLElement>()

function cellTitle(cell: SpendHeatmapCell): string {
  if (cell.future) return t('statistics.heatmap.future_day', { date: cell.date })
  return t('statistics.heatmap.day_tooltip', {
    date: cell.date,
    amount: formatAmount(cell.amount, props.currency),
    count: cell.transactionCount,
  })
}

function monthText(month: string): string {
  const date = new Date(2024, Number(month) - 1, 1)
  return new Intl.DateTimeFormat(getLocale(), { month: 'short' }).format(date)
}

async function scrollToLatest() {
  await nextTick()
  if (scroller.value) scroller.value.scrollLeft = scroller.value.scrollWidth
}

onMounted(() => void scrollToLatest())
watch(
  () => props.data,
  () => void scrollToLatest(),
)
</script>

<template>
  <div ref="scroller" class="stat-heat-scroll pb-1">
    <div
      class="stat-heat-grid grid w-full"
      :style="{ gridTemplateColumns: `auto repeat(${data.weeks}, minmax(0, 1fr))` }"
      role="img"
      :aria-label="t('statistics.heatmap.description')"
    >
      <span></span>
      <span
        v-for="label in data.monthLabels"
        :key="`month-${label.week}`"
        class="stat-heat-month"
        :style="{ gridColumn: label.week + 2, gridRow: 1 }"
      >
        {{ monthText(label.label) }}
      </span>
      <span
        v-for="(day, index) in weekdayLabels"
        :key="`weekday-${index}`"
        class="stat-heat-weekday"
        :style="{ gridRow: index + 2 }"
      >
        {{ day }}
      </span>
      <i
        v-for="cell in data.cells"
        :key="cell.date"
        class="stat-heat-cell block w-full"
        :class="[`l${cell.level}`, { 'is-future': cell.future }]"
        :style="{ gridColumn: cell.week + 2, gridRow: cell.weekday + 2 }"
        :title="cellTitle(cell)"
        :aria-label="cellTitle(cell)"
      ></i>
    </div>
    <div class="stat-heat-legend flex items-center justify-end mt-2">
      {{ t('statistics.heatmap.less') }}
      <i v-for="level in 5" :key="level" class="stat-heat-cell" :class="`l${level - 1}`"></i>
      {{ t('statistics.heatmap.more') }}
      <span class="stat-heat-legend-note ml-2">{{ t('statistics.heatmap.future_hint') }}</span>
    </div>
  </div>
</template>

<style scoped>
.stat-heat-scroll {
  /* padding-bottom 已迁移至模板 pb-1 */
  --stat-accent: var(--ui-color-primary);
  overflow-x: auto;
}
.stat-heat-grid {
  /* display: grid width: 100% 已迁移至模板 grid w-full */
  grid-template-rows: auto repeat(7, auto);
  gap: 3px;
  min-width: 720px;
}
.stat-heat-month {
  align-self: end;
  padding-bottom: 2px;
  color: var(--ui-color-foreground-subtle);
  font-size: 10px;
  line-height: 1;
  white-space: nowrap;
}
.stat-heat-weekday {
  align-self: center;
  padding-right: 6px;
  color: var(--ui-color-foreground-subtle);
  font-size: 10px;
  line-height: 11px;
  white-space: nowrap;
}
.stat-heat-cell {
  /* display: block width: 100% 已迁移至模板 block w-full */
  aspect-ratio: 1;
  border-radius: 20%;
}
.stat-heat-cell.l0 {
  background: var(--ui-color-surface-muted);
}
.stat-heat-cell.l1 {
  background: color-mix(in oklab, var(--stat-accent) 25%, var(--ui-color-surface-muted));
}
.stat-heat-cell.l2 {
  background: color-mix(in oklab, var(--stat-accent) 50%, var(--ui-color-surface-muted));
}
.stat-heat-cell.l3 {
  background: color-mix(in oklab, var(--stat-accent) 75%, var(--ui-color-surface-muted));
}
.stat-heat-cell.l4 {
  background: var(--stat-accent);
}
.stat-heat-cell.is-future {
  background: var(--ui-color-surface-muted);
  opacity: 0.4;
}
.stat-heat-legend {
  /* display: flex align-items: center justify-content: flex-end margin-top 已迁移至模板 flex items-center justify-end mt-2 */
  gap: 4px;
  color: var(--ui-color-foreground-subtle);
  font-size: 11px;
}
.stat-heat-legend .stat-heat-cell {
  width: 11px;
  height: 11px;
  flex: none;
}
.stat-heat-legend-note {
  /* margin-left 已迁移至模板 ml-2 */
}
</style>
