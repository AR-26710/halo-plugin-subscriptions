<script setup lang="ts">
import IconField from '@/components/shared/IconField.vue'
import { SETTINGS_FIELD_VISIBILITY } from '@/domain/settings'
import type { SettingsFormData, SettingsKind } from '@/domain/settings'
import { computed } from 'vue'

const props = defineProps<{
  kind: SettingsKind
}>()

const data = defineModel<SettingsFormData>({ required: true })

const visibility = computed(() => SETTINGS_FIELD_VISIBILITY[props.kind])
</script>

<template>
  <div class="form-grid">
    <FormKit
      v-if="visibility.name"
      v-model="data.name"
      type="text"
      name="name"
      label="名称"
      validation="required"
      :validation-messages="{ required: '请填写名称' }"
    />
    <FormKit
      v-if="visibility.displayName"
      v-model="data.displayName"
      type="text"
      name="displayName"
      label="显示名称"
      validation="required"
      :validation-messages="{ required: '请填写显示名称' }"
    />
  </div>

  <FormKit
    v-if="visibility.description"
    v-model="data.description"
    type="textarea"
    name="description"
    label="描述"
    rows="3"
  />

  <IconField
    v-if="visibility.icon"
    :image-value="data.iconImage"
    @update:image-value="data.iconImage = $event"
  />

  <FormKit
    v-if="visibility.hidden"
    v-model="data.hidden"
    type="checkbox"
    name="hidden"
    label="在选择列表中隐藏"
    help="隐藏后仍可在此页面编辑，已有订阅引用不会被清除。"
  />
</template>

<style scoped>
.form-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
}
</style>
