import { t } from '@/locales'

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
  { get label() { return t('currency.cny') }, symbol: '¥', value: 'CNY' },
  { get label() { return t('currency.usd') }, symbol: '$', value: 'USD' },
  { get label() { return t('currency.eur') }, symbol: '€', value: 'EUR' },
  { get label() { return t('currency.gbp') }, symbol: '£', value: 'GBP' },
  { get label() { return t('currency.jpy') }, symbol: 'JP¥', value: 'JPY' },
  { get label() { return t('currency.hkd') }, symbol: 'HK$', value: 'HKD' },
  { get label() { return t('currency.krw') }, symbol: '₩', value: 'KRW' },
  { get label() { return t('currency.sgd') }, symbol: 'S$', value: 'SGD' },
  { get label() { return t('currency.aud') }, symbol: 'A$', value: 'AUD' },
  { get label() { return t('currency.cad') }, symbol: 'C$', value: 'CAD' },
  { get label() { return t('currency.twd') }, symbol: 'NT$', value: 'TWD' },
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
