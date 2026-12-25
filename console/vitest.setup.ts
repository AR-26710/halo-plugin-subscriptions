import { beforeEach } from 'vitest'
import { setLanguage } from '@/locales'

// 现有单测断言中文界面文案，统一在用例开始前固定为中文。
beforeEach(() => {
  setLanguage('zh-CN')
})
