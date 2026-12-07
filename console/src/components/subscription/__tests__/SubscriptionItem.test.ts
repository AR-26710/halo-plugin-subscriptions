import type { Subscription } from '@/api/generated'
import type { ReferenceNameMaps } from '@/domain/references'
import SubscriptionItem from '@/components/subscription/SubscriptionItem.vue'
import { mount } from '@vue/test-utils'
import { describe, expect, it, vi } from 'vitest'

const subscription: Subscription = {
  apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
  kind: 'Subscription',
  metadata: { name: 'subscription-id' },
  spec: {
    providerId: 'provider-id',
    provider: '旧供应商',
    accountId: 'account-id',
    planId: 'plan-id',
  },
}

const names: ReferenceNameMaps = {
  providers: new Map([['provider-id', '配置供应商']]),
  accounts: new Map([['account-id', '家庭账户']]),
  plans: new Map([['plan-id', '标准套餐']]),
  categories: new Map(),
  models: new Map(),
  benefitTypes: new Map(),
  paymentMethods: new Map(),
  tags: new Map(),
}

vi.mock('@halo-dev/components', () => ({
  VEntity: {
    template: `
      <div>
        <slot name="start" />
        <slot name="end" />
        <slot name="dropdownItems" />
      </div>
    `,
  },
  VEntityField: {
    props: ['title', 'description'],
    emits: ['click'],
    template: `
      <button
        type="button"
        data-test="entity-field"
        :data-title="title"
        @click="$emit('click')"
      >
        {{ title }} {{ description }}
      </button>
    `,
  },
  VDropdownDivider: { template: '<hr />' },
  VDropdownItem: {
    props: ['type'],
    emits: ['click'],
    template: `
      <button type="button" data-test="dropdown-item" @click="$emit('click')">
        <slot />
      </button>
    `,
  },
}))

function mountItem(readonly?: boolean, showProvider?: boolean, data: Subscription = subscription) {
  return mount(SubscriptionItem, {
    props: {
      subscription: data,
      names,
      ...(readonly === undefined ? {} : { readonly }),
      ...(showProvider === undefined ? {} : { showProvider }),
    },
  })
}

describe('SubscriptionItem', () => {
  it('resolves provider and account display names', () => {
    const wrapper = mountItem(true)

    expect(wrapper.find('[data-title="配置供应商"]').exists()).toBe(true)
    expect(wrapper.find('[data-title="旧供应商"]').exists()).toBe(false)
    expect(wrapper.find('[data-title="家庭账户"]').exists()).toBe(true)
    expect(wrapper.find('[data-title="标准套餐"]').exists()).toBe(true)
  })

  it('hides the provider field when showProvider is false', () => {
    const wrapper = mountItem(true, false)

    expect(wrapper.find('[data-title="配置供应商"]').exists()).toBe(false)
    expect(wrapper.find('[data-title="旧供应商"]').exists()).toBe(false)
    expect(wrapper.find('[data-title="标准套餐"]').exists()).toBe(true)
  })

  it('does not expose editing or deletion in readonly mode', async () => {
    const wrapper = mountItem(true)

    await wrapper.find('[data-title="标准套餐"]').trigger('click')

    expect(wrapper.emitted('edit')).toBeUndefined()
    expect(wrapper.emitted('delete')).toBeUndefined()
    expect(wrapper.findAll('[data-test="dropdown-item"]')).toHaveLength(0)
  })

  it('keeps editing and deletion available in management mode', async () => {
    const wrapper = mountItem()
    const dropdownItems = wrapper.findAll('[data-test="dropdown-item"]')

    expect(dropdownItems).toHaveLength(3)
    await wrapper.find('[data-title="标准套餐"]').trigger('click')
    await dropdownItems[0]?.trigger('click')
    await dropdownItems[1]?.trigger('click')
    await dropdownItems[2]?.trigger('click')

    expect(wrapper.emitted('view-detail')).toEqual([[subscription], [subscription]])
    expect(wrapper.emitted('edit')).toEqual([[subscription]])
    expect(wrapper.emitted('delete')).toEqual([[subscription]])
  })
})
