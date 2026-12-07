import {
  TransactionSpecTransactionTypeEnum,
  TransactionSpecPriceTypeEnum,
  TransactionSpecStatusEnum,
  EntitlementPeriodSpecPeriodTypeEnum,
  EntitlementPeriodSpecSourceEnum,
  EntitlementPeriodSpecStatusEnum,
} from '@/api/generated'
import type {
  TransactionSpecTransactionTypeEnum as TxnType,
  TransactionSpecPriceTypeEnum as PriceType,
  TransactionSpecStatusEnum as TxnStatus,
  EntitlementPeriodSpecPeriodTypeEnum as EpPeriodType,
  EntitlementPeriodSpecSourceEnum as EpSource,
  EntitlementPeriodSpecStatusEnum as EpStatus,
} from '@/api/generated'

// ============ 交易类型 ============
export const TRANSACTION_TYPE_OPTIONS: Array<{ label: string; value: TxnType }> = [
  { label: '正常扣费', value: TransactionSpecTransactionTypeEnum.Charge },
  { label: '全额退款', value: TransactionSpecTransactionTypeEnum.Refund },
  { label: '部分退款', value: TransactionSpecTransactionTypeEnum.PartialRefund },
  { label: '赠送权益', value: TransactionSpecTransactionTypeEnum.Gift },
  { label: '人工调整', value: TransactionSpecTransactionTypeEnum.ManualAdjustment },
  { label: '试用转正式', value: TransactionSpecTransactionTypeEnum.TrialConversion },
  { label: '按量补扣', value: TransactionSpecTransactionTypeEnum.UsageCredit },
]

export function transactionTypeLabel(type?: string): string {
  return TRANSACTION_TYPE_OPTIONS.find((item) => item.value === type)?.label ?? type ?? '未知'
}

// ============ 价格类型 ============
export const PRICE_TYPE_OPTIONS: Array<{ label: string; value: PriceType }> = [
  { label: '标准价格', value: TransactionSpecPriceTypeEnum.Standard },
  { label: '促销价格', value: TransactionSpecPriceTypeEnum.Promotional },
  { label: '折扣价格', value: TransactionSpecPriceTypeEnum.Discounted },
  { label: '体验价格', value: TransactionSpecPriceTypeEnum.Trial },
  { label: '免费', value: TransactionSpecPriceTypeEnum.Free },
  { label: '自定义', value: TransactionSpecPriceTypeEnum.Custom },
]

export function priceTypeLabel(type?: string): string {
  return PRICE_TYPE_OPTIONS.find((item) => item.value === type)?.label ?? type ?? '未知'
}

// ============ 交易状态 ============
export const TRANSACTION_STATUS_OPTIONS: Array<{ label: string; value: TxnStatus }> = [
  { label: '待处理', value: TransactionSpecStatusEnum.Pending },
  { label: '已完成', value: TransactionSpecStatusEnum.Completed },
  { label: '处理中', value: TransactionSpecStatusEnum.Processing },
  { label: '失败', value: TransactionSpecStatusEnum.Failed },
  { label: '已取消', value: TransactionSpecStatusEnum.Cancelled },
  { label: '已退款', value: TransactionSpecStatusEnum.Refunded },
  { label: '部分退款', value: TransactionSpecStatusEnum.PartiallyRefunded },
]

export function transactionStatusLabel(status?: string): string {
  return TRANSACTION_STATUS_OPTIONS.find((item) => item.value === status)?.label ?? status ?? '未知'
}

// ============ 权益周期类型 ============
export const PERIOD_TYPE_OPTIONS: Array<{ label: string; value: EpPeriodType }> = [
  { label: '试用期', value: EntitlementPeriodSpecPeriodTypeEnum.Trial },
  { label: '促销期', value: EntitlementPeriodSpecPeriodTypeEnum.Promotional },
  { label: '常规期', value: EntitlementPeriodSpecPeriodTypeEnum.Regular },
  { label: '延期', value: EntitlementPeriodSpecPeriodTypeEnum.Extension },
  { label: '人工调整', value: EntitlementPeriodSpecPeriodTypeEnum.ManualAdjustment },
  { label: '赠送', value: EntitlementPeriodSpecPeriodTypeEnum.Gift },
  { label: '补偿', value: EntitlementPeriodSpecPeriodTypeEnum.Compensation },
]

export function periodTypeLabel(type?: string): string {
  return PERIOD_TYPE_OPTIONS.find((item) => item.value === type)?.label ?? type ?? '未知'
}

// ============ 权益来源 ============
export const PERIOD_SOURCE_OPTIONS: Array<{ label: string; value: EpSource }> = [
  { label: '购买', value: EntitlementPeriodSpecSourceEnum.Purchase },
  { label: '注册试用', value: EntitlementPeriodSpecSourceEnum.TrialSignup },
  { label: '自动续费', value: EntitlementPeriodSpecSourceEnum.AutoRenewal },
  { label: '手动续费', value: EntitlementPeriodSpecSourceEnum.ManualRenewal },
  { label: '赠送', value: EntitlementPeriodSpecSourceEnum.Gift },
  { label: '促销活动', value: EntitlementPeriodSpecSourceEnum.Promotion },
  { label: '人工调整', value: EntitlementPeriodSpecSourceEnum.ManualAdjustment },
  { label: '补偿', value: EntitlementPeriodSpecSourceEnum.Compensation },
  { label: '退款补偿', value: EntitlementPeriodSpecSourceEnum.Refund },
]

export function periodSourceLabel(source?: string): string {
  return PERIOD_SOURCE_OPTIONS.find((item) => item.value === source)?.label ?? source ?? '未知'
}

// ============ 权益状态 ============
export const ENTITLEMENT_STATUS_OPTIONS: Array<{ label: string; value: EpStatus }> = [
  { label: '待生效', value: EntitlementPeriodSpecStatusEnum.Pending },
  { label: '生效中', value: EntitlementPeriodSpecStatusEnum.Active },
  { label: '已过期', value: EntitlementPeriodSpecStatusEnum.Expired },
  { label: '已撤销', value: EntitlementPeriodSpecStatusEnum.Revoked },
  { label: '已暂停', value: EntitlementPeriodSpecStatusEnum.Paused },
]

export function entitlementStatusLabel(status?: string): string {
  return ENTITLEMENT_STATUS_OPTIONS.find((item) => item.value === status)?.label ?? status ?? '未知'
}

/**
 * 参与有效期判定的权益周期字段。
 */
export interface EntitlementWindow {
  status?: string
  startDate?: string
  endDate?: string
}

function toTimestamp(value?: string): number | undefined {
  if (!value) return undefined
  const time = new Date(value).getTime()
  return Number.isNaN(time) ? undefined : time
}

/**
 * 按有效期推导权益周期状态。
 *
 * <p>开始时间未到时显示为待生效，结束时间已过时显示为已过期；处于有效期内的周期保留原有状态。
 * 已撤销属于人工状态，不会被时间覆盖。后端会定期把过期状态落库，这里保证列表展示实时准确。
 *
 * @param period 权益周期（至少包含状态与起止时间）
 * @param now 当前时间，便于测试注入
 * @returns 展示用状态
 */
export function effectiveEntitlementStatus(
  period: EntitlementWindow,
  now: Date = new Date(),
): string | undefined {
  const status = period.status
  if (!status) return status
  if (status === EntitlementPeriodSpecStatusEnum.Revoked) return status

  const start = toTimestamp(period.startDate)
  const end = toTimestamp(period.endDate)
  if (start === undefined && end === undefined) return status

  const current = now.getTime()
  if (start !== undefined && current < start) return EntitlementPeriodSpecStatusEnum.Pending
  if (end !== undefined && current > end) return EntitlementPeriodSpecStatusEnum.Expired
  return status
}
