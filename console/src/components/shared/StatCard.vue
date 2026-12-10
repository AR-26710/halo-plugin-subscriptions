<script setup lang="ts">
defineProps<{
  label: string
}>()
</script>

<template>
  <div class="stat-card">
    <span class="stat-label">{{ label }}</span>
    <span class="stat-value"><slot /></span>
  </div>
</template>

<style scoped>
.stat-card {
  min-width: 0;
  padding: 0.75rem 0.9375rem;
  background-color: var(--ui-color-surface);
}

.stat-label {
  display: block;
  overflow: hidden;
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.stat-value {
  display: block;
  overflow: hidden;
  margin-top: 0.125rem;
  color: var(--ui-color-foreground);
  font-size: 1.375rem;
  font-variant-numeric: tabular-nums;
  font-weight: 600;
  letter-spacing: -0.02em;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
