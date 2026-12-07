import { currencySymbol } from '@/domain/currency'

/** 金额展示格式化，缺失时显示占位符；未指定币种时按 CNY 处理。 */
export function formatAmount(amount?: number, currency?: string): string {
  if (amount === undefined || amount === null || Number.isNaN(amount)) {
    return '—'
  }
  const formatted = new Intl.NumberFormat('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(amount)
  return `${currencySymbol(currency)}${formatted}`
}
