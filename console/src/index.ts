import type { Extension } from '@halo-dev/api-client'
import { definePlugin } from '@halo-dev/ui-shared'
import type { CommentSubjectRefProvider } from '@halo-dev/ui-shared'
import { markRaw } from 'vue'
import RiVipCrownLine from '~icons/ri/vip-crown-line'
import type { Subscription } from './api/generated'
import UpcomingSubscriptionsWidget from './components/dashboard/UpcomingSubscriptionsWidget.vue'
import { t } from './locales'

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
          title: t('nav.manager'),
          searchable: true,
          menu: {
            name: t('nav.manager'),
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
              title: t('nav.list'),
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
              title: t('nav.detail'),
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
              title: t('nav.statistics'),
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
              title: t('nav.sources'),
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
              title: t('nav.account_detail'),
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
              title: t('nav.settings'),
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
              label: t('subscription.noun'),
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
          group: t('nav.manager'),
          configFormKitSchema: [
            {
              $formkit: 'text',
              name: 'title',
              label: t('common.fields.title'),
              value: t('dashboard.upcoming.title'),
            },
            {
              $formkit: 'number',
              name: 'days',
              label: t('dashboard.upcoming.field.days'),
              value: 30,
              min: 1,
              max: 365,
              step: 1,
              help: t('dashboard.upcoming.field.days_help'),
            },
          ],
          defaultConfig: {
            title: t('dashboard.upcoming.title'),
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
