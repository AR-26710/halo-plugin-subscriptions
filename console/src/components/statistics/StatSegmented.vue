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
  <div ref="root" class="stat-segmented" role="tablist" :aria-label="props.ariaLabel">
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
  position: relative;
  display: inline-flex;
  flex: none;
  padding: 2px;
  border-radius: 7px;
  background: #f3f4f6;
}
.stat-segmented-thumb {
  position: absolute;
  top: 2px;
  left: 2px;
  height: calc(100% - 4px);
  border-radius: 5px;
  background: #fff;
  box-shadow:
    0 1px 2px rgb(0 0 0 / 12%),
    0 0 0 0.5px rgb(0 0 0 / 6%);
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
  border-radius: 5px;
  background: transparent;
  font-size: 12px;
  color: #6b7280;
  white-space: nowrap;
  cursor: pointer;
  transition: color 0.15s;
}
.stat-segmented-option:hover {
  color: #374151;
}
.stat-segmented-option[data-active='true'] {
  color: #111827;
  font-weight: 500;
}
.stat-segmented-option:focus-visible {
  outline: 2px solid #9ca3af;
  outline-offset: 1px;
}
</style>
