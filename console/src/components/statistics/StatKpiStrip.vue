<script setup lang="ts">
import type { KpiItem } from './types'

defineProps<{ items: readonly KpiItem[] }>()
</script>

<template>
  <dl class="kpi-strip" aria-label="订阅概览">
    <div
      v-for="item in items"
      :key="item.label"
      class="kpi"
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
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  margin: 0;
}
.kpi {
  min-width: 0;
  padding: 11px 15px 10px;
}
.kpi + .kpi {
  border-left: 1px solid #f3f4f6;
}
.kpi-label {
  font-size: 11px;
  color: #6b7280;
}
.kpi-value {
  margin: 2px 0 0;
  overflow: hidden;
  color: #111827;
  font-size: 22px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.02em;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.kpi--warning .kpi-value {
  color: #b45309;
}
.kpi-sub {
  margin: 3px 0 0;
  overflow: hidden;
  color: #6b7280;
  font-size: 11px;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.kpi-meter {
  height: 5px;
  margin: 8px 0 0;
  overflow: hidden;
  border-radius: 3px;
  background: #f3f4f6;
}
.kpi-meter i {
  display: block;
  height: 100%;
  border-radius: 3px;
  background: var(--stat-accent, #4ccba0);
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
    border-top: 1px solid #f3f4f6;
  }
}
@media (min-width: 640px) and (max-width: 1023px) {
  .kpi:nth-child(5) {
    border-left: 0;
  }
}
</style>
