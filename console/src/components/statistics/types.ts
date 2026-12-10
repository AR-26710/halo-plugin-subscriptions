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

/**
 * 图表类别色板：用于区分不同供应商/订阅的可视化颜色。
 * 保持 OKLCH 选定的高区分度色调，在浅色/深色下对比度自动跟随。
 */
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

/**
 * "其他" 分类的颜色引用。通过 CSS 变量在浅色/深色之间切换，
 * 宿主样式会提供 --stat-other-color。若组件未声明，则回落到中性色。
 */
export const STAT_OTHER_COLOR = 'var(--stat-other-color, #cbd5e1)'

export function statCategoryColor(key: string, categories: readonly string[]): string {
  if (key === '__other__') return STAT_OTHER_COLOR
  const index = categories.indexOf(key)
  return STAT_CATEGORY_COLORS[(index < 0 ? 0 : index) % STAT_CATEGORY_COLORS.length] ?? STAT_OTHER_COLOR
}
