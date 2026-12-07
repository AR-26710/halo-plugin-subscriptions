import type { Plan, Subscription } from '@/api/generated'
import EntitlementPeriodEditingModal from '@/components/entitlement/EntitlementPeriodEditingModal.vue'
import { emptySubscriptionReferences } from '@/domain/references'
import { flushPromises, mount } from '@vue/test-utils'
import { defineComponent } from 'vue'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  createEntitlementPeriod: vi.fn<(...args: any[]) => any>(),
  listEntitlementPeriod: vi.fn<(...args: any[]) => any>(),
  createTransaction: vi.fn<(...args: any[]) => any>(),
  listSubscription: vi.fn<(...args: any[]) => any>(),
  createSubscription: vi.fn<(...args: any[]) => any>(),
  findUsingPlan: vi.fn<(...args: any[]) => any>(),
  getAppendStart: vi.fn<(...args: any[]) => any>(),
  toastSuccess: vi.fn<(...args: any[]) => any>(),
  toastError: vi.fn<(...args: any[]) => any>(),
  toastWarning: vi.fn<(...args: any[]) => any>(),
  closeModal: vi.fn<(...args: any[]) => any>(),
}))

vi.mock('@/api', () => ({
  entitlementPeriodApiClient: {
    createEntitlementPeriod: mocks.createEntitlementPeriod,
    listEntitlementPeriod: mocks.listEntitlementPeriod,
  },
  subscriptionApiClient: {
    listSubscription: mocks.listSubscription,
    createSubscription: mocks.createSubscription,
  },
  transactionApiClient: {
    createTransaction: mocks.createTransaction,
  },
}))

vi.mock('@/api/console', () => ({
  findSubscriptionUsingPlan: mocks.findUsingPlan,
  getAppendStart: mocks.getAppendStart,
}))

vi.mock('@halo-dev/components', () => ({
  Toast: {
    success: mocks.toastSuccess,
    error: mocks.toastError,
    warning: mocks.toastWarning,
  },
}))

const EditingModalStub = defineComponent({
  expose: ['close'],
  emits: ['submit', 'close'],
  methods: {
    close() {
      mocks.closeModal()
    },
  },
  template: '<div><slot /></div>',
})

const FormKitStub = defineComponent({
  name: 'FormKit',
  inheritAttrs: false,
  props: {
    type: { type: String, default: 'text' },
    name: { type: String, default: '' },
    modelValue: { default: undefined },
  },
  emits: ['update:modelValue', 'submit'],
  methods: {
    handleInput(event: Event) {
      this.$emit('update:modelValue', (event.target as HTMLInputElement).value)
    },
    handleChange(event: Event) {
      this.$emit('update:modelValue', (event.target as HTMLInputElement).checked)
    },
  },
  template: `
    <form v-if="type === 'form'" data-test="period-form" @submit.prevent="$emit('submit')">
      <slot />
    </form>
    <input
      v-else
      :data-test="['field', name].join('-')"
      :type="type"
      :checked="type === 'checkbox' ? modelValue : undefined"
      :value="type === 'checkbox' ? undefined : modelValue"
      @input="type !== 'checkbox' && handleInput($event)"
      @change="type === 'checkbox' && handleChange($event)"
    />
  `,
})

const subscription = {
  metadata: { name: 'subscription-id' },
  spec: {
    accountId: 'account-id',
    providerId: 'provider-id',
    planId: 'plan-id',
  },
} as Subscription

function createPlan(standardPrice = 128.5): Plan {
  return {
    metadata: { name: 'plan-id' },
    spec: {
      name: '标准套餐',
      currency: 'CNY',
      prices: [{ billingCycle: 'monthly', standardPrice }],
    },
  } as Plan
}

function createMultiPricePlan(): Plan {
  return {
    metadata: { name: 'plan-id' },
    spec: {
      name: '标准套餐',
      currency: 'CNY',
      prices: [
        { billingCycle: 'monthly', standardPrice: 30 },
        { billingCycle: 'yearly', standardPrice: 300 },
      ],
    },
  } as Plan
}

function mountModal(plan = createPlan(), extraPlans: Plan[] = []) {
  return mount(EntitlementPeriodEditingModal, {
    props: {
      subscription,
      references: { ...emptySubscriptionReferences(), plans: [plan, ...extraPlans] },
    },
    global: {
      stubs: {
        EditingModal: EditingModalStub,
        FormKit: FormKitStub,
      },
    },
  })
}

async function submit(wrapper: ReturnType<typeof mountModal>) {
  await wrapper.find('[data-test="period-form"]').trigger('submit')
  await flushPromises()
}

function fieldValue(wrapper: ReturnType<typeof mountModal>, name: string): string {
  return (wrapper.find(`[data-test="field-${name}"]`).element as HTMLInputElement).value
}

describe('EntitlementPeriodEditingModal', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.createEntitlementPeriod.mockResolvedValue({
      data: { metadata: { name: 'period-id' } },
    })
    mocks.createTransaction.mockResolvedValue({ data: {} })
    mocks.listEntitlementPeriod.mockResolvedValue({ data: { items: [] } })
    mocks.listSubscription.mockResolvedValue({ data: { items: [] } })
    mocks.findUsingPlan.mockResolvedValue(null)
    mocks.getAppendStart.mockResolvedValue(null)
    mocks.createSubscription.mockImplementation(({ subscription: value }) =>
      Promise.resolve({
        data: { ...value, metadata: { name: 'auto-sub-id' } },
      }),
    )
  })

  it('fills the original amount from the plan standard price, including zero', async () => {
    const wrapper = mountModal()

    expect(
      (wrapper.find('[data-test="field-originalAmount"]').element as HTMLInputElement).value,
    ).toBe('128.5')

    await wrapper.setProps({
      references: { ...emptySubscriptionReferences(), plans: [createPlan(0)] },
    })

    expect(
      (wrapper.find('[data-test="field-originalAmount"]').element as HTMLInputElement).value,
    ).toBe('0')
  })

  it('updates the original amount when switching billing cycle', async () => {
    const wrapper = mountModal(createMultiPricePlan())

    expect(
      (wrapper.find('[data-test="field-originalAmount"]').element as HTMLInputElement).value,
    ).toBe('30')

    await wrapper.find('[data-test="field-planPriceIndex"]').setValue('1')
    await flushPromises()

    expect(
      (wrapper.find('[data-test="field-originalAmount"]').element as HTMLInputElement).value,
    ).toBe('300')
  })

  it('creates the period and charge when the actual amount is left blank', async () => {
    const wrapper = mountModal()

    await submit(wrapper)

    expect(mocks.toastError).not.toHaveBeenCalled()
    expect(mocks.createEntitlementPeriod).toHaveBeenCalledOnce()
    expect(mocks.createTransaction).toHaveBeenCalledOnce()
    const transaction = mocks.createTransaction.mock.calls[0]![0].transaction
    expect(transaction.spec.actualAmount).toBeUndefined()
  })

  it('creates the charge after the period and links both records', async () => {
    const wrapper = mountModal()
    await wrapper.find('[data-test="field-actualAmount"]').setValue('79')

    await submit(wrapper)

    expect(mocks.createEntitlementPeriod).toHaveBeenCalledExactlyOnceWith({
      entitlementPeriod: expect.objectContaining({
        spec: expect.objectContaining({ planId: 'plan-id' }),
      }),
    })
    expect(mocks.createTransaction).toHaveBeenCalledOnce()
    expect(mocks.createEntitlementPeriod.mock.invocationCallOrder[0]).toBeLessThan(
      mocks.createTransaction.mock.invocationCallOrder[0]!,
    )
    const transaction = mocks.createTransaction.mock.calls[0]![0].transaction
    expect(transaction.spec).toMatchObject({
      transactionType: 'charge',
      priceType: 'standard',
      status: 'completed',
      originalAmount: 128.5,
      actualAmount: 79,
      subscriptionId: 'subscription-id',
      entitlementPeriodId: 'period-id',
      durationType: 'billing_cycle',
    })
    expect(transaction.spec.entitlementStart).toBeDefined()
    expect(transaction.spec.entitlementEnd).toBeDefined()
    expect(wrapper.emitted('saved')).toHaveLength(1)
  })

  it('creates included membership subscriptions and periods with the main window', async () => {
    const mainPlan = createPlan()
    mainPlan.spec.includedPlanIds = ['plan-svip', 'plan-diamond']
    const svip = { metadata: { name: 'plan-svip' }, spec: { name: '超级会员' } } as Plan
    const diamond = { metadata: { name: 'plan-diamond' }, spec: { name: '豪华黄钻' } } as Plan
    const wrapper = mountModal(mainPlan, [svip, diamond])

    await submit(wrapper)

    expect(mocks.toastError).not.toHaveBeenCalled()
    expect(mocks.createSubscription).toHaveBeenCalledTimes(2)
    expect(mocks.createSubscription.mock.calls[0]![0].subscription.spec).toMatchObject({
      planId: 'plan-svip',
      accountId: 'account-id',
      autoCreated: true,
    })
    expect(mocks.createEntitlementPeriod).toHaveBeenCalledTimes(3)
    expect(mocks.createTransaction).toHaveBeenCalledOnce()
    const specs = mocks.createEntitlementPeriod.mock.calls.map(
      (call) => call[0].entitlementPeriod.spec,
    )
    expect(specs.slice(1).map((spec) => spec.planId)).toEqual(['plan-svip', 'plan-diamond'])
    expect(specs.slice(1).every((spec) => spec.subscriptionId === 'auto-sub-id')).toBe(true)
    expect(specs.slice(1).every((spec) => spec.parentPeriodId === 'period-id')).toBe(true)
    expect(specs.slice(1).every((spec) => spec.startDate === specs[0].startDate)).toBe(true)
    expect(specs.slice(1).every((spec) => spec.endDate === specs[0].endDate)).toBe(true)
    expect(specs.slice(1).every((spec) => spec.status === specs[0].status)).toBe(true)
  })

  it('extends an included membership from its previous period end', async () => {
    mocks.findUsingPlan.mockImplementation(({ planId }: { planId?: string }) =>
      Promise.resolve(
        planId === 'plan-svip'
          ? {
              metadata: { name: 'existing-svip' },
              spec: {
                accountId: 'account-id',
                providerId: 'provider-id',
                planId: 'plan-svip',
              },
            }
          : null,
      ),
    )
    mocks.getAppendStart.mockImplementation(({ subscriptionId }: { subscriptionId?: string }) =>
      Promise.resolve(subscriptionId === 'existing-svip' ? '2026-03-01T00:00:00.000Z' : null),
    )
    const mainPlan = createPlan()
    mainPlan.spec.includedPlanIds = ['plan-svip']
    const svip = { metadata: { name: 'plan-svip' }, spec: { name: '超级会员' } } as Plan
    const wrapper = mountModal(mainPlan, [svip])

    await wrapper.find('[data-test="field-startDate"]').setValue('2026-01-15T00:00')
    await wrapper.find('[data-test="field-endDate"]').setValue('2026-02-15T00:00')
    await submit(wrapper)

    expect(mocks.toastError).not.toHaveBeenCalled()
    expect(mocks.createSubscription).not.toHaveBeenCalled()
    const specs = mocks.createEntitlementPeriod.mock.calls.map(
      (call) => call[0].entitlementPeriod.spec,
    )
    expect(specs[0]?.startDate).toBe(new Date('2026-01-15T00:00').toISOString())
    expect(specs[0]?.endDate).toBe(new Date('2026-02-15T00:00').toISOString())
    expect(specs[1]?.planId).toBe('plan-svip')
    expect(specs[1]?.subscriptionId).toBe('existing-svip')
    expect(specs[1]?.parentPeriodId).toBe('period-id')
    expect(specs[1]?.startDate).toBe('2026-03-01T00:00:00.000Z')
    expect(specs[1]?.endDate).toBe('2026-04-01T00:00:00.000Z')
  })

  it('falls back to the plan-wide latest end when the target subscription has no periods', async () => {
    mocks.findUsingPlan.mockImplementation(({ planId }: { planId?: string }) =>
      Promise.resolve(
        planId === 'plan-svip'
          ? {
              metadata: { name: 'existing-svip' },
              spec: {
                accountId: 'account-id',
                providerId: 'provider-id',
                planId: 'plan-svip',
              },
            }
          : null,
      ),
    )
    mocks.getAppendStart.mockImplementation(({ planId }: { planId?: string }) =>
      Promise.resolve(planId === 'plan-svip' ? '2026-05-01T00:00:00.000Z' : null),
    )
    const mainPlan = createPlan()
    mainPlan.spec.includedPlanIds = ['plan-svip']
    const svip = { metadata: { name: 'plan-svip' }, spec: { name: '超级会员' } } as Plan
    const wrapper = mountModal(mainPlan, [svip])

    await wrapper.find('[data-test="field-startDate"]').setValue('2026-01-15T00:00')
    await wrapper.find('[data-test="field-endDate"]').setValue('2026-02-15T00:00')
    await submit(wrapper)

    const specs = mocks.createEntitlementPeriod.mock.calls.map(
      (call) => call[0].entitlementPeriod.spec,
    )
    expect(specs[1]?.startDate).toBe('2026-05-01T00:00:00.000Z')
    expect(specs[1]?.endDate).toBe('2026-06-01T00:00:00.000Z')
  })

  it('blocks a period when another subscription already uses the plan', async () => {
    mocks.findUsingPlan.mockResolvedValue({
      metadata: { name: 'other-subscription' },
      spec: { name: '另一个订阅', planId: 'plan-id' },
    })
    const wrapper = mountModal()

    await submit(wrapper)

    expect(mocks.toastError).toHaveBeenCalledWith(
      expect.stringContaining('请在该订阅中追加权益周期'),
    )
    expect(mocks.createEntitlementPeriod).not.toHaveBeenCalled()
    expect(mocks.createTransaction).not.toHaveBeenCalled()
  })

  it('blocks a period when the subscription has no plan template', async () => {
    const wrapper = mount(EntitlementPeriodEditingModal, {
      props: {
        subscription: {
          ...subscription,
          spec: { ...subscription.spec, planId: undefined },
        } as Subscription,
        references: { ...emptySubscriptionReferences(), plans: [createPlan()] },
      },
      global: {
        stubs: {
          EditingModal: EditingModalStub,
          FormKit: FormKitStub,
        },
      },
    })

    await submit(wrapper)

    expect(mocks.toastError).toHaveBeenCalledWith(
      '当前订阅未设置套餐模板，请先编辑订阅选择套餐模板',
    )
    expect(mocks.createEntitlementPeriod).not.toHaveBeenCalled()
    expect(mocks.createTransaction).not.toHaveBeenCalled()
  })

  it('retries only the failed charge without creating a duplicate period', async () => {
    mocks.createTransaction.mockRejectedValueOnce(new Error('create failed'))
    const wrapper = mountModal()
    await wrapper.find('[data-test="field-actualAmount"]').setValue('79')

    await submit(wrapper)

    expect(mocks.toastError).toHaveBeenCalledWith(
      '权益周期已创建，但随附会员或扣费记录创建失败，请再次保存以重试。',
    )
    expect(mocks.toastSuccess).not.toHaveBeenCalled()
    expect(wrapper.emitted('saved')).toHaveLength(1)
    expect(mocks.closeModal).not.toHaveBeenCalled()

    await submit(wrapper)

    expect(mocks.createEntitlementPeriod).toHaveBeenCalledOnce()
    expect(mocks.createTransaction).toHaveBeenCalledTimes(2)
    expect(mocks.toastSuccess).toHaveBeenCalledWith('权益周期和扣费记录已创建')
    expect(wrapper.emitted('saved')).toHaveLength(2)
    expect(mocks.closeModal).toHaveBeenCalledOnce()
  })

  it('uses a manually edited end date when creating the period', async () => {
    const wrapper = mountModal()
    await wrapper.find('[data-test="field-startDate"]').setValue('2026-01-15T00:00')
    await flushPromises()

    expect(fieldValue(wrapper, 'endDate')).toBe('2026-02-15T00:00')

    await wrapper.find('[data-test="field-endDate"]').setValue('2026-02-01T00:00')
    await wrapper.find('[data-test="field-actualAmount"]').setValue('79')
    await flushPromises()

    await submit(wrapper)

    const spec = mocks.createEntitlementPeriod.mock.calls[0]![0].entitlementPeriod.spec
    expect(new Date(spec.endDate).getTime()).toBe(new Date('2026-02-01T00:00').getTime())
    expect(new Date(spec.startDate).getTime()).toBe(new Date('2026-01-15T00:00').getTime())
  })

  it('recalculates the end date after the start date changes', async () => {
    const wrapper = mountModal()
    await wrapper.find('[data-test="field-startDate"]').setValue('2026-01-15T00:00')
    await flushPromises()

    await wrapper.find('[data-test="field-endDate"]').setValue('2026-02-01T00:00')
    await flushPromises()

    expect(wrapper.find('.end-date-reset').exists()).toBe(true)

    await wrapper.find('[data-test="field-startDate"]').setValue('2026-03-01T00:00')
    await flushPromises()

    expect(fieldValue(wrapper, 'endDate')).toBe('2026-04-01T00:00')
    // 已回到自动计算结果，不再提示手动修改
    expect(wrapper.find('.end-date-reset').exists()).toBe(false)
  })

  it('restores the calculated end date from the manual override', async () => {
    const wrapper = mountModal()
    await wrapper.find('[data-test="field-startDate"]').setValue('2026-01-15T00:00')
    await flushPromises()

    await wrapper.find('[data-test="field-endDate"]').setValue('2026-02-01T00:00')
    await flushPromises()

    await wrapper.find('.end-date-reset button').trigger('click')
    await flushPromises()

    expect(fieldValue(wrapper, 'endDate')).toBe('2026-02-15T00:00')
    expect(wrapper.find('.end-date-reset').exists()).toBe(false)
  })

  it('rejects an end date that is not later than the start date', async () => {
    const wrapper = mountModal()
    await wrapper.find('[data-test="field-startDate"]').setValue('2026-01-15T00:00')
    await flushPromises()

    await wrapper.find('[data-test="field-endDate"]').setValue('2026-01-01T00:00')
    await wrapper.find('[data-test="field-actualAmount"]').setValue('79')
    await flushPromises()

    await submit(wrapper)

    expect(mocks.toastError).toHaveBeenCalledWith('结束时间必须晚于开始时间')
    expect(mocks.createEntitlementPeriod).not.toHaveBeenCalled()
  })
})
