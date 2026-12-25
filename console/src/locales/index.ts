import { resolveComponentsLocale, useComponentsI18n } from '@halo-dev/components'
import { createI18n } from 'vue-i18n'
import { watch } from 'vue'

export type PluginLocale = 'zh-CN' | 'en'

interface LocaleConfig {
  code: PluginLocale
  /** 相对于当前目录的语言包文件名。 */
  file: string
}

/**
 * 支持的语言包，组织方式与 Halo 控制台的 `src/locales` 保持一致：
 * 新增语言只需在同目录放置一个 `<code>.json` 并在此登记。
 */
export const SUPPORTED_LOCALES: LocaleConfig[] = [
  { code: 'en', file: 'en.json' },
  { code: 'zh-CN', file: 'zh-CN.json' },
]

/** 兜底语言，与 Halo 控制台一致使用英文。 */
export const FALLBACK_LOCALE: PluginLocale = 'en'

/**
 * 语言包随插件包一起加载。控制台使用异步分包加载，但插件在 `definePlugin`
 * 期间就需要同步翻译路由标题与菜单名称，因此这里使用同步加载。
 */
const localeModules = import.meta.glob<{ default: Record<string, string> }>('./*.json', {
  eager: true,
})

function loadLocaleMessages(file: string): Record<string, string> {
  const module = localeModules[`./${file}`]
  if (!module) {
    throw new Error(`Locale file ${file} not found`)
  }
  return module.default
}

const i18n = createI18n({
  legacy: false,
  locale: resolveLocale(),
  fallbackLocale: FALLBACK_LOCALE,
  messages: Object.fromEntries(
    SUPPORTED_LOCALES.map(({ code, file }) => [code, loadLocaleMessages(file)]),
  ),
  missingWarn: import.meta.env.DEV,
  fallbackWarn: false,
})

function getCookie(name: string): string | null {
  const match = document.cookie.match(new RegExp(`(^| )${name}=([^;]+)`))
  return match?.[2] ? decodeURIComponent(match[2]) : null
}

/** 与控制台一致：优先使用服务端写入的语言 Cookie，其次使用浏览器语言。 */
export function getEnvironmentLanguage(): string {
  return getCookie('language') || navigator.language
}

/**
 * 把任意语言标记（`zh`、`zh-TW`、`en-US` 等）归一到插件支持的语言。
 *
 * <p>插件目前只提供简体中文与英文两套文案，繁体与其他语言分别回退到简体中文与英文。
 */
export function resolveLocale(language?: string): PluginLocale {
  return resolveComponentsLocale(language || getEnvironmentLanguage()) === 'en' ? 'en' : 'zh-CN'
}

/** 切换插件界面语言，对应控制台的 `setLanguage`。 */
export function setLanguage(language?: string): void {
  i18n.global.locale.value = resolveLocale(language)
}

export function getLocale(): PluginLocale {
  return i18n.global.locale.value as PluginLocale
}

/**
 * 翻译界面文案。
 *
 * <p>key 使用 `<模块>.<分组>.<名称>` 命名空间（如 `subscription.list.found`），
 * 与 Halo 控制台的词典组织方式一致，支持 `{name}` 占位符插值。
 * 在模板或 computed 中调用时会跟踪语言状态，切换语言后自动重新渲染。
 */
export function t(key: string, params?: Record<string, string | number>): string {
  if (params === undefined) {
    return i18n.global.t(key)
  }
  return i18n.global.t(key, params)
}

/**
 * 插件内的语言随控制台切换实时生效：控制台切换语言时会更新组件库语言，
 * 插件监听该状态并同步自己的词典。
 */
const hostI18n = useComponentsI18n()

watch(hostI18n.locale, (language) => {
  setLanguage(language)
})

export function usePluginI18n() {
  return {
    locale: i18n.global.locale,
    t,
  }
}

export interface LocalizedOption<T> {
  label: string
  value: T
}

/**
 * 把 `{ key: '<词典 key>', value }` 列表转换为带响应式 label 的选项列表。
 *
 * <p>label 使用 getter 在读取时翻译，保留现有选项常量结构的同时支持语言切换。
 */
export function localizedOptions<T>(
  entries: Array<{ key: string; value: T }>,
): Array<LocalizedOption<T>> {
  return entries.map(({ key, value }) => ({
    get label() {
      return t(key)
    },
    value,
  }))
}
