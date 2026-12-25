<script setup lang="ts">
import { t } from '@/locales'
import { VButton, VModal, VSpace } from '@halo-dev/components'
import { useTemplateRef } from 'vue'

withDefaults(
  defineProps<{
    title: string
    isEditing?: boolean
    saving?: boolean
    width?: number
  }>(),
  { isEditing: false, saving: false, width: 600 },
)

const emit = defineEmits<{
  (event: 'submit'): void
  (event: 'delete'): void
  (event: 'close'): void
}>()

const modal = useTemplateRef<InstanceType<typeof VModal> | null>('modal')

function close() {
  modal.value?.close()
}

defineExpose({ close })
</script>

<template>
  <VModal
    ref="modal"
    :title="title"
    :mount-to-body="true"
    :centered="false"
    :width="width"
    @close="emit('close')"
  >
    <div class="editing-modal-body">
      <slot />
    </div>

    <template #footer>
      <div class="editing-modal-footer flex items-center justify-between w-full">
        <VSpace>
          <VButton color="neutral" variant="solid" :loading="saving" :disabled="saving" @click="emit('submit')">
            {{ t('common.actions.save') }}
          </VButton>
          <VButton :disabled="saving" @click="close">{{ t('common.actions.cancel') }}</VButton>
        </VSpace>
        <VButton v-if="isEditing" color="danger" variant="ghost" :disabled="saving" @click="emit('delete')">
          {{ t('common.actions.delete') }}
        </VButton>
      </div>
    </template>
  </VModal>
</template>

<style scoped>
.editing-modal-body {
  /* 让表单栅格按弹窗真实宽度响应，而不是按浏览器视口断点 */
  container-type: inline-size;
  /* VModal 的 .modal-body 是 overflow: hidden，长表单会被直接裁掉且无法滚动 */
  max-height: 100%;
  overflow-y: auto;
}

/*
 * 两列表单栅格。
 * Halo 的 FormKit 主题给每个字段加了 `py-4 first:pt-0 last:pb-0`，
 * 字段横向排列时左列是 first-child（顶部 padding 为 0）、右列不是（顶部 16px），
 * 于是右列整体比左列下沉 16px。这里把栅格内的字段统一成对称的上下 padding，
 * 既消除错位，又保留与其他单列字段一致的垂直节奏。
 */
.editing-modal-body :deep(.form-grid--split) {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  align-items: start;
  column-gap: 1rem;
}

/* 主题默认 sm:max-w-lg 会把输入框限制在 512px，与两列栅格的右边缘对不齐 */
.editing-modal-body :deep(.formkit-inner) {
  max-width: none;
}

/* 栅格里只有一个字段时（例如已锁定供应商时的“套餐名称”）占满整行 */
.editing-modal-body :deep(.form-grid--split > :only-child) {
  grid-column: 1 / -1;
}

@container (min-width: 40rem) {
  .editing-modal-body :deep(.form-grid--split) {
    grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  }

  .editing-modal-body :deep(.form-grid--split > .formkit-outer) {
    padding-block: 1rem;
  }
}

/* flex items-center justify-between w-full 已迁移至模板 */
</style>
