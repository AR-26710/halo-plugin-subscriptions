<script setup lang="ts">
import { t } from '@/locales'
import type { KpiItem } from './types'

defineProps<{ items: readonly KpiItem[] }>()
</script>

<template>
  <dl class="kpi-strip grid m-0" :aria-label="t('subscription.detail.section.overview')">
    <div
      v-for="item in items"
      :key="item.label"
      class="kpi min-w-0"
      :class="{ 'kpi--warning': item.tone === 'warning' }"
    >
      <dt class="kpi-label">{{ item.label }}</dt>
      <dd class="kpi-value">{{ item.value }}</dd>
      <dd v-if="item.sub" class="kpi-sub">{{ item.sub }}</dd>
      <dd v-if="item.meter !== undefined" class="kpi-meter" aria-hidden="true">
        <i :style="{ width: `${Math.max(0, Math.min(100, item.meter * 100))}%` }"></i>
      </dd>
    </div>
  </dl>
</template>

<style scoped>
.kpi-strip {
  /* display: grid margin: 0 已迁移至模板 grid m-0 */
  grid-template-columns: repeat(2, minmax(0, 1fr));
}
.kpi {
  /* min-width: 0 已迁移至模板 min-w-0 */
  padding: 11px 15px 10px;
}
.kpi + .kpi {
  border-left: 1px solid var(--ui-color-border);
}
.kpi-label {
  font-size: 11px;
  color: var(--ui-color-foreground-muted);
}
.kpi-value {
  margin: 2px 0 0;
  overflow: hidden;
  color: var(--ui-color-foreground);
  font-size: 22px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.02em;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.kpi--warning .kpi-value {
  color: var(--ui-color-warning-strong);
}
.kpi-sub {
  margin: 3px 0 0;
  overflow: hidden;
  color: var(--ui-color-foreground-muted);
  font-size: 11px;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.kpi-meter {
  height: 5px;
  margin: 8px 0 0;
  overflow: hidden;
  border-radius: var(--ui-radius-sm);
  background: var(--ui-color-surface-muted);
}
.kpi-meter i {
  display: block;
  height: 100%;
  border-radius: var(--ui-radius-sm);
  background: var(--stat-accent, var(--ui-color-primary));
}
@media (min-width: 1024px) {
  .kpi-strip {
    grid-template-columns: repeat(5, minmax(0, 1fr));
  }
}
@media (max-width: 1023px) {
  .kpi:nth-child(3) {
    border-left: 0;
  }
  .kpi:nth-child(n + 3) {
    border-top: 1px solid var(--ui-color-border);
  }
}
@media (min-width: 640px) and (max-width: 1023px) {
  .kpi:nth-child(5) {
    border-left: 0;
  }
}
</style>
