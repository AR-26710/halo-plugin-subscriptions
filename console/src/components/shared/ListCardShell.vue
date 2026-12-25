<script setup lang="ts" generic="T">
import { t } from '@/locales'
import { VCard, VEmpty, VLoading, VPagination } from '@halo-dev/components'
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    title: string
    /** 当前页数据，由父组件按后端分页结果传入，骨架不再做本地切片。 */
    items: T[]
    /** 后端返回的总条数。 */
    total: number
    /** 后端分页页码，从 1 开始。 */
    page: number
    /** 后端分页每页条数。 */
    size: number
    loading?: boolean
    emptyMessage?: string
    /** 计数与每页条数的量词，如「个」「条」。 */
    unit?: string
  }>(),
  { loading: false },
)

const emptyText = computed(() => props.emptyMessage ?? t('common.empty.no_data'))
const unitText = computed(() => props.unit ?? t('common.units.items'))

const emit = defineEmits<{
  (event: 'update:page', value: number): void
  (event: 'update:size', value: number): void
}>()

/** 分页交给后端处理，骨架只负责渲染当前页与转发分页事件。 */
const sizeOptions = [10, 20, 50]

function handlePageChange(value: number) {
  emit('update:page', value)
}

function handleSizeChange(value: number) {
  emit('update:size', value)
}
</script>

<template>
  <VCard :body-class="['list-card-body']">
    <template #header>
      <div class="section-header">
        <span class="section-title">{{ title }}</span>
        <div class="section-header__actions">
          <slot name="actions" />
        </div>
      </div>
    </template>

    <VLoading v-if="loading" />

    <VEmpty v-else-if="total === 0" :title="emptyText" />

    <slot v-else name="default" :items="items" />

    <template #footer>
      <div class="list-footer">
        <span class="result-count">{{ t('common.list.total_with_unit', { count: total, unit: unitText }) }}</span>
        <VPagination
          v-if="total > 0"
          :page="page"
          :size="size"
          :total="total"
          :size-options="sizeOptions"
          :show-total="false"
          :size-label="t('common.pagination.unit_per_page', { unit: unitText })"
          @update:page="handlePageChange"
          @update:size="handleSizeChange"
        />
      </div>
    </template>
  </VCard>
</template>

<style scoped>
.list-card-body {
  padding: 0;
}

/* VCard 的 .card-header 是 flex 容器，#header slot 内容默认不撑满宽度，
   需 flex:1 才能让内部 space-between 生效，把操作按钮推到卡片右侧。 */
.section-header {
  display: flex;
  flex: 1;
  justify-content: space-between;
  align-items: center;
  padding: 0.75rem 1rem;
}

.section-title {
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
  font-weight: 600;
}

.section-header__actions {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

.result-count {
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
  white-space: nowrap;
}

.list-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  min-height: 2rem;
}
</style>
