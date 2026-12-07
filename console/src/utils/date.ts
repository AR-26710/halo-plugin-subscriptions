/** 数字补零到两位，用于统一后台日期/时间展示口径。 */
function pad2(value: number): string {
  return String(value).padStart(2, '0')
}

/**
 * 日期展示：YYYY-MM-DD，月、日均补零两位。
 * 缺失时返回占位符，解析失败时回退到原始字符串的日期片段，避免展示 Invalid Date。
 */
export function formatDate(value?: string | null): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value.slice(0, 10)
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}`
}

/**
 * 日期时间展示：YYYY-MM-DD HH:mm，年外各字段均补零两位。
 * 缺失时返回占位符，解析失败时回退到原始字符串的日期时间片段。
 */
export function formatDateTime(value?: string | null): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value.slice(0, 16)
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())} ${pad2(date.getHours())}:${pad2(date.getMinutes())}`
}
