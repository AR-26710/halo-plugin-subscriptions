<script setup lang="ts">
import { listSubscriptions, sortSubscriptions } from '@/api/console'
import type { Subscription } from '@/api/generated'
import PlatformIcon from '@/components/shared/PlatformIcon.vue'
import { planLabel } from '@/domain/references'
import type { ReferenceNameMaps } from '@/domain/references'
import { t } from '@/locales'
import { Toast, VButton, VLoading, VModal, VSpace } from '@halo-dev/components'
import { onMounted, ref } from 'vue'
import RiDragMove2Line from '~icons/ri/drag-move-2-line'

defineProps<{
  names: ReferenceNameMaps
}>()

const emit = defineEmits<{
  (event: 'saved'): void
  (event: 'close'): void
}>()

const modal = ref<InstanceType<typeof VModal> | null>(null)
const subscriptions = ref<Subscription[]>([])
const loading = ref(false)
const saving = ref(false)
const loadError = ref('')
const draggingIndex = ref<number | null>(null)

async function fetchAllSubscriptions() {
  loading.value = true
  loadError.value = ''
  try {
    const items: Subscription[] = []
    let page = 1
    let totalPages = 1
    do {
      const result = await listSubscriptions({ page, size: 200 })
      items.push(...result.items)
      totalPages = result.totalPages
      page += 1
    } while (page <= totalPages)
    subscriptions.value = items
  } catch {
    subscriptions.value = []
    loadError.value = t('subscription.error.load_failed_retry')
  } finally {
    loading.value = false
  }
}

function handleDragStart(index: number) {
  draggingIndex.value = index
}

function handleDragOver(index: number) {
  if (draggingIndex.value === null || draggingIndex.value === index) return
  const items = [...subscriptions.value]
  const [moved] = items.splice(draggingIndex.value, 1)
  if (!moved) return
  items.splice(index, 0, moved)
  subscriptions.value = items
  draggingIndex.value = index
}

function handleDragEnd() {
  draggingIndex.value = null
}

async function handleSave() {
  if (saving.value || subscriptions.value.length === 0) return
  saving.value = true
  try {
    await sortSubscriptions(subscriptions.value.map((item) => item.metadata.name))
    Toast.success(t('subscription.sort.saved'))
    emit('saved')
    modal.value?.close()
  } catch {
    Toast.error(t('subscription.sort.error'))
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  void fetchAllSubscriptions()
})
</script>

<template>
  <VModal
    ref="modal"
    :title="t('subscription.sort.title')"
    :centered="false"
    :mount-to-body="true"
    :width="560"
    @close="emit('close')"
  >
    <VLoading v-if="loading" />

    <div v-else-if="loadError" class="sort-feedback">
      <p>{{ loadError }}</p>
      <VButton size="sm" @click="fetchAllSubscriptions">{{ t('common.actions.retry') }}</VButton>
    </div>

    <div v-else-if="subscriptions.length === 0" class="sort-feedback flex flex-col items-center gap-3 py-8">
      <p>{{ t('subscription.sort.empty') }}</p>
    </div>

    <div v-else class="sort-list flex flex-col gap-2 max-h-[60vh] overflow-y-auto">
      <p class="sort-hint">
        {{ t('subscription.sort.help') }}
      </p>
      <div
        v-for="(subscription, index) in subscriptions"
        :key="subscription.metadata.name"
        class="sort-row flex items-center gap-2 px-3 py-2"
        :class="{ 'is-dragging': draggingIndex === index }"
        draggable="true"
        @dragstart="handleDragStart(index)"
        @dragover.prevent="handleDragOver(index)"
        @dragend="handleDragEnd"
        @drop.prevent="handleDragEnd"
      >
        <RiDragMove2Line class="sort-handle w-4 h-4 shrink-0" />
        <PlatformIcon :image="subscription.spec.iconImage" :size="28" />
        <span class="sort-name">
          {{ planLabel(names.plans, subscription.spec.planId, subscription.metadata.name) }}
        </span>
        <span v-if="subscription.spec.provider" class="sort-provider ml-auto">
          {{ subscription.spec.provider }}
        </span>
      </div>
    </div>

    <template #footer>
      <VSpace>
        <VButton
          color="neutral" variant="solid"
          :loading="saving"
          :disabled="loading || Boolean(loadError) || subscriptions.length === 0"
          @click="handleSave"
        >
          {{ t('common.actions.save') }}
        </VButton>
        <VButton :disabled="saving" @click="modal?.close()">{{ t('common.actions.close') }}</VButton>
      </VSpace>
    </template>
  </VModal>
</template>

<style scoped>
/* flex flex-col gap-2 max-h-[60vh] overflow-y-auto 已迁移至模板 */

.sort-hint {
  margin: 0 0 0.25rem;
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.sort-row {
  /* flex items-center gap-2 px-3 py-2 已迁移至模板 */
  border: 1px solid var(--ui-color-border);
  border-radius: var(--ui-radius-lg);
  background-color: var(--ui-color-surface);
  color: var(--ui-color-foreground-secondary);
  cursor: move;
  transition:
    border-color 0.15s ease,
    box-shadow 0.15s ease,
    opacity 0.15s ease;
}

.sort-row:hover {
  border-color: var(--ui-color-primary);
  box-shadow: var(--ui-shadow-sm);
}

.sort-row.is-dragging {
  opacity: 0.5;
}

/* w-4 h-4 shrink-0 已迁移至模板 */
.sort-handle {
  color: var(--ui-color-foreground-subtle);
}

.sort-name {
  overflow: hidden;
  font-size: 0.875rem;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sort-provider {
  /* ml-auto 已迁移至模板 */
  overflow: hidden;
  color: var(--ui-color-foreground-subtle);
  font-size: 0.75rem;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* flex flex-col items-center gap-3 py-8 已迁移至模板 */
.sort-feedback {
  color: var(--ui-color-foreground-muted);
  font-size: 0.875rem;
}
</style>
