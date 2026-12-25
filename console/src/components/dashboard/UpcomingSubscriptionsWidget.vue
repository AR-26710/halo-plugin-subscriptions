<script setup lang="ts">
import { getDashboardUpcoming } from '@/api/console'
import type { UpcomingItem } from '@/api/console'
import { t } from '@/locales'
import { formatDate } from '@/utils/date'
import { formatAmount } from '@/utils/amount'
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import RiAlarmWarningLine from '~icons/ri/alarm-warning-line'
import RiRefreshLine from '~icons/ri/refresh-line'
import RiTimeLine from '~icons/ri/time-line'
import RiArrowRightLine from '~icons/ri/arrow-right-line'

const router = useRouter()

const props = withDefaults(
  defineProps<{
    editMode?: boolean
    previewMode?: boolean
    config?: Record<string, unknown>
  }>(),
  { editMode: false, previewMode: false },
)

const emit = defineEmits<{
  (e: 'update:config', config: Record<string, unknown>): void
}>()

const items = ref<UpcomingItem[]>([])
const loading = ref(false)
const error = ref<string | null>(null)

const days = computed(() => {
  const configDays = props.config?.days
  return typeof configDays === 'number' && configDays > 0 ? configDays : 30
})

async function loadData() {
  if (props.previewMode) return
  loading.value = true
  error.value = null
  try {
    items.value = await getDashboardUpcoming(days.value)
  } catch (e) {
    error.value = e instanceof Error ? e.message : t('common.error.load_failed')
  } finally {
    loading.value = false
  }
}

onMounted(loadData)
watch(
  () => props.config,
  () => loadData(),
  { deep: true },
)

function goSubscription(name: string | undefined) {
  if (!name || props.editMode) return
  router.push({ name: 'SubscriptionPluginDetail', params: { name } })
}

function kindLabel(kind: string): string {
  return kind === 'renewal' ? t('dashboard.type.renewal') : t('dashboard.type.expiry')
}

function daysLeftText(daysLeft: number): string {
  if (daysLeft === 0) return t('dashboard.time.today')
  if (daysLeft === 1) return t('dashboard.time.tomorrow')
  return t('dashboard.time.in_days', { count: daysLeft })
}

const renewalCount = computed(() =>
  items.value.filter((i) => i.kind === 'renewal').length,
)
const expiryCount = computed(() =>
  items.value.filter((i) => i.kind === 'expiry').length,
)
</script>

<template>
  <WidgetCard v-bind="$attrs" :body-class="['!p-0']">
    <template #title>
      <div class="inline-flex items-center gap-2">
        <RiAlarmWarningLine class="text-base" />
        <div class="text-base font-medium flex-1">
          {{ config?.title || t('dashboard.upcoming.title') }}
        </div>
      </div>
    </template>

    <template #actions>
      <div v-if="items.length > 0" class="flex items-center gap-3 text-xs text-foreground-secondary">
        <span class="inline-flex items-center gap-1.5">
          <span class="w-1.5 h-1.5 rounded-full bg-primary"></span>
          {{ t('dashboard.metric.renewals', { count: renewalCount }) }}
        </span>
        <span class="inline-flex items-center gap-1.5">
          <span class="w-1.5 h-1.5 rounded-full bg-warning"></span>
          {{ t('dashboard.metric.expirations', { count: expiryCount }) }}
        </span>
      </div>
    </template>

    <div v-if="previewMode" class="flex items-center justify-center h-40 text-foreground-secondary text-sm">
      {{ t('dashboard.mode.preview', { days }) }}
    </div>

    <div v-else class="widget-body">
      <div v-if="loading && items.length === 0" class="flex items-center justify-center h-40 text-foreground-secondary">
        <RiRefreshLine class="animate-spin text-lg" />
      </div>

      <div v-else-if="error" class="p-4 text-center text-danger text-sm">
        {{ error }}
      </div>

      <div v-else-if="items.length === 0" class="flex flex-col items-center justify-center py-10 px-4 text-foreground-secondary text-sm">
        <RiTimeLine class="text-3xl mb-3 opacity-40" />
        <div class="text-sm text-foreground-secondary">
          {{ t('dashboard.empty.no_items', { days }) }}
        </div>
      </div>

      <div v-else class="upcoming-list flex flex-col py-0.5">
        <button
          v-for="item in items.slice(0, 8)"
          :key="item.key"
          type="button"
          class="upcoming-item group flex w-full gap-3 items-stretch"
          :class="{ 'is-clickable': item.subscriptionId && !editMode }"
          :disabled="!item.subscriptionId || editMode"
          @click="goSubscription(item.subscriptionId)"
        >
          <div class="upcoming-left flex items-center pt-1">
            <div
              class="upcoming-dot w-2 h-2 rounded-full shrink-0"
              :class="item.kind === 'renewal' ? 'is-renewal' : 'is-expiry'"
            ></div>
          </div>

          <div class="upcoming-main flex-1 min-w-0 flex flex-col gap-1">
            <div class="upcoming-top flex items-center gap-2">
              <span
                class="kind-badge inline-flex items-center rounded"
                :class="item.kind === 'renewal' ? 'is-renewal' : 'is-expiry'"
              >
                {{ kindLabel(item.kind) }}
              </span>
              <span
                class="days-left"
                :class="{
                  'is-urgent': item.daysLeft <= 3,
                  'is-warn': item.daysLeft > 3 && item.daysLeft <= 7,
                }"
              >
                {{ daysLeftText(item.daysLeft) }}
              </span>
            </div>
            <div class="period-name">{{ item.periodName }}</div>
            <div class="upcoming-meta flex items-center flex-wrap">
              <span v-if="item.providerName" class="meta-chip inline-flex items-center rounded">{{ item.providerName }}</span>
              <span v-if="item.accountName" class="meta-chip inline-flex items-center rounded">{{ item.accountName }}</span>
              <span>{{ formatDate(item.date) }}</span>
            </div>
          </div>

          <div class="upcoming-right flex items-center shrink-0 ml-1">
            <div v-if="item.amount != null" class="amount">
              {{ formatAmount(item.amount, item.currency) }}
            </div>
            <RiArrowRightLine
              v-if="item.subscriptionId && !editMode"
              class="arrow-icon"
            />
          </div>
        </button>

        <div
          v-if="items.length > 8"
          class="list-footer px-4 py-2"
        >
          {{ t('dashboard.list.more_hidden', { count: items.length - 8 }) }}
        </div>
      </div>
    </div>
  </WidgetCard>
</template>

<style scoped>
.widget-body {
  min-height: 8rem;
}

/* flex flex-col py-0.5 已迁移至模板 */
.upcoming-list {
}

.upcoming-item {
  /* flex w-full gap-3 items-stretch 已迁移至模板 */
  padding: 0.625rem 0.875rem; /* 非 Tailwind scale 值 */
  background: transparent;
  border: none;
  cursor: default;
  text-align: left;
  transition: background-color 0.15s ease;
}

.upcoming-item + .upcoming-item {
  border-top: 1px solid var(--ui-color-border-subtle);
}

.upcoming-item.is-clickable {
  cursor: pointer;
}

.upcoming-item.is-clickable:hover {
  background: var(--ui-color-surface-hover-subtle);
}

.upcoming-item:focus-visible {
  outline: 2px solid var(--ui-color-primary);
  outline-offset: -2px;
}

/* flex items-center pt-1 已迁移至模板 */
.upcoming-left {
}

/* w-2 h-2 rounded-full shrink-0 已迁移至模板 */
.upcoming-dot {
}

.upcoming-dot.is-renewal {
  background: var(--ui-color-primary);
  box-shadow: 0 0 0 3px color-mix(in oklab, var(--ui-color-primary) 15%, transparent);
}

.upcoming-dot.is-expiry {
  background: var(--ui-color-warning);
  box-shadow: 0 0 0 3px color-mix(in oklab, var(--ui-color-warning) 15%, transparent);
}

/* flex-1 min-w-0 flex flex-col gap-1 已迁移至模板 */
.upcoming-main {
}

/* flex items-center gap-2 已迁移至模板 */
.upcoming-top {
}

.kind-badge {
  /* inline-flex items-center rounded 已迁移至模板 */
  padding: 0.0625rem 0.4375rem; /* 非 Tailwind scale 值 */
  font-size: 0.6875rem;
  font-weight: 600;
  line-height: 1.25;
}

.kind-badge.is-renewal {
  background: var(--ui-color-primary-soft);
  color: var(--ui-color-primary-strong);
}

.kind-badge.is-expiry {
  background: var(--ui-color-warning-soft);
  color: var(--ui-color-warning-strong);
}

.days-left {
  font-size: 0.75rem;
  color: var(--ui-color-foreground-secondary);
  font-variant-numeric: tabular-nums;
}

.days-left.is-urgent {
  color: var(--ui-color-danger-strong);
  font-weight: 600;
}

.days-left.is-warn {
  color: var(--ui-color-warning-strong);
}

.period-name {
  font-size: 0.875rem;
  font-weight: 500;
  color: var(--ui-color-foreground);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.upcoming-meta {
  /* flex items-center flex-wrap 已迁移至模板 */
  gap: 0.375rem; /* 非 Tailwind scale 值 */
  font-size: 0.75rem;
  color: var(--ui-color-foreground-muted);
}

.meta-chip {
  /* inline-flex items-center rounded 已迁移至模板 */
  padding: 0.0625rem 0.375rem; /* 非 Tailwind scale 值 */
  background: var(--ui-color-surface-hover-subtle);
  font-size: 0.6875rem;
  color: var(--ui-color-foreground-secondary);
  max-width: 8rem;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.upcoming-right {
  /* flex items-center shrink-0 ml-1 已迁移至模板 */
  gap: 0.375rem; /* 非 Tailwind scale 值 */
}

.amount {
  font-size: 0.875rem;
  font-weight: 600;
  color: var(--ui-color-foreground);
  font-variant-numeric: tabular-nums;
}

.arrow-icon {
  font-size: 0.875rem;
  color: var(--ui-color-foreground-muted);
  opacity: 0;
  transform: translateX(-2px);
  transition: opacity 0.15s ease, transform 0.15s ease;
}

.upcoming-item.is-clickable:hover .arrow-icon {
  opacity: 1;
  transform: translateX(0);
  color: var(--ui-color-foreground-secondary);
}

.list-footer {
  /* px-4 py-2 已迁移至模板 */
  text-align: center;
  font-size: 0.75rem;
  color: var(--ui-color-foreground-muted);
  border-top: 1px solid var(--ui-color-border-subtle);
}
</style>
