import {
  PlanPriceBillingCycleEnum as BillingCycleValues,
  PlanPriceCustomIntervalUnitEnum as CustomIntervalUnitValues,
} from '@/api/generated'
import type {
  PlanPrice,
  PlanPriceBillingCycleEnum,
  PlanPriceCustomIntervalUnitEnum,
} from '@/api/generated'

export type BillingCycle = PlanPriceBillingCycleEnum
export type CustomIntervalUnit = PlanPriceCustomIntervalUnitEnum

export const BILLING_CYCLE_OPTIONS: Array<{ label: string; value: BillingCycle }> = [
  { label: '每周', value: BillingCycleValues.Weekly },
  { label: '每月', value: BillingCycleValues.Monthly },
  { label: '每季度', value: BillingCycleValues.Quarterly },
  { label: '每半年', value: BillingCycleValues.SemiAnnual },
  { label: '每年', value: BillingCycleValues.Yearly },
  { label: '每日', value: BillingCycleValues.Daily },
  { label: '自定义周期', value: BillingCycleValues.Custom },
  { label: '一次性付款', value: BillingCycleValues.OneTime },
  { label: '按使用量计费', value: BillingCycleValues.UsageBased },
  { label: '不规则续费', value: BillingCycleValues.Irregular },
]

export const CUSTOM_INTERVAL_UNIT_OPTIONS: Array<{
  label: string
  value: CustomIntervalUnit
}> = [
  { label: '天', value: CustomIntervalUnitValues.Day },
  { label: '周', value: CustomIntervalUnitValues.Week },
  { label: '个月', value: CustomIntervalUnitValues.Month },
  { label: '年', value: CustomIntervalUnitValues.Year },
]

export function billingCycleLabel(
  cycle?: string,
  customInterval?: number,
  customIntervalUnit?: string,
): string {
  if (cycle === BillingCycleValues.Custom) {
    const unit = CUSTOM_INTERVAL_UNIT_OPTIONS.find((item) => item.value === customIntervalUnit)
    if (unit && customInterval && customInterval > 0) {
      return `每 ${customInterval} ${unit.label}`
    }
    return '自定义周期'
  }
  return BILLING_CYCLE_OPTIONS.find((item) => item.value === cycle)?.label || '未设置'
}

type BillingCyclePlan = Pick<PlanPrice, 'billingCycle' | 'customInterval' | 'customIntervalUnit'>

export function calculateBillingCycleEnd(
  startDate: string,
  plan?: BillingCyclePlan,
): Date | undefined {
  if (!plan) return undefined

  const end = new Date(startDate)
  if (Number.isNaN(end.getTime())) return undefined

  switch (plan.billingCycle) {
    case BillingCycleValues.Daily:
      end.setDate(end.getDate() + 1)
      return end
    case BillingCycleValues.Weekly:
      end.setDate(end.getDate() + 7)
      return end
    case BillingCycleValues.Monthly:
      return addCalendarMonths(end, 1)
    case BillingCycleValues.Quarterly:
      return addCalendarMonths(end, 3)
    case BillingCycleValues.SemiAnnual:
      return addCalendarMonths(end, 6)
    case BillingCycleValues.Yearly:
      return addCalendarMonths(end, 12)
    case BillingCycleValues.Custom: {
      const interval = plan.customInterval
      if (!interval || !Number.isInteger(interval) || interval <= 0) return undefined

      switch (plan.customIntervalUnit) {
        case CustomIntervalUnitValues.Day:
          end.setDate(end.getDate() + interval)
          return end
        case CustomIntervalUnitValues.Week:
          end.setDate(end.getDate() + interval * 7)
          return end
        case CustomIntervalUnitValues.Month:
          return addCalendarMonths(end, interval)
        case CustomIntervalUnitValues.Year:
          return addCalendarMonths(end, interval * 12)
        default:
          return undefined
      }
    }
    default:
      return undefined
  }
}

function addCalendarMonths(date: Date, months: number): Date {
  const day = date.getDate()
  date.setDate(1)
  date.setMonth(date.getMonth() + months)
  const lastDay = new Date(date.getFullYear(), date.getMonth() + 1, 0).getDate()
  date.setDate(Math.min(day, lastDay))
  return date
}
