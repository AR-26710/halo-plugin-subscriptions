<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'

export interface SegmentedOption {
  label: string
  value: string
}

const props = withDefaults(
  defineProps<{
    modelValue?: string
    options: readonly SegmentedOption[]
    ariaLabel?: string
  }>(),
  { modelValue: undefined, ariaLabel: undefined },
)

const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

const root = ref<HTMLElement>()
const thumb = ref({ left: 0, width: 0, ready: false })
const activeValue = computed(() => props.modelValue ?? props.options[0]?.value ?? '')

let observer: ResizeObserver | undefined

async function measure() {
  await nextTick()
  const container = root.value
  const button = container?.querySelector<HTMLElement>('[data-active="true"]')
  if (!container || !button) return
  thumb.value = { left: button.offsetLeft, width: button.offsetWidth, ready: true }
}

function select(value: string) {
  if (value !== activeValue.value) emit('update:modelValue', value)
}

onMounted(() => {
  void measure()
  if (root.value && typeof ResizeObserver !== 'undefined') {
    observer = new ResizeObserver(() => void measure())
    observer.observe(root.value)
  }
})

watch([activeValue, () => props.options], () => void measure())
onBeforeUnmount(() => observer?.disconnect())
</script>

<template>
  <div ref="root" class="stat-segmented inline-flex flex-none p-0.5" role="tablist" :aria-label="props.ariaLabel">
    <span
      v-show="thumb.ready"
      class="stat-segmented-thumb"
      :style="{ transform: `translateX(${thumb.left - 2}px)`, width: `${thumb.width}px` }"
      aria-hidden="true"
    ></span>
    <button
      v-for="option in props.options"
      :key="option.value"
      type="button"
      role="tab"
      class="stat-segmented-option"
      :data-active="activeValue === option.value"
      :aria-selected="activeValue === option.value"
      @click="select(option.value)"
    >
      {{ option.label }}
    </button>
  </div>
</template>

<style scoped>
.stat-segmented {
  /* inline-flex + flex-none + p-0.5 已迁移至模板 */
  position: relative;
  border-radius: var(--ui-radius-lg);
  background: var(--ui-color-surface-muted);
}
.stat-segmented-thumb {
  position: absolute;
  top: 2px;
  left: 2px;
  height: calc(100% - 4px);
  border-radius: var(--ui-radius-md);
  background: var(--ui-color-surface-elevated);
  box-shadow: var(--ui-shadow-2xs);
  transition:
    transform 0.18s cubic-bezier(0.2, 0.8, 0.2, 1),
    width 0.18s cubic-bezier(0.2, 0.8, 0.2, 1);
  pointer-events: none;
}
.stat-segmented-option {
  position: relative;
  height: 26px;
  padding: 0 12px;
  border: 0;
  border-radius: var(--ui-radius-md);
  background: transparent;
  font-size: 12px;
  color: var(--ui-color-foreground-muted);
  white-space: nowrap;
  cursor: pointer;
  transition: color 0.15s;
}
.stat-segmented-option:hover {
  color: var(--ui-color-foreground-secondary);
}
.stat-segmented-option[data-active='true'] {
  color: var(--ui-color-foreground);
  font-weight: 500;
}
.stat-segmented-option:focus-visible {
  outline: var(--ui-focus-ring-width) solid var(--ui-color-ring);
  outline-offset: 1px;
}
</style>
