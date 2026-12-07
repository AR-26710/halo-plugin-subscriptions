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
  border-radius: 0.375rem;
  background-color: #fff;
  color: #111827;
  text-align: left;
  cursor: pointer;
  transition:
    border-color 0.15s ease,
    background-color 0.15s ease;
}

.provider-list-item:hover {
  border-color: #e5e7eb;
  background-color: #f9fafb;
}

.provider-list-item:focus-visible {
  outline: 2px solid #2563eb;
  outline-offset: 1px;
}

.provider-list-item.is-selected {
  border-color: #bfdbfe;
  background-color: #eff6ff;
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
