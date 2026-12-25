import { localizedOptions } from '@/locales'

export const PAYMENT_TYPE_OPTIONS: Array<{ label: string; value: string }> = localizedOptions([
  { key: 'billing.payment_type.fixed', value: 'fixed' },
  { key: 'billing.payment_type.tiered', value: 'tiered' },
  { key: 'billing.payment_type.variable', value: 'variable' },
  { key: 'billing.payment_type.metered', value: 'metered' },
  { key: 'enum.free', value: 'free' },
])

export const RENEWAL_TYPE_OPTIONS: Array<{ label: string; value: string }> = localizedOptions([
  { key: 'enum.auto_renewal', value: 'auto_renew' },
  { key: 'enum.manual_renewal', value: 'manual_renew' },
  { key: 'billing.renewal_type.non_renewing', value: 'non_renewing' },
  { key: 'billing.renewal_type.usage_billed', value: 'usage_billed' },
  { key: 'common.unknown', value: 'unknown' },
])
