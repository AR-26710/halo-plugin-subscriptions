import PlatformIcon from '@/components/shared/PlatformIcon.vue'
import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'

describe('PlatformIcon', () => {
  it('renders no icon when image is missing or blank', () => {
    for (const props of [undefined, {}, { image: '   ' }]) {
      const wrapper = mount(PlatformIcon, { props })

      expect(wrapper.find('.platform-icon').exists()).toBe(false)
      expect(wrapper.find('img').exists()).toBe(false)
    }
  })

  it('renders the image', () => {
    const wrapper = mount(PlatformIcon, { props: { image: '/uploads/icon.png' } })

    expect(wrapper.find('img').attributes('src')).toBe('/uploads/icon.png')
  })

  it('trims the image address', () => {
    const wrapper = mount(PlatformIcon, { props: { image: ' /uploads/icon.png ' } })

    expect(wrapper.find('img').attributes('src')).toBe('/uploads/icon.png')
  })
})
