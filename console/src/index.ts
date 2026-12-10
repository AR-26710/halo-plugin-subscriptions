import type { Extension } from '@halo-dev/api-client'
import { definePlugin } from '@halo-dev/ui-shared'
import type { CommentSubjectRefProvider } from '@halo-dev/ui-shared'
import { markRaw } from 'vue'
import RiVipCrownLine from '~icons/ri/vip-crown-line'
import type { Subscription } from './api/generated'
import UpcomingSubscriptionsWidget from './components/dashboard/UpcomingSubscriptionsWidget.vue'

export default definePlugin({
  components: {},
  routes: [
    {
      parentName: 'Root',
      route: {
        path: '/subscriptions',
        name: 'SubscriptionPluginManager',
        component: () =>
          import(/* webpackChunkName: "SubscriptionManager" */ './views/SubscriptionManager.vue'),
        redirect: { name: 'SubscriptionPluginList' },
        meta: {
          title: '订阅管理',
          searchable: true,
          menu: {
            name: '订阅管理',
            group: 'tool',
            icon: markRaw(RiVipCrownLine),
            priority: 0,
          },
        },
        children: [
          {
            path: 'list',
            name: 'SubscriptionPluginList',
            component: () =>
              import(/* webpackChunkName: "SubscriptionsView" */ './views/SubscriptionsView.vue'),
            meta: {
              title: '订阅列表',
              searchable: true,
            },
          },
          {
            path: 'detail/:name',
            name: 'SubscriptionPluginDetail',
            component: () =>
              import(
                /* webpackChunkName: "SubscriptionDetailView" */ './views/SubscriptionDetailView.vue'
              ),
            meta: {
              title: '订阅详情',
              searchable: false,
              hidden: true,
            },
          },
          {
            path: 'statistics',
            name: 'SubscriptionPluginStatistics',
            component: () =>
              import(
                /* webpackChunkName: "SubscriptionStatisticsView" */ './views/SubscriptionStatisticsView.vue'
              ),
            meta: {
              title: '订阅统计',
              searchable: true,
            },
          },
          {
            path: 'sources',
            name: 'SubscriptionPluginSources',
            component: () =>
              import(
                /* webpackChunkName: "SubscriptionSourcesView" */ './views/SubscriptionSourcesView.vue'
              ),
            meta: {
              title: '来源配置',
              searchable: true,
            },
          },
          {
            path: 'accounts',
            name: 'SubscriptionPluginAccounts',
            redirect: { name: 'SubscriptionPluginSources' },
          },
          {
            path: 'accounts/:name',
            name: 'SubscriptionPluginAccountDetail',
            component: () =>
              import(
                /* webpackChunkName: "AccountDetailView" */ './views/AccountDetailView.vue'
              ),
            meta: {
              title: '账户详情',
              searchable: false,
              hidden: true,
            },
          },
          {
            path: 'settings',
            name: 'SubscriptionPluginSettings',
            component: () =>
              import(
                /* webpackChunkName: "SubscriptionSettingsView" */ './views/SubscriptionSettingsView.vue'
              ),
            meta: {
              title: '订阅配置',
              searchable: true,
            },
          },
        ],
      },
    },
    {
      parentName: 'Root',
      route: {
        path: '/subscription-settings',
        name: 'SubscriptionPluginSettingsLegacy',
        redirect: { name: 'SubscriptionPluginSettings' },
      },
    },
  ],
  extensionPoints: {
    'comment:subject-ref:create'(): CommentSubjectRefProvider[] {
      return [
        {
          kind: 'Subscription',
          group: 'subscription.plugin.firefly.i',
          resolve: (subject: Extension) => {
            const subscription = subject as Subscription
            return {
              label: '订阅',
              title: subscription.spec?.planId ?? subscription.metadata.name,
              route: {
                name: 'SubscriptionPluginDetail',
                params: { name: subscription.metadata.name },
              },
            }
          },
        },
      ]
    },
    'console:dashboard:widgets:create'() {
      return [
        {
          id: 'subscriptions-upcoming',
          component: markRaw(UpcomingSubscriptionsWidget),
          group: '订阅管理',
          configFormKitSchema: [
            {
              $formkit: 'text',
              name: 'title',
              label: '标题',
              value: '即将到期与续费',
            },
            {
              $formkit: 'number',
              name: 'days',
              label: '天数窗口',
              value: 30,
              min: 1,
              max: 365,
              step: 1,
              help: '显示未来多少天内即将续费或到期的订阅',
            },
          ],
          defaultConfig: {
            title: '即将到期与续费',
            days: 30,
          },
          defaultSize: {
            w: 6,
            h: 8,
            minW: 3,
            minH: 5,
            maxW: 12,
            maxH: 16,
          },
        },
      ]
    },
  },
})
