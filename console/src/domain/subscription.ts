export const PAYMENT_TYPE_OPTIONS: Array<{ label: string; value: string }> = [
  { label: '固定费用', value: 'fixed' },
  { label: '阶梯定价', value: 'tiered' },
  { label: '浮动费用', value: 'variable' },
  { label: '用量计费', value: 'metered' },
  { label: '免费', value: 'free' },
]

export const RENEWAL_TYPE_OPTIONS: Array<{ label: string; value: string }> = [
  { label: '自动续费', value: 'auto_renew' },
  { label: '手动续费', value: 'manual_renew' },
  { label: '不续费', value: 'non_renewing' },
  { label: '按使用量结算', value: 'usage_billed' },
  { label: '未知', value: 'unknown' },
]
