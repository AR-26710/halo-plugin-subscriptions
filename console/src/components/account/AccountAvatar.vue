<script setup lang="ts">
import PlatformIcon from '@/components/shared/PlatformIcon.vue'
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    image?: string
    size?: number
  }>(),
  { size: 36 },
)

const hasCustom = computed(() => Boolean(props.image?.trim()))
</script>

<template>
  <span
    v-if="hasCustom"
    class="account-avatar"
    :style="{ width: `${size}px`, height: `${size}px` }"
  >
    <PlatformIcon :image="image" :size="size" />
  </span>
</template>

<style scoped>
.account-avatar {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  line-height: 1;
}

.account-avatar :deep(.platform-icon) {
  border-radius: var(--ui-radius-3xl);
  background-color: transparent;
}
</style>
