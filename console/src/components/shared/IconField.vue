<script setup lang="ts">
withDefaults(
  defineProps<{
    imageValue?: string
    label?: string
    help?: string
    name?: string
  }>(),
  {
    label: '图标',
    help: '可上传或从附件库选择图片。',
    name: 'iconImage',
  },
)

const emit = defineEmits<{
  (event: 'update:imageValue', value: string): void
}>()

function updateImage(value: string | undefined) {
  emit('update:imageValue', value ?? '')
}
</script>

<template>
  <FormKit
    type="attachment"
    :name="name"
    :label="label"
    :help="help"
    :accepts="['image/png', 'image/jpeg', 'image/gif', 'image/webp', 'image/svg+xml', 'image/bmp']"
    :aspect-ratio="'1/1'"
    :model-value="imageValue || undefined"
    @update:model-value="updateImage"
  />
</template>
