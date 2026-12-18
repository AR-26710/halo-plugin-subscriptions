<script setup lang="ts">
import type { Provider } from '@/api/generated'
import PlatformIcon from '@/components/shared/PlatformIcon.vue'

defineProps<{
  provider: Provider
  isSelected: boolean
}>()
</script>

<template>
  <button
    type="button"
    class="provider-list-item flex items-center gap-3 w-full min-w-0 p-3"
    :class="{ 'is-selected': isSelected }"
    :aria-pressed="isSelected"
  >
    <PlatformIcon :image="provider.spec.iconImage" :size="40" />
    <span class="provider-list-item__content flex flex-1 flex-col gap-1 min-w-0">
      <span class="provider-list-item__name">{{ provider.spec.displayName }}</span>
    </span>
  </button>
</template>

<style scoped>
.provider-list-item {
  /* display: flex align-items gap width min-width padding 已迁移至模板 flex items-center gap-3 w-full min-w-0 p-3 */
  border: 1px solid transparent;
  border-radius: var(--ui-radius-md);
  background-color: var(--ui-color-surface);
  color: var(--ui-color-foreground);
  text-align: left;
  cursor: pointer;
  transition:
    border-color 0.15s ease,
    background-color 0.15s ease;
}

.provider-list-item:hover {
  border-color: var(--ui-color-border);
  background-color: var(--ui-color-surface-hover-subtle);
}

.provider-list-item:focus-visible {
  outline: var(--ui-focus-ring-width) solid var(--ui-color-ring);
  outline-offset: 1px;
}

.provider-list-item.is-selected {
  border-color: var(--ui-color-primary-soft);
  background-color: var(--ui-color-primary-soft);
}

.provider-list-item__content {
  /* display: flex flex: 1 flex-direction gap min-width 已迁移至模板 flex flex-1 flex-col gap-1 min-w-0 */
}

.provider-list-item__name {
  overflow: hidden;
  font-size: 0.875rem;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
