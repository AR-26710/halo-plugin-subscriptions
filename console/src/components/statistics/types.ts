export type StatMetric = 'amount' | 'count'

export interface KpiItem {
  label: string
  value: string
  sub?: string
  /** 0-1，渲染一条细进度条。 */
  meter?: number
  tone?: 'default' | 'warning'
}

export interface TransactionRow {
  id: string
  time: string
  name: string
  subscription: string
  provider: string
  type: string
  amount?: number
  currency?: string
  status?: string
}

/** 与参考项目用量统计一致的品牌色，用于图表、排行榜与热力图。 */
export const STAT_ACCENT = '#4ccba0'

export const STAT_CATEGORY_COLORS = [
  '#4ccba0',
  '#6366f1',
  '#f59e0b',
  '#38bdf8',
  '#f472b6',
  '#a78bfa',
  '#fb7185',
  '#2dd4bf',
] as const

export const STAT_OTHER_COLOR = '#cbd5e1'

export function statCategoryColor(key: string, categories: readonly string[]): string {
  if (key === '__other__') return STAT_OTHER_COLOR
  const index = categories.indexOf(key)
  const color = STAT_CATEGORY_COLORS[(index < 0 ? 0 : index) % STAT_CATEGORY_COLORS.length]
  return color ?? STAT_ACCENT
}
