<script setup lang="ts">
import { listSubscriptions, sortSubscriptions } from '@/api/console'
import type { Subscription } from '@/api/generated'
import PlatformIcon from '@/components/shared/PlatformIcon.vue'
import { planLabel } from '@/domain/references'
import type { ReferenceNameMaps } from '@/domain/references'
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
    loadError.value = '订阅加载失败，请重试。'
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
    Toast.success('订阅排序已保存')
    emit('saved')
    modal.value?.close()
  } catch {
    Toast.error('订阅排序保存失败，请重试。')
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
    title="调整订阅排序"
    :centered="false"
    :mount-to-body="true"
    :width="560"
    @close="emit('close')"
  >
    <VLoading v-if="loading" />

    <div v-else-if="loadError" class="sort-feedback">
      <p>{{ loadError }}</p>
      <VButton size="sm" @click="fetchAllSubscriptions">重试</VButton>
    </div>

    <div v-else-if="subscriptions.length === 0" class="sort-feedback">
      <p>暂无可排序的订阅。</p>
    </div>

    <div v-else class="sort-list">
      <p class="sort-hint">拖拽调整顺序，保存后控制台列表与主题端列表都会按此顺序展示。</p>
      <div
        v-for="(subscription, index) in subscriptions"
        :key="subscription.metadata.name"
        class="sort-row"
        :class="{ 'is-dragging': draggingIndex === index }"
        draggable="true"
        @dragstart="handleDragStart(index)"
        @dragover.prevent="handleDragOver(index)"
        @dragend="handleDragEnd"
        @drop.prevent="handleDragEnd"
      >
        <RiDragMove2Line class="sort-handle" />
        <PlatformIcon :image="subscription.spec.iconImage" :size="28" />
        <span class="sort-name">
          {{ planLabel(names.plans, subscription.spec.planId, subscription.metadata.name) }}
        </span>
        <span v-if="subscription.spec.provider" class="sort-provider">
          {{ subscription.spec.provider }}
        </span>
      </div>
    </div>

    <template #footer>
      <VSpace>
        <VButton
          type="secondary"
          :loading="saving"
          :disabled="loading || Boolean(loadError) || subscriptions.length === 0"
          @click="handleSave"
        >
          保存
        </VButton>
        <VButton :disabled="saving" @click="modal?.close()">关闭</VButton>
      </VSpace>
    </template>
  </VModal>
</template>

<style scoped>
.sort-list {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
  max-height: 60vh;
  overflow-y: auto;
}

.sort-hint {
  margin: 0 0 0.25rem;
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.sort-row {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  padding: 0.5rem 0.75rem;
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
  border-color: #c7d2fe;
  box-shadow: 0 1px 3px rgb(15 23 42 / 8%);
}

.sort-row.is-dragging {
  opacity: 0.5;
}

.sort-handle {
  width: 1rem;
  height: 1rem;
  flex-shrink: 0;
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
  margin-left: auto;
  overflow: hidden;
  color: var(--ui-color-foreground-subtle);
  font-size: 0.75rem;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sort-feedback {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.75rem;
  padding: 2rem 0;
  color: var(--ui-color-foreground-muted);
  font-size: 0.875rem;
}
</style>
