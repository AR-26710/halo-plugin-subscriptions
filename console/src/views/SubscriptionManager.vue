<script setup lang="ts">
import type { Tab } from '@/components/shared/SegmentedTabs.vue'
import SegmentedTabs from '@/components/shared/SegmentedTabs.vue'
import { t } from '@/locales'
import { VPageHeader } from '@halo-dev/components'
import { computed } from 'vue'
import { RouterView, useRoute, useRouter } from 'vue-router'
import RiVipCrownLine from '~icons/ri/vip-crown-line'

const tabs = computed<Tab[]>(() => [
  { label: t('nav.list'), value: 'SubscriptionPluginList' },
  { label: t('nav.statistics'), value: 'SubscriptionPluginStatistics' },
  { label: t('nav.sources'), value: 'SubscriptionPluginSources' },
  { label: t('nav.settings'), value: 'SubscriptionPluginSettings' },
])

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
    const matchedTab = tabs.value.find((item) => matchedNames.includes(item.value))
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
  <VPageHeader :title="t('nav.manager')">
    <template #icon>
      <RiVipCrownLine />
    </template>
  </VPageHeader>

  <div class="manager-tabs flex overflow-x-auto px-2 pt-2">
    <SegmentedTabs v-model="activeRouteName" :tabs="tabs" :aria-label="t('subscription.nav.label')" />
  </div>

  <RouterView />
</template>

<style scoped>
/* 布局已迁移至模板 Tailwind utilities: flex overflow-x-auto px-2 pt-2 */
</style>
