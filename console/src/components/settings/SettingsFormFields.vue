<script setup lang="ts">
import IconField from '@/components/shared/IconField.vue'
import { SETTINGS_FIELD_VISIBILITY } from '@/domain/settings'
import type { SettingsFormData, SettingsKind } from '@/domain/settings'
import { t } from '@/locales'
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
      :label="t('common.fields.name')"
      validation="required"
      :validation-messages="{ required: t('common.validation.name_required') }"
    />
    <FormKit
      v-if="visibility.displayName"
      v-model="data.displayName"
      type="text"
      name="displayName"
      :label="t('common.fields.display_name')"
      validation="required"
      :validation-messages="{ required: t('common.validation.display_name_required') }"
    />
  </div>

  <FormKit
    v-if="visibility.description"
    v-model="data.description"
    type="textarea"
    name="description"
    :label="t('common.fields.description')"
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
    :label="t('common.fields.hidden')"
    :help="t('common.form.hidden_help')"
  />
</template>

<style scoped>
.form-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
}
</style>
