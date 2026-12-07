import type { Extension } from '@halo-dev/api-client'
import { definePlugin } from '@halo-dev/ui-shared'
import type { CommentSubjectRefProvider } from '@halo-dev/ui-shared'
import { markRaw } from 'vue'
import RiVipCrownLine from '~icons/ri/vip-crown-line'
import type { Subscription } from './api/generated'

export default definePlugin({
  components: {},
  routes: [
    {
      parentName: 'Root',
      route: {
        path: '/subscriptions',
        name: 'SubscriptionManager',
        component: () =>
          import(/* webpackChunkName: "SubscriptionManager" */ './views/SubscriptionManager.vue'),
        redirect: { name: 'Subscriptions' },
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
            name: 'Subscriptions',
            component: () =>
              import(/* webpackChunkName: "SubscriptionsView" */ './views/SubscriptionsView.vue'),
            meta: {
              title: '订阅列表',
              searchable: true,
            },
          },
          {
            path: 'detail/:name',
            name: 'SubscriptionDetail',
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
            name: 'SubscriptionStatistics',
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
            name: 'SubscriptionSources',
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
            name: 'SubscriptionAccounts',
            redirect: { name: 'SubscriptionSources' },
          },
          {
            path: 'accounts/:name',
            name: 'AccountDetail',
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
            name: 'SubscriptionSettings',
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
        name: 'SubscriptionSettingsLegacy',
        redirect: { name: 'SubscriptionSettings' },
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
                name: 'SubscriptionDetail',
                params: { name: subscription.metadata.name },
              },
            }
          },
        },
      ]
    },
  },
})
