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
import { localizedOptions, t } from '@/locales'

// ============ 交易类型 ============
export const TRANSACTION_TYPE_OPTIONS: Array<{ label: string; value: TxnType }> = localizedOptions([
  { key: 'transaction.type.charge', value: TransactionSpecTransactionTypeEnum.Charge },
  { key: 'transaction.type.refund', value: TransactionSpecTransactionTypeEnum.Refund },
  { key: 'enum.partial_refund', value: TransactionSpecTransactionTypeEnum.PartialRefund },
  { key: 'transaction.type.gift_entitlement', value: TransactionSpecTransactionTypeEnum.Gift },
  { key: 'enum.manual_adjustment', value: TransactionSpecTransactionTypeEnum.ManualAdjustment },
  { key: 'transaction.type.trial_conversion', value: TransactionSpecTransactionTypeEnum.TrialConversion },
  { key: 'transaction.type.usage_credit', value: TransactionSpecTransactionTypeEnum.UsageCredit },
])

export function transactionTypeLabel(type?: string): string {
  return (
    TRANSACTION_TYPE_OPTIONS.find((item) => item.value === type)?.label ?? type ?? t('common.unknown')
  )
}

// ============ 价格类型 ============
export const PRICE_TYPE_OPTIONS: Array<{ label: string; value: PriceType }> = localizedOptions([
  { key: 'transaction.price_type.standard', value: TransactionSpecPriceTypeEnum.Standard },
  { key: 'transaction.price_type.promotional', value: TransactionSpecPriceTypeEnum.Promotional },
  { key: 'transaction.price_type.discounted', value: TransactionSpecPriceTypeEnum.Discounted },
  { key: 'transaction.price_type.trial', value: TransactionSpecPriceTypeEnum.Trial },
  { key: 'enum.free', value: TransactionSpecPriceTypeEnum.Free },
  { key: 'transaction.price_type.custom', value: TransactionSpecPriceTypeEnum.Custom },
])

export function priceTypeLabel(type?: string): string {
  return PRICE_TYPE_OPTIONS.find((item) => item.value === type)?.label ?? type ?? t('common.unknown')
}

// ============ 交易状态 ============
export const TRANSACTION_STATUS_OPTIONS: Array<{ label: string; value: TxnStatus }> =
  localizedOptions([
    { key: 'transaction.status.pending', value: TransactionSpecStatusEnum.Pending },
    { key: 'transaction.status.completed', value: TransactionSpecStatusEnum.Completed },
    { key: 'transaction.status.processing', value: TransactionSpecStatusEnum.Processing },
    { key: 'transaction.status.failed', value: TransactionSpecStatusEnum.Failed },
    { key: 'transaction.status.cancelled', value: TransactionSpecStatusEnum.Cancelled },
    { key: 'transaction.status.refunded', value: TransactionSpecStatusEnum.Refunded },
    { key: 'enum.partial_refund', value: TransactionSpecStatusEnum.PartiallyRefunded },
  ])

export function transactionStatusLabel(status?: string): string {
  return (
    TRANSACTION_STATUS_OPTIONS.find((item) => item.value === status)?.label ??
    status ??
    t('common.unknown')
  )
}

// ============ 权益周期类型 ============
export const PERIOD_TYPE_OPTIONS: Array<{ label: string; value: EpPeriodType }> =
  localizedOptions([
    { key: 'entitlement.period_type.trial', value: EntitlementPeriodSpecPeriodTypeEnum.Trial },
    { key: 'entitlement.period_type.promotional', value: EntitlementPeriodSpecPeriodTypeEnum.Promotional },
    { key: 'entitlement.period_type.regular', value: EntitlementPeriodSpecPeriodTypeEnum.Regular },
    { key: 'entitlement.period_type.extension', value: EntitlementPeriodSpecPeriodTypeEnum.Extension },
    { key: 'enum.manual_adjustment', value: EntitlementPeriodSpecPeriodTypeEnum.ManualAdjustment },
    { key: 'enum.gift', value: EntitlementPeriodSpecPeriodTypeEnum.Gift },
    { key: 'enum.compensation', value: EntitlementPeriodSpecPeriodTypeEnum.Compensation },
  ])

export function periodTypeLabel(type?: string): string {
  return PERIOD_TYPE_OPTIONS.find((item) => item.value === type)?.label ?? type ?? t('common.unknown')
}

// ============ 权益来源 ============
export const PERIOD_SOURCE_OPTIONS: Array<{ label: string; value: EpSource }> =
  localizedOptions([
    { key: 'entitlement.source.purchase', value: EntitlementPeriodSpecSourceEnum.Purchase },
    { key: 'entitlement.source.trial_signup', value: EntitlementPeriodSpecSourceEnum.TrialSignup },
    { key: 'enum.auto_renewal', value: EntitlementPeriodSpecSourceEnum.AutoRenewal },
    { key: 'enum.manual_renewal', value: EntitlementPeriodSpecSourceEnum.ManualRenewal },
    { key: 'enum.gift', value: EntitlementPeriodSpecSourceEnum.Gift },
    { key: 'entitlement.source.promotion', value: EntitlementPeriodSpecSourceEnum.Promotion },
    { key: 'enum.manual_adjustment', value: EntitlementPeriodSpecSourceEnum.ManualAdjustment },
    { key: 'enum.compensation', value: EntitlementPeriodSpecSourceEnum.Compensation },
    { key: 'entitlement.source.refund_compensation', value: EntitlementPeriodSpecSourceEnum.Refund },
  ])

export function periodSourceLabel(source?: string): string {
  return PERIOD_SOURCE_OPTIONS.find((item) => item.value === source)?.label ?? source ?? t('common.unknown')
}

// ============ 权益状态 ============
export const ENTITLEMENT_STATUS_OPTIONS: Array<{ label: string; value: EpStatus }> =
  localizedOptions([
    { key: 'entitlement.status.pending', value: EntitlementPeriodSpecStatusEnum.Pending },
    { key: 'entitlement.status.active', value: EntitlementPeriodSpecStatusEnum.Active },
    { key: 'entitlement.status.expired', value: EntitlementPeriodSpecStatusEnum.Expired },
    { key: 'entitlement.status.revoked', value: EntitlementPeriodSpecStatusEnum.Revoked },
    { key: 'entitlement.status.paused', value: EntitlementPeriodSpecStatusEnum.Paused },
  ])

export function entitlementStatusLabel(status?: string): string {
  return ENTITLEMENT_STATUS_OPTIONS.find((item) => item.value === status)?.label ?? status ?? t('common.unknown')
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
