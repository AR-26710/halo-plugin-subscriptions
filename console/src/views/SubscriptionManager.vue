<script setup lang="ts">
import type { Tab } from '@/components/shared/SegmentedTabs.vue'
import SegmentedTabs from '@/components/shared/SegmentedTabs.vue'
import { VPageHeader } from '@halo-dev/components'
import { computed } from 'vue'
import { RouterView, useRoute, useRouter } from 'vue-router'
import RiVipCrownLine from '~icons/ri/vip-crown-line'

const tabs: Tab[] = [
  { label: '订阅列表', value: 'Subscriptions' },
  { label: '订阅统计', value: 'SubscriptionStatistics' },
  { label: '来源配置', value: 'SubscriptionSources' },
  { label: '订阅配置', value: 'SubscriptionSettings' },
]

// 子页面（如详情页）自身不在 tabs 中时，映射到其所属的顶层标签
const routeTabMap: Record<string, string> = {
  SubscriptionDetail: 'Subscriptions',
  AccountDetail: 'SubscriptionSources',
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
    return matchedTab?.value || 'Subscriptions'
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

  <div class="manager-tabs">
    <SegmentedTabs v-model="activeRouteName" :tabs="tabs" aria-label="订阅管理页面导航" />
  </div>

  <RouterView />
</template>

<style scoped>
.manager-tabs {
  display: flex;
  overflow-x: auto;
  padding: 0.5rem 0.5rem 0;
}
</style>
