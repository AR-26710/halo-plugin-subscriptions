<script setup lang="ts">
import { computed, type Component } from 'vue'

export interface Tab {
  label: string
  value: string
  icon?: Component
}

const props = withDefaults(
  defineProps<{
    tabs: readonly Tab[]
    modelValue?: string
    disabled?: boolean
    ariaLabel?: string
  }>(),
  {
    modelValue: undefined,
    disabled: false,
    ariaLabel: undefined,
  },
)

const emit = defineEmits<{
  'update:modelValue': [value: string]
}>()

const activeValue = computed(() => props.modelValue ?? props.tabs[0]?.value ?? '')
</script>

<template>
  <div class="segmented-tabs" role="tablist" :aria-label="props.ariaLabel">
    <button
      v-for="item in props.tabs"
      :key="item.value"
      type="button"
      role="tab"
      class="segmented-tab"
      :class="{ 'is-active': activeValue === item.value }"
      :aria-selected="activeValue === item.value"
      :disabled="props.disabled"
      @click="emit('update:modelValue', item.value)"
    >
      <component :is="item.icon" v-if="item.icon" class="tab-icon" aria-hidden="true" />
      <span>{{ item.label }}</span>
    </button>
  </div>
</template>

<style scoped>
.segmented-tabs {
  display: inline-flex;
  align-items: center;
  justify-content: flex-start;
  width: 100%;
  min-width: max-content;
  height: 2.5rem;
  padding: 0.25rem;
  border-radius: var(--ui-radius-lg);
  background-color: var(--ui-color-surface-muted);
}

.segmented-tab {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 0.375rem;
  width: 100%;
  min-width: 2rem;
  height: 2rem;
  padding: 0.5rem 1rem;
  border: 0;
  border-radius: var(--ui-radius-md);
  background: transparent;
  color: var(--ui-color-foreground-secondary);
  font-size: 0.75rem;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
  transition:
    color 0.2s ease,
    background-color 0.2s ease,
    box-shadow 0.2s ease;
}

.segmented-tab:hover:not(:disabled) {
  color: var(--ui-color-foreground);
}

.segmented-tab.is-active {
  background-color: var(--ui-color-surface-elevated);
  color: var(--ui-color-foreground);
  filter: drop-shadow(var(--ui-shadow-2xs));
}

.segmented-tab:focus-visible {
  outline: var(--ui-focus-ring-width) solid var(--ui-color-ring);
  outline-offset: 1px;
}

.segmented-tab:disabled {
  color: var(--ui-color-foreground-subtle);
  cursor: not-allowed;
}

.tab-icon {
  width: 0.875rem;
  height: 0.875rem;
}

@media (min-width: 40rem) {
  .segmented-tabs,
  .segmented-tab {
    width: auto;
  }
}
</style>
