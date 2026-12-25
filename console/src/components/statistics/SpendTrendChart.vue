<script setup lang="ts">
import type { SpendTrendPoint } from '@/domain/statistics'
import { getLocale, t } from '@/locales'
import { formatAmount } from '@/utils/amount'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import type { StatMetric } from './types'
import { STAT_OTHER_COLOR, statCategoryColor } from './types'

const SVG_HEIGHT = 236
const PLOT_TOP = 4
const PLOT_BOTTOM = 24
const PLOT_RIGHT = 8
const AXIS_WIDTH = 46
const PLOT_HEIGHT = SVG_HEIGHT - PLOT_TOP - PLOT_BOTTOM

interface ChartSegment {
  key: string
  label: string
  value: number
  color: string
}

const props = withDefaults(
  defineProps<{
    points: readonly SpendTrendPoint[]
    categories: readonly string[]
    metric: StatMetric
    currency?: string
    labelOf?: (key: string) => string
    highlightKey?: string | null
  }>(),
  { currency: 'CNY', highlightKey: null },
)

const wrap = ref<HTMLElement>()
const width = ref(0)
const activeKey = ref<string>()
let observer: ResizeObserver | undefined

onMounted(() => {
  if (wrap.value) {
    width.value = wrap.value.clientWidth
    if (typeof ResizeObserver !== 'undefined') {
      observer = new ResizeObserver((entries) => {
        width.value = entries[0]?.contentRect.width ?? 0
      })
      observer.observe(wrap.value)
    }
  }
})
onBeforeUnmount(() => observer?.disconnect())

const plotWidth = computed(() => Math.max(0, width.value - AXIS_WIDTH - PLOT_RIGHT))

function pointTotal(point: SpendTrendPoint): number {
  return props.metric === 'amount' ? point.total : point.transactionCount
}

function segmentValue(segment: SpendTrendPoint['segments'][number]): number {
  return props.metric === 'amount' ? segment.amount : segment.transactionCount
}

function niceCeiling(value: number): number {
  const target = Math.max(1, value * 1.05)
  const magnitude = 10 ** Math.floor(Math.log10(target))
  const normalized = target / magnitude
  const step =
    normalized <= 1 ? 1 : normalized <= 2 ? 2 : normalized <= 2.5 ? 2.5 : normalized <= 5 ? 5 : 10
  return step * magnitude
}

function compact(value: number): string {
  if (getLocale() === 'zh-CN') {
    if (value >= 10_000) return `${Number((value / 10_000).toFixed(1))}万`
    if (value >= 1_000) return `${Number((value / 1_000).toFixed(1))}k`
  } else {
    if (value >= 1_000_000) return `${Number((value / 1_000_000).toFixed(1))}M`
    if (value >= 1_000) return `${Number((value / 1_000).toFixed(1))}k`
  }
  return Number.isInteger(value) ? String(value) : value.toFixed(1)
}

const ceiling = computed(() =>
  niceCeiling(Math.max(0, ...props.points.map((point) => pointTotal(point)))),
)

const ticks = computed(() =>
  [1, 0.75, 0.5, 0.25, 0].map((ratio) => ({
    ratio,
    label: compact(ceiling.value * ratio),
    y: PLOT_TOP + PLOT_HEIGHT * (1 - ratio),
  })),
)

function resolveLabel(key: string): string {
  if (key === '__other__') return t('statistics.other')
  return props.labelOf?.(key) ?? key
}

function segmentsOf(point: SpendTrendPoint): ChartSegment[] {
  const segments = props.categories.map((key) => {
    const segment = point.segments.find((item) => item.key === key)
    return {
      key,
      label: resolveLabel(key),
      value: segment ? segmentValue(segment) : 0,
      color: statCategoryColor(key, props.categories),
    }
  })
  const known = segments.reduce((sum, segment) => sum + Math.max(0, segment.value), 0)
  const other = Math.max(0, pointTotal(point) - known)
  if (other > 0) {
    segments.push({ key: '__other__', label: t('statistics.other'), value: other, color: STAT_OTHER_COLOR })
  }
  return segments
}

const bars = computed(() => {
  const count = props.points.length || 1
  const slotWidth = plotWidth.value / count
  const barWidth = Math.max(1, Math.min(30, slotWidth * 0.68))
  return props.points.map((point, index) => {
    const slotX = AXIS_WIDTH + index * slotWidth
    const segments: Array<ChartSegment & { y: number; height: number }> = []
    let accumulated = 0
    for (const segment of segmentsOf(point)) {
      if (!(segment.value > 0)) continue
      const height = (segment.value / ceiling.value) * PLOT_HEIGHT
      segments.push({
        ...segment,
        y: PLOT_TOP + PLOT_HEIGHT - accumulated - height,
        height,
      })
      accumulated += height
    }
    return {
      point,
      slotX,
      slotWidth,
      x: slotX + (slotWidth - barWidth) / 2,
      barWidth,
      segments,
    }
  })
})

const activeBar = computed(() => bars.value.find((bar) => bar.point.key === activeKey.value))

const tooltipStyle = computed(() => {
  if (!activeBar.value) return {}
  const center = activeBar.value.slotX + activeBar.value.slotWidth / 2
  const clamped = Math.max(110, Math.min(width.value - 110, center))
  return { left: `${clamped}px` }
})

const tooltipRows = computed(() =>
  activeBar.value
    ? segmentsOf(activeBar.value.point)
        .filter((segment) => segment.value > 0)
        .map((segment) => ({
          key: segment.key,
          color: segment.color,
          label: segment.label,
          value: formatValue(segment.value),
        }))
    : [],
)

function formatValue(value: number): string {
  return props.metric === 'amount'
    ? formatAmount(value, props.currency)
    : t('statistics.rank.count', { count: Math.round(value) })
}

function segmentOpacity(key: string): number {
  return props.highlightKey == null || key === props.highlightKey ? 1 : 0.22
}

const ariaLabel = computed(() =>
  props.metric === 'amount' ? t('statistics.trend.amount_title') : t('statistics.trend.count_title'),
)
</script>

<template>
  <div ref="wrap" class="stat-chart min-w-0">
    <svg
      :width="width"
      :height="SVG_HEIGHT"
      class="stat-chart-svg block"
      role="img"
      :aria-label="ariaLabel"
    >
      <g v-for="tick in ticks" :key="tick.ratio">
        <line
          :x1="AXIS_WIDTH"
          :x2="width - PLOT_RIGHT"
          :y1="tick.y"
          :y2="tick.y"
          stroke="var(--ui-color-border)"
          stroke-dasharray="2 3"
        />
        <text
          :x="AXIS_WIDTH - 8"
          :y="tick.y"
          text-anchor="end"
          dominant-baseline="central"
          class="stat-axis-label"
        >
          {{ tick.label }}
        </text>
      </g>
      <rect
        v-if="activeBar"
        :x="activeBar.slotX"
        :y="PLOT_TOP"
        :width="activeBar.slotWidth"
        :height="PLOT_HEIGHT"
        fill="var(--ui-color-surface-hover-subtle)"
        opacity="0.6"
      />
      <g v-for="bar in bars" :key="bar.point.key">
        <rect
          v-for="segment in bar.segments"
          :key="segment.key"
          :x="bar.x"
          :y="segment.y"
          :width="bar.barWidth"
          :height="segment.height"
          rx="1"
          :fill="segment.color"
          :opacity="segmentOpacity(segment.key)"
          class="stat-chart-segment"
        />
      </g>
      <rect
        v-for="bar in bars"
        :key="`hit-${bar.point.key}`"
        :x="bar.slotX"
        :y="PLOT_TOP"
        :width="bar.slotWidth"
        :height="PLOT_HEIGHT"
        fill="transparent"
        role="button"
        tabindex="0"
        :aria-label="
          t('statistics.trend.month_total', {
            month: bar.point.key,
            amount: formatValue(pointTotal(bar.point)),
          })
        "
        @mouseenter="activeKey = bar.point.key"
        @mouseleave="activeKey = undefined"
        @focus="activeKey = bar.point.key"
        @blur="activeKey = undefined"
      />
    </svg>
    <div v-if="activeBar" class="stat-chart-tooltip" :style="tooltipStyle" role="tooltip">
      <div class="stat-chart-tooltip-title">
        {{ activeBar.point.key }} · {{ activeBar.point.label }}
      </div>
      <div v-for="row in tooltipRows" :key="row.key" class="stat-chart-tooltip-row flex items-center">
        <i :style="{ background: row.color }" class="shrink-0"></i>
        <span class="stat-chart-tooltip-name min-w-0">{{ row.label }}</span>
        <span class="stat-chart-tooltip-value shrink-0 ml-auto">{{ row.value }}</span>
      </div>
      <div class="stat-chart-tooltip-total flex mt-1 pt-1">
        <span>{{ t('statistics.total') }}</span>
        <span class="stat-chart-tooltip-value shrink-0 ml-auto">{{ formatValue(pointTotal(activeBar.point)) }}</span>
      </div>
    </div>
    <div
      class="stat-chart-xaxis flex justify-between"
      :style="{ marginLeft: `${AXIS_WIDTH}px`, marginRight: `${PLOT_RIGHT}px` }"
    >
      <span v-for="bar in bars" :key="`x-${bar.point.key}`" class="flex-1 min-w-0">{{ bar.point.label }}</span>
    </div>
  </div>
</template>

<style scoped>
.stat-chart {
  position: relative;
  /* min-width: 0 已迁移至模板 min-w-0 */
}
.stat-chart-svg {
  /* display: block 已迁移至模板 block */
}
.stat-axis-label {
  fill: var(--ui-color-foreground-subtle);
  font-size: 11px;
  font-variant-numeric: tabular-nums;
}
.stat-chart-segment {
  transition: opacity 0.12s;
}
.stat-chart-tooltip {
  position: absolute;
  top: 8px;
  z-index: 10;
  min-width: 180px;
  max-width: 260px;
  padding: 8px 10px;
  transform: translateX(-50%);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-color-surface-elevated);
  box-shadow: var(--ui-shadow-xl);
  border: 1px solid var(--ui-color-border);
  pointer-events: none;
}
.stat-chart-tooltip-title {
  margin-bottom: 4px;
  color: var(--ui-color-foreground-secondary);
  font-size: 11px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
.stat-chart-tooltip-row {
  /* display: flex align-items: center 已迁移至模板 flex items-center */
  gap: 6px;
  color: var(--ui-color-foreground-secondary);
  font-size: 11px;
  line-height: 1.7;
}
.stat-chart-tooltip-row i {
  /* flex: none 已迁移至模板 shrink-0 */
  width: 7px;
  height: 7px;
  border-radius: var(--ui-radius-xs);
}
.stat-chart-tooltip-name {
  /* min-width: 0 已迁移至模板 min-w-0 */
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.stat-chart-tooltip-value {
  /* flex: none margin-left: auto 已迁移至模板 shrink-0 ml-auto */
  color: var(--ui-color-foreground);
  font-variant-numeric: tabular-nums;
}
.stat-chart-tooltip-total {
  /* display: flex margin-top padding-top 已迁移至模板 flex mt-1 pt-1 */
  border-top: 1px solid var(--ui-color-border);
  color: var(--ui-color-foreground-secondary);
  font-size: 11px;
  font-weight: 600;
}
.stat-chart-xaxis {
  /* display: flex justify-content: space-between 已迁移至模板 flex justify-between */
}
.stat-chart-xaxis span {
  /* flex: 1 min-width: 0 已迁移至模板 flex-1 min-w-0 */
  color: var(--ui-color-foreground-subtle);
  font-size: 11px;
  font-variant-numeric: tabular-nums;
  text-align: center;
}
@media (max-width: 639px) {
  .stat-chart-xaxis span:nth-child(even) {
    visibility: hidden;
  }
}
</style>
