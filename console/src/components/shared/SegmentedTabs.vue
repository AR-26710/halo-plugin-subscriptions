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
  border-radius: 0.5rem;
  background-color: rgb(229 231 235 / 50%);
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
  border-radius: 0.375rem;
  background: transparent;
  color: #475569;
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
  color: #172554;
}

.segmented-tab.is-active {
  background-color: #fff;
  color: #0f172a;
  filter: drop-shadow(0 1px 1px rgb(0 0 0 / 5%));
}

.segmented-tab:focus-visible {
  outline: 2px solid #2563eb;
  outline-offset: 1px;
}

.segmented-tab:disabled {
  color: #94a3b8;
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
