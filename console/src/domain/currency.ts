export type CurrencyCode =
  | 'CNY'
  | 'USD'
  | 'EUR'
  | 'GBP'
  | 'JPY'
  | 'HKD'
  | 'KRW'
  | 'SGD'
  | 'AUD'
  | 'CAD'
  | 'TWD'

export const DEFAULT_CURRENCY: CurrencyCode = 'CNY'

interface CurrencyOption {
  label: string
  symbol: string
  value: CurrencyCode
}

/** 选项顺序与后端 Currencies 保持一致。 */
export const CURRENCY_OPTIONS: CurrencyOption[] = [
  { label: '人民币 (CNY)', symbol: '¥', value: 'CNY' },
  { label: '美元 (USD)', symbol: '$', value: 'USD' },
  { label: '欧元 (EUR)', symbol: '€', value: 'EUR' },
  { label: '英镑 (GBP)', symbol: '£', value: 'GBP' },
  { label: '日元 (JPY)', symbol: 'JP¥', value: 'JPY' },
  { label: '港元 (HKD)', symbol: 'HK$', value: 'HKD' },
  { label: '韩元 (KRW)', symbol: '₩', value: 'KRW' },
  { label: '新加坡元 (SGD)', symbol: 'S$', value: 'SGD' },
  { label: '澳元 (AUD)', symbol: 'A$', value: 'AUD' },
  { label: '加元 (CAD)', symbol: 'C$', value: 'CAD' },
  { label: '新台币 (TWD)', symbol: 'NT$', value: 'TWD' },
]

const CURRENCY_CODES = CURRENCY_OPTIONS.map((option) => option.value)

export function normalizeCurrency(code?: string): CurrencyCode {
  const upper = code?.trim().toUpperCase()
  return CURRENCY_CODES.find((item) => item === upper) ?? DEFAULT_CURRENCY
}

export function currencyLabel(code?: string): string {
  const option = CURRENCY_OPTIONS.find((item) => item.value === normalizeCurrency(code))
  return option ? option.label.replace(/\s*\([^)]*\)$/, '') : ''
}

export function currencySymbol(code?: string): string {
  const option = CURRENCY_OPTIONS.find((item) => item.value === normalizeCurrency(code))
  return option?.symbol ?? '¥'
}
