<script setup lang="ts">
import type { Tab } from '@/components/shared/SegmentedTabs.vue'
import SegmentedTabs from '@/components/shared/SegmentedTabs.vue'
import { VPageHeader } from '@halo-dev/components'
import { computed } from 'vue'
import { RouterView, useRoute, useRouter } from 'vue-router'
import RiVipCrownLine from '~icons/ri/vip-crown-line'

const tabs: Tab[] = [
  { label: '订阅列表', value: 'SubscriptionPluginList' },
  { label: '订阅统计', value: 'SubscriptionPluginStatistics' },
  { label: '来源配置', value: 'SubscriptionPluginSources' },
  { label: '订阅配置', value: 'SubscriptionPluginSettings' },
]

// 子页面（如详情页）自身不在 tabs 中时，映射到其所属的顶层标签
const routeTabMap: Record<string, string> = {
  SubscriptionPluginDetail: 'SubscriptionPluginList',
  SubscriptionPluginAccountDetail: 'SubscriptionPluginSources',
}

const route = useRoute()
const router = useRouter()

const activeRouteName = computed({
  get: () => {
    const matchedNames = route.matched.map((record) => record.name)
    const mappedTab = matchedNames
      .map((name) => (typeof name === 'string' ? routeTabMap[name] : undefined))
      .find((value): value is string => Boolean(value))
    if (mappedTab) {
      return mappedTab
    }
    const matchedTab = tabs.find((item) => matchedNames.includes(item.value))
    return matchedTab?.value || 'SubscriptionPluginList'
  },
  set: (value) => {
    if (value !== activeRouteName.value) {
      void router.push({ name: value })
    }
  },
})
</script>

<template>
  <VPageHeader title="订阅管理">
    <template #icon>
      <RiVipCrownLine />
    </template>
  </VPageHeader>

  <div class="manager-tabs flex overflow-x-auto px-2 pt-2">
    <SegmentedTabs v-model="activeRouteName" :tabs="tabs" aria-label="订阅管理页面导航" />
  </div>

  <RouterView />
</template>

<style scoped>
/* 布局已迁移至模板 Tailwind utilities: flex overflow-x-auto px-2 pt-2 */
</style>
