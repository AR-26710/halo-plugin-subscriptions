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
    class="provider-list-item"
    :class="{ 'is-selected': isSelected }"
    :aria-pressed="isSelected"
  >
    <PlatformIcon :image="provider.spec.iconImage" :size="40" />
    <span class="provider-list-item__content">
      <span class="provider-list-item__name">{{ provider.spec.displayName }}</span>
    </span>
  </button>
</template>

<style scoped>
.provider-list-item {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  width: 100%;
  min-width: 0;
  padding: 0.75rem;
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
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 0.25rem;
  min-width: 0;
}

.provider-list-item__name {
  overflow: hidden;
  font-size: 0.875rem;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
