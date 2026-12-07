/**
 * 关键词匹配：忽略大小写与首尾空白，任一字段命中即返回 true；关键词为空时全部通过。
 *
 * 供订阅与平台列表共用，避免两处筛选规则漂移。
 */
export function matchesKeyword(
  fields: Array<string | undefined | null>,
  keyword: string,
): boolean {
  const search = (keyword || '').trim().toLowerCase()
  if (!search) {
    return true
  }
  return fields.filter(Boolean).join(' ').toLowerCase().includes(search)
}
