<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    image?: string
    size?: number
  }>(),
  { size: 36 },
)

const value = computed(() => (props.image || '').trim())

const boxStyle = computed(() => {
  const px = `${props.size}px`
  return {
    width: px,
    height: px,
  }
})
</script>

<template>
  <span v-if="value" class="platform-icon" :style="boxStyle">
    <img :src="value" alt="" />
  </span>
</template>

<style scoped>
.platform-icon {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  border-radius: var(--ui-radius-lg);
  background-color: var(--ui-color-primary-soft);
  line-height: 1;
}

.platform-icon img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
}
</style>
