<script setup lang="ts">
import { getDashboardUpcoming } from '@/api/console'
import type { UpcomingItem } from '@/api/console'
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
    error.value = e instanceof Error ? e.message : '加载失败'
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
  return kind === 'renewal' ? '续费' : '到期'
}

function daysLeftText(daysLeft: number): string {
  if (daysLeft === 0) return '今天'
  if (daysLeft === 1) return '明天'
  return `${daysLeft} 天后`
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
          {{ config?.title || '即将到期与续费' }}
        </div>
      </div>
    </template>

    <template #actions>
      <div v-if="items.length > 0" class="flex items-center gap-3 text-xs text-gray-500">
        <span class="inline-flex items-center gap-1.5">
          <span class="w-1.5 h-1.5 rounded-full bg-blue-500"></span>
          续费 {{ renewalCount }}
        </span>
        <span class="inline-flex items-center gap-1.5">
          <span class="w-1.5 h-1.5 rounded-full bg-orange-500"></span>
          到期 {{ expiryCount }}
        </span>
      </div>
    </template>

    <div v-if="previewMode" class="flex items-center justify-center h-40 text-gray-500 text-sm">
      预览模式 · 未来 {{ days }} 天内的订阅事项
    </div>

    <div v-else class="widget-body">
      <div v-if="loading && items.length === 0" class="flex items-center justify-center h-40 text-gray-500">
        <RiRefreshLine class="animate-spin text-lg" />
      </div>

      <div v-else-if="error" class="p-4 text-center text-red-600 text-sm">
        {{ error }}
      </div>

      <div v-else-if="items.length === 0" class="flex flex-col items-center justify-center py-10 px-4 text-gray-500 text-sm">
        <RiTimeLine class="text-3xl mb-3 opacity-40" />
        <div class="text-sm text-gray-500">未来 {{ days }} 天内没有需要处理的订阅</div>
      </div>

      <div v-else class="upcoming-list">
        <button
          v-for="item in items.slice(0, 8)"
          :key="item.key"
          type="button"
          class="upcoming-item group"
          :class="{ 'is-clickable': item.subscriptionId && !editMode }"
          :disabled="!item.subscriptionId || editMode"
          @click="goSubscription(item.subscriptionId)"
        >
          <div class="upcoming-left">
            <div
              class="upcoming-dot"
              :class="item.kind === 'renewal' ? 'is-renewal' : 'is-expiry'"
            ></div>
          </div>

          <div class="upcoming-main">
            <div class="upcoming-top">
              <span
                class="kind-badge"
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
            <div class="upcoming-meta">
              <span v-if="item.providerName" class="meta-chip">{{ item.providerName }}</span>
              <span v-if="item.accountName" class="meta-chip">{{ item.accountName }}</span>
              <span>{{ formatDate(item.date) }}</span>
            </div>
          </div>

          <div class="upcoming-right">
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
          class="list-footer"
        >
          还有 {{ items.length - 8 }} 项未显示
        </div>
      </div>
    </div>
  </WidgetCard>
</template>

<style scoped>
.widget-body {
  min-height: 8rem;
}

.upcoming-list {
  display: flex;
  flex-direction: column;
  padding: 0.25rem 0;
}

.upcoming-item {
  display: flex;
  align-items: stretch;
  gap: 0.75rem;
  width: 100%;
  padding: 0.625rem 0.875rem;
  background: transparent;
  border: none;
  cursor: default;
  text-align: left;
  transition: background-color 0.15s ease;
}

.upcoming-item + .upcoming-item {
  border-top: 1px solid var(--ui-color-border-subtle, rgba(0, 0, 0, 0.04));
}

.upcoming-item.is-clickable {
  cursor: pointer;
}

.upcoming-item.is-clickable:hover {
  background: var(--ui-color-surface-hover-subtle, rgba(0, 0, 0, 0.03));
}

.upcoming-item:focus-visible {
  outline: 2px solid var(--ui-color-primary, #3b82f6);
  outline-offset: -2px;
}

.upcoming-left {
  display: flex;
  align-items: center;
  padding-top: 0.25rem;
}

.upcoming-dot {
  width: 0.5rem;
  height: 0.5rem;
  border-radius: 50%;
  flex-shrink: 0;
}

.upcoming-dot.is-renewal {
  background: #3b82f6;
  box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.15);
}

.upcoming-dot.is-expiry {
  background: #f97316;
  box-shadow: 0 0 0 3px rgba(249, 115, 22, 0.15);
}

.upcoming-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
}

.upcoming-top {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

.kind-badge {
  display: inline-flex;
  align-items: center;
  padding: 0.0625rem 0.4375rem;
  border-radius: 0.25rem;
  font-size: 0.6875rem;
  font-weight: 600;
  line-height: 1.25;
}

.kind-badge.is-renewal {
  background: rgba(59, 130, 246, 0.1);
  color: #2563eb;
}

.dark .kind-badge.is-renewal {
  background: rgba(59, 130, 246, 0.2);
  color: #60a5fa;
}

.kind-badge.is-expiry {
  background: rgba(249, 115, 22, 0.1);
  color: #ea580c;
}

.dark .kind-badge.is-expiry {
  background: rgba(249, 115, 22, 0.2);
  color: #fb923c;
}

.days-left {
  font-size: 0.75rem;
  color: var(--ui-color-foreground-secondary, #6b7280);
  font-variant-numeric: tabular-nums;
}

.days-left.is-urgent {
  color: #dc2626;
  font-weight: 600;
}

.dark .days-left.is-urgent {
  color: #f87171;
}

.days-left.is-warn {
  color: #ea580c;
}

.dark .days-left.is-warn {
  color: #fb923c;
}

.period-name {
  font-size: 0.875rem;
  font-weight: 500;
  color: var(--ui-color-foreground, inherit);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.upcoming-meta {
  display: flex;
  align-items: center;
  gap: 0.375rem;
  font-size: 0.75rem;
  color: var(--ui-color-foreground-muted, #9ca3af);
  flex-wrap: wrap;
}

.meta-chip {
  display: inline-flex;
  align-items: center;
  padding: 0.0625rem 0.375rem;
  background: var(--ui-color-surface-hover-subtle, rgba(0, 0, 0, 0.04));
  border-radius: 0.25rem;
  font-size: 0.6875rem;
  color: var(--ui-color-foreground-secondary, #6b7280);
  max-width: 8rem;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.upcoming-right {
  display: flex;
  align-items: center;
  gap: 0.375rem;
  flex-shrink: 0;
  margin-left: 0.25rem;
}

.amount {
  font-size: 0.875rem;
  font-weight: 600;
  color: var(--ui-color-foreground, inherit);
  font-variant-numeric: tabular-nums;
}

.arrow-icon {
  font-size: 0.875rem;
  color: var(--ui-color-foreground-muted, #d1d5db);
  opacity: 0;
  transform: translateX(-2px);
  transition: opacity 0.15s ease, transform 0.15s ease;
}

.upcoming-item.is-clickable:hover .arrow-icon {
  opacity: 1;
  transform: translateX(0);
  color: var(--ui-color-foreground-secondary, #6b7280);
}

.list-footer {
  padding: 0.5rem 1rem;
  text-align: center;
  font-size: 0.75rem;
  color: var(--ui-color-foreground-muted, #9ca3af);
  border-top: 1px solid var(--ui-color-border-subtle, rgba(0, 0, 0, 0.04));
}
</style>
