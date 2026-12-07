<script setup lang="ts">
import {
  countSettingsReferences,
  deleteSettingsResource,
  listSettingsResources,
} from '@/api/settings'
import SettingsEditingModal from '@/components/settings/SettingsEditingModal.vue'
import SettingsResourceList from '@/components/settings/SettingsResourceList.vue'
import {
  RESOURCE_CONFIGS,
  RESOURCE_TABS,
  resourceBusinessId,
  resourceDisplayName,
} from '@/domain/settings'
import type { Resource, SettingsKind } from '@/domain/settings'
import { Dialog, Toast } from '@halo-dev/components'
import { onMounted, ref, watch } from 'vue'

const activeKind = ref<SettingsKind>('Category')
const resources = ref<Resource[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const loading = ref(false)
const loadError = ref('')
const keyword = ref('')
let loadRequestId = 0
let keywordTimer: number | undefined

const modalVisible = ref(false)
const modalKind = ref<SettingsKind>('Category')
const editing = ref<Resource>()

async function fetchResources() {
  const requestId = ++loadRequestId
  const kind = activeKind.value
  loading.value = true
  loadError.value = ''
  try {
    const result = await listSettingsResources({
      kind,
      page: page.value,
      size: size.value,
      keyword: keyword.value.trim() || undefined,
    })
    if (requestId !== loadRequestId) return
    resources.value = result.items
    total.value = result.total
    if (result.totalPages > 0 && page.value > result.totalPages) {
      page.value = result.totalPages
      void fetchResources()
    }
  } catch {
    if (requestId === loadRequestId) {
      resources.value = []
      total.value = 0
      loadError.value = `${RESOURCE_CONFIGS[kind].label}加载失败，请检查网络后重试。`
    }
  } finally {
    if (requestId === loadRequestId) {
      loading.value = false
    }
  }
}

function handleTabChange(kind: SettingsKind) {
  if (!RESOURCE_TABS.some((tab) => tab.id === kind) || kind === activeKind.value) {
    return
  }
  activeKind.value = kind
  keyword.value = ''
  page.value = 1
  void fetchResources()
}

function handlePageChange(value: number) {
  page.value = value
  void fetchResources()
}

function handleSizeChange(value: number) {
  size.value = value
  page.value = 1
  void fetchResources()
}

function openCreate() {
  modalKind.value = activeKind.value
  editing.value = undefined
  modalVisible.value = true
}

function openEdit(resource: Resource) {
  modalKind.value = activeKind.value
  editing.value = resource
  modalVisible.value = true
}

function closeModal() {
  modalVisible.value = false
  editing.value = undefined
}

async function handleDelete(resource: Resource) {
  const kind = activeKind.value
  const config = RESOURCE_CONFIGS[kind]
  let referenceCount = 0
  try {
    referenceCount = await countSettingsReferences(kind, resourceBusinessId(resource))
  } catch {
    Toast.error('引用检查失败，未执行删除，请稍后重试。')
    return
  }

  if (referenceCount > 0) {
    const referenceLabel = kind === 'Plan' ? '个权益周期' : '个套餐模板'
    Toast.error(
      `${config.label}「${resourceDisplayName(resource)}」仍被 ${referenceCount} ${referenceLabel}引用，无法删除。`,
    )
    return
  }

  Dialog.warning({
    title: `确认删除${config.label}？`,
    description: `即将删除「${resourceDisplayName(resource)}」，此操作不可恢复。`,
    confirmType: 'danger',
    onConfirm: async () => {
      try {
        await deleteSettingsResource(kind, resource)
        Toast.success(`${config.label}已删除`)
        if (editing.value?.metadata.name === resource.metadata.name) {
          closeModal()
        }
        if (activeKind.value === kind) {
          await fetchResources()
        }
      } catch {
        Toast.error(`${config.label}删除失败，请稍后重试。`)
      }
    },
  })
}

watch(keyword, () => {
  page.value = 1
  if (keywordTimer) window.clearTimeout(keywordTimer)
  keywordTimer = window.setTimeout(() => {
    void fetchResources()
  }, 300)
})

onMounted(fetchResources)
</script>

<template>
  <SettingsResourceList
    v-model:keyword="keyword"
    :kind="activeKind"
    :resources="resources"
    :total="total"
    :page="page"
    :size="size"
    :loading="loading"
    :error="loadError"
    @select-kind="handleTabChange"
    @refresh="fetchResources"
    @create="openCreate"
    @edit="openEdit"
    @delete="handleDelete"
    @update:page="handlePageChange"
    @update:size="handleSizeChange"
  />

  <SettingsEditingModal
    v-if="modalVisible"
    :key="editing?.metadata.name || `new-${modalKind}`"
    :kind="modalKind"
    :resource="editing"
    @saved="fetchResources"
    @close="closeModal"
    @delete="editing && handleDelete(editing)"
  />
</template>
