import { currencySymbol } from '@/domain/currency'
import { getLocale } from '@/locales'

/** 金额展示格式化，缺失时显示占位符；未指定币种时按 CNY 处理。 */
export function formatAmount(amount?: number, currency?: string): string {
  if (amount === undefined || amount === null || Number.isNaN(amount)) {
    return '—'
  }
  const formatted = new Intl.NumberFormat(getLocale(), {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(amount)
  return `${currencySymbol(currency)}${formatted}`
}

/** 把表单输入的金额转换为数字；空值或非法值返回 undefined。 */
export function normalizeAmount(value: unknown): number | undefined {
  if (value === undefined || value === null || value === '') {
    return undefined
  }
  const amount = Number(value)
  return Number.isFinite(amount) ? amount : undefined
}
