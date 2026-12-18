<script setup lang="ts">
import { listSubscriptions } from '@/api/console'
import type { Subscription } from '@/api/generated'
import SubscriptionItem from '@/components/subscription/SubscriptionItem.vue'
import SubscriptionSortModal from '@/components/subscription/SubscriptionSortModal.vue'
import { useSubscriptionReferences } from '@/composables/use-subscription-references'
import {
  IconRefreshLine,
  VAlert,
  VButton,
  VCard,
  VEmpty,
  VEntityContainer,
  VLoading,
  VPagination,
  VSpace,
} from '@halo-dev/components'
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'

const subscriptions = ref<Subscription[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const loading = ref(false)
const loadError = ref('')
const keyword = ref('')
const sortModalVisible = ref(false)
let latestRequest = 0
let keywordTimer: number | undefined

const router = useRouter()
const {
  names,
  loading: referencesLoading,
  error: referencesError,
  loadReferences,
} = useSubscriptionReferences()

const hasActiveFilters = computed(() => Boolean(keyword.value.trim()))

const resultText = computed(() =>
  hasActiveFilters.value ? `找到 ${total.value} 条订阅` : `共 ${total.value} 条订阅`,
)

async function fetchSubscriptions() {
  const request = ++latestRequest
  loading.value = true
  loadError.value = ''
  try {
    const result = await listSubscriptions({
      page: page.value,
      size: size.value,
      keyword: keyword.value.trim() || undefined,
    })
    if (request !== latestRequest) return
    subscriptions.value = result.items
    total.value = result.total
    if (result.totalPages > 0 && page.value > result.totalPages) {
      page.value = result.totalPages
      void fetchSubscriptions()
    }
  } catch {
    if (request === latestRequest) {
      subscriptions.value = []
      total.value = 0
      loadError.value = '订阅记录加载失败，请重试。'
    }
  } finally {
    if (request === latestRequest) loading.value = false
  }
}

function resetFilters() {
  page.value = 1
  keyword.value = ''
}

function handlePageChange(value: number) {
  page.value = value
  void fetchSubscriptions()
}

function handleSizeChange(value: number) {
  size.value = value
  page.value = 1
  void fetchSubscriptions()
}

function openSources() {
  void router.push({ name: 'SubscriptionPluginSources' })
}

function handleSortSaved() {
  page.value = 1
  void fetchSubscriptions()
}

watch(keyword, () => {
  page.value = 1
  if (keywordTimer) window.clearTimeout(keywordTimer)
  keywordTimer = window.setTimeout(() => {
    void fetchSubscriptions()
  }, 300)
})

onMounted(() => {
  void Promise.all([fetchSubscriptions(), loadReferences()])
})
</script>

<template>
  <div class="subscription-page flex flex-col gap-3 p-2">
    <VCard :body-class="['list-card-body']">
      <template #header>
        <div class="list-header w-full">
          <div class="list-heading flex flex-col gap-1 min-w-0 mb-3">
            <span class="list-title">订阅列表</span>
            <span class="result-count">{{ resultText }}</span>
          </div>
          <div class="toolbar flex flex-col items-stretch gap-3">
            <div class="search-field flex-1 min-w-0">
              <SearchInput v-model="keyword" placeholder="搜索名称、提供商或账户" />
            </div>
            <VSpace class="filter-actions flex-wrap">
              <VButton size="sm" @click="sortModalVisible = true">调整排序</VButton>
              <FilterCleanButton v-if="hasActiveFilters" @click="resetFilters" />
              <button
                type="button"
                class="refresh-button inline-flex items-center justify-center p-1"
                aria-label="刷新订阅列表"
                title="刷新"
                @click="fetchSubscriptions"
              >
                <IconRefreshLine :class="{ 'is-refreshing': loading }" />
              </button>
            </VSpace>
          </div>
        </div>
      </template>

      <div v-if="referencesLoading || referencesError" class="reference-alert">
        <VAlert v-if="referencesLoading" color="info" title="正在加载订阅配置" :closable="false" />
        <VAlert
          v-else
          color="danger"
          title="订阅配置加载失败"
          :description="referencesError"
          :closable="false"
        >
          <template #actions>
            <VButton size="sm" @click="loadReferences">重试</VButton>
          </template>
        </VAlert>
      </div>

      <VLoading v-if="loading" />

      <VEmpty v-else-if="loadError" title="订阅加载失败" :message="loadError">
        <template #actions>
          <VButton @click="fetchSubscriptions">重试</VButton>
        </template>
      </VEmpty>

      <VEmpty
        v-else-if="subscriptions.length === 0"
        :title="hasActiveFilters ? '没有符合条件的订阅' : '暂无订阅记录'"
        :message="
          hasActiveFilters
            ? '请调整搜索关键字。'
            : '请前往来源配置，先选择供应商，再进入平台账户新增订阅。'
        "
      >
        <template #actions>
          <VButton v-if="hasActiveFilters" @click="resetFilters">清除筛选</VButton>
          <VButton v-else color="neutral" variant="solid" @click="openSources">前往来源配置</VButton>
        </template>
      </VEmpty>

      <VEntityContainer v-else>
        <SubscriptionItem
          v-for="subscription in subscriptions"
          :key="subscription.metadata.name"
          :subscription="subscription"
          :names="names"
          readonly
          @view-detail="
            (sub) =>
              router.push({ name: 'SubscriptionPluginDetail', params: { name: sub.metadata.name } })
          "
        />
      </VEntityContainer>

      <template #footer>
        <div class="list-footer flex items-center justify-between gap-3">
          <span>{{ resultText }}</span>
          <VPagination
            :page="page"
            :size="size"
            :total="total"
            :size-options="[10, 20, 50]"
            :show-total="false"
            size-label="条 / 页"
            @update:page="handlePageChange"
            @update:size="handleSizeChange"
          />
        </div>
      </template>
    </VCard>

    <SubscriptionSortModal
      v-if="sortModalVisible"
      :names="names"
      @saved="handleSortSaved"
      @close="sortModalVisible = false"
    />
  </div>
</template>

<style scoped>
.subscription-page {
  /* display: flex flex-direction: column gap padding 已迁移至模板 flex flex-col gap-3 p-2 */
}

:deep(.list-card-body) {
  padding: 0;
}

.list-header {
  /* width: 100% 已迁移至模板 w-full */
  padding: 0.75rem 1rem;
  background-color: var(--ui-color-surface);
}

.list-heading {
  /* display: flex flex-direction: column gap min-width margin-bottom 已迁移至模板 flex flex-col gap-1 min-w-0 mb-3 */
}

.list-title {
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
  font-weight: 600;
}

.result-count,
.list-footer {
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.toolbar {
  /* display: flex flex-direction: column align-items: stretch gap 已迁移至模板 flex flex-col items-stretch gap-3 */
}

.search-field {
  /* flex: 1 min-width: 0 已迁移至模板 flex-1 min-w-0 */
}

.filter-actions {
  /* flex-wrap: wrap 已迁移至模板 flex-wrap */
}

.refresh-button {
  /* display: inline-flex align-items: center justify-content: center padding 已迁移至模板 inline-flex items-center justify-center p-1 */
  border: 0;
  border-radius: var(--ui-radius-xs);
  background: transparent;
  color: var(--ui-color-foreground-secondary);
  cursor: pointer;
}

.refresh-button:hover {
  background-color: var(--ui-color-border);
  color: var(--ui-color-foreground);
}

.refresh-button svg {
  width: 1rem;
  height: 1rem;
}

.is-refreshing {
  animation: subscription-spin 1s linear infinite;
}

.reference-alert {
  padding: 0.75rem 1rem 0;
}

.list-footer {
  /* display: flex align-items: center justify-content: space-between gap 已迁移至模板 flex items-center justify-between gap-3 */
  min-height: 2.25rem;
  font-size: 0.875rem;
}

@keyframes subscription-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (min-width: 64rem) {
  .toolbar {
    flex-direction: row;
    align-items: center;
  }
}
</style>
