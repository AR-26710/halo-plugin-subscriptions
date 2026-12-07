<script setup lang="ts">
withDefaults(
  defineProps<{
    columns?: number
  }>(),
  { columns: 3 },
)
</script>

<template>
  <div class="stat-grid" :style="{ '--stat-columns': String(columns) }">
    <slot />
  </div>
</template>

<style scoped>
.stat-grid {
  display: grid;
  grid-template-columns: repeat(var(--stat-columns, 3), minmax(0, 1fr));
  gap: 1px;
  overflow: hidden;
  border: 1px solid #e5e7eb;
  border-radius: 0.5rem;
  background-color: #f3f4f6;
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
