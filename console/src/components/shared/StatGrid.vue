<script setup lang="ts">
withDefaults(
  defineProps<{
    columns?: number
  }>(),
  { columns: 3 },
)
</script>

<template>
  <div class="stat-grid grid gap-px" :style="{ '--stat-columns': String(columns) }">
    <slot />
  </div>
</template>

<style scoped>
.stat-grid {
  /* grid + gap-px 已迁移至模板 */
  grid-template-columns: repeat(var(--stat-columns, 3), minmax(0, 1fr));
  overflow: hidden;
  border: 1px solid var(--ui-color-border);
  border-radius: var(--ui-radius-lg);
  background-color: var(--ui-color-surface-muted);
}

@media (max-width: 48rem) {
  .stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 30rem) {
  .stat-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
