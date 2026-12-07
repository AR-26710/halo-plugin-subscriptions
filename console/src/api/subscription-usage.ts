import { subscriptionApiClient } from '@/api'
import {
  findSubscriptionUsingPlan as findSubscriptionUsingPlanApi,
  getAppendStart,
} from '@/api/console'
import type { Subscription } from '@/api/generated'

export interface EnsureSubscriptionParams {
  planId: string
  accountId?: string
  providerId?: string
  providerName?: string
}

/**
 * 查找同一账户下使用指定套餐模板的订阅。
 *
 * <p>随附会员生成的权益周期带有 parentPeriodId，不计入套餐归属，避免把主套餐订阅误判为随附套餐。
 */
export async function findSubscriptionUsingPlan(
  accountId: string | undefined,
  providerId: string | undefined,
  planId: string,
  excludeSubscriptionId?: string,
): Promise<Subscription | undefined> {
  const found = await findSubscriptionUsingPlanApi({
    accountId,
    providerId,
    planId,
    excludeName: excludeSubscriptionId,
  })
  return found ?? undefined
}

/**
 * 返回该订阅已有权益周期的最晚结束时间，用于顺延追加。
 *
 * <p>没有历史周期时回退到 fallbackStart。
 */
export async function getSubscriptionAppendStart(
  subscriptionId: string,
  fallbackStart: string,
): Promise<string> {
  const start = await getAppendStart({ subscriptionId })
  return start ?? fallbackStart
}

/**
 * 返回同一账户下该套餐所有已有周期的最晚结束时间。
 *
 * <p>用于兼容历史重复订阅：即使历史周期不在即将追加的订阅里，也能按最晚结束时间顺延，避免时间重叠。
 */
export async function getPlanAppendStart(
  planId: string,
  accountId?: string,
  providerId?: string,
): Promise<string | undefined> {
  const start = await getAppendStart({ planId, accountId, providerId })
  return start ?? undefined
}

/** 已存在使用该套餐的订阅则复用，否则为随附会员自动创建订阅。 */
export async function ensureSubscriptionUsingPlan(
  params: EnsureSubscriptionParams,
): Promise<Subscription> {
  const existing = await findSubscriptionUsingPlan(
    params.accountId,
    params.providerId,
    params.planId,
  )
  if (existing) return existing

  const { data } = await subscriptionApiClient.createSubscription({
    subscription: {
      apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
      kind: 'Subscription',
      metadata: { generateName: 'subscription-', name: '' },
      spec: {
        planId: params.planId,
        accountId: params.accountId,
        providerId: params.providerId,
        provider: params.providerName,
        autoCreated: true,
      },
    } as Subscription,
  })
  return data
}
