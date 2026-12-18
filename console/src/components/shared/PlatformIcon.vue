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
  <span v-if="value" class="platform-icon inline-flex shrink-0 items-center justify-center overflow-hidden rounded-lg bg-primary-soft leading-none" :style="boxStyle">
    <img :src="value" alt="" />
  </span>
</template>

<style scoped>
/* inline-flex shrink-0 items-center justify-center overflow-hidden rounded-lg bg-primary-soft leading-none 已迁移至模板 */
.platform-icon {
  /* 容器尺寸由内联 style 控制 */
}


.platform-icon img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
}
</style>
