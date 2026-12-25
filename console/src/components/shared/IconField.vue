<script setup lang="ts">
import { t } from '@/locales'
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    imageValue?: string
    label?: string
    help?: string
    name?: string
  }>(),
  {
    name: 'iconImage',
  },
)

const labelText = computed(() => props.label ?? t('common.fields.icon'))
const helpText = computed(() => props.help ?? t('common.form.icon_help'))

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
    :label="labelText"
    :help="helpText"
    :accepts="['image/png', 'image/jpeg', 'image/gif', 'image/webp', 'image/svg+xml', 'image/bmp']"
    :aspect-ratio="'1/1'"
    :model-value="imageValue || undefined"
    @update:model-value="updateImage"
  />
</template>
