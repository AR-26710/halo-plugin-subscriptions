import type { BenefitType, Category, Model, PaymentMethod, Plan, Tag } from '@/api/generated'
import type { ReferenceResourceKind } from '@/domain/references'

export type ResourceKind = ReferenceResourceKind
export type SettingsKind = ResourceKind | 'Plan'
export type Resource = Category | Model | BenefitType | PaymentMethod | Tag | Plan

export interface ResourceConfig {
  label: string
  generateName: string
  emptyMessage: string
}

export interface SettingsFormData {
  name: string
  displayName: string
  description: string
  iconImage: string
  hidden: boolean
}

export interface PlanPriceFormData {
  billingCycle: string
  customInterval?: number
  customIntervalUnit: string
  standardPrice?: number
}

export interface PlanFormData {
  name: string
  providerId: string
  categoryId: string
  modelId: string
  benefitTypes: string[]
  description: string
  currency: string
  prices: PlanPriceFormData[]
  renewalType: string
  paymentType: string
  isMembershipTier: boolean
  includedPlanIds: string[]
  tierOrder: string
  isActive: boolean
  tags: string[]
}

export interface SettingsFieldVisibility {
  name: boolean
  displayName: boolean
  description: boolean
  icon: boolean
  hidden: boolean
}

export const RESOURCE_CONFIGS: Record<SettingsKind, ResourceConfig> = {
  Category: {
    label: '业务分类',
    generateName: 'category-',
    emptyMessage: '创建业务分类后，可在套餐模板中按分类归档。',
  },
  Model: {
    label: '商业模式',
    generateName: 'model-',
    emptyMessage: '创建商业模式后，可在套餐模板中标记套餐方式。',
  },
  BenefitType: {
    label: '权益类型',
    generateName: 'benefit-type-',
    emptyMessage: '创建权益类型后，可在套餐模板中记录包含的权益。',
  },
  PaymentMethod: {
    label: '付款方式',
    generateName: 'payment-method-',
    emptyMessage: '暂无预置付款方式，请先创建常用的银行卡、支付宝或其他方式。',
  },
  Tag: {
    label: '标签',
    generateName: 'tag-',
    emptyMessage: '暂无预置标签，请创建标签以便组织和查找套餐模板。',
  },
  Plan: {
    label: '套餐模板',
    generateName: 'plan-',
    emptyMessage: '创建套餐模板后，可在新增订阅时选择并关联。',
  },
}

/** 各资源在套餐模板中的引用字段，用于删除前的引用检查。 */
export const PLAN_REFERENCE_FIELDS: Partial<Record<SettingsKind, string>> = {
  Category: 'spec.categoryId',
  Model: 'spec.modelId',
  BenefitType: 'spec.benefitTypes',
  Tag: 'spec.tags',
}

export const RESOURCE_TABS: Array<{ id: SettingsKind; label: string }> = [
  { id: 'Category', label: '业务分类' },
  { id: 'Model', label: '商业模式' },
  { id: 'BenefitType', label: '权益类型' },
  { id: 'PaymentMethod', label: '付款方式' },
  { id: 'Tag', label: '标签' },
]

/** 各资源编辑表单中展示的字段。 */
export const SETTINGS_FIELD_VISIBILITY: Record<SettingsKind, SettingsFieldVisibility> = {
  Category: { name: false, displayName: true, description: true, icon: true, hidden: true },
  Model: { name: false, displayName: true, description: true, icon: true, hidden: true },
  BenefitType: { name: false, displayName: true, description: true, icon: false, hidden: true },
  PaymentMethod: { name: true, displayName: false, description: true, icon: true, hidden: false },
  Tag: { name: true, displayName: false, description: false, icon: false, hidden: false },
  Plan: { name: false, displayName: false, description: false, icon: false, hidden: false },
}

export function createEmptySettingsForm(): SettingsFormData {
  return {
    name: '',
    displayName: '',
    description: '',
    iconImage: '',
    hidden: false,
  }
}

export function createEmptyPlanPrice(): PlanPriceFormData {
  return {
    billingCycle: 'monthly',
    customInterval: undefined,
    customIntervalUnit: 'month',
    standardPrice: undefined,
  }
}

export function createEmptyPlanForm(providerId = ''): PlanFormData {
  return {
    name: '',
    providerId,
    categoryId: '',
    modelId: '',
    benefitTypes: [],
    description: '',
    currency: 'CNY',
    prices: [createEmptyPlanPrice()],
    renewalType: 'unknown',
    paymentType: 'fixed',
    isMembershipTier: false,
    includedPlanIds: [],
    tierOrder: '',
    isActive: true,
    tags: [],
  }
}

export function toSettingsForm(resource: Resource): SettingsFormData {
  const spec = resource.spec
  return {
    name: 'name' in spec ? spec.name : '',
    displayName: 'displayName' in spec ? spec.displayName : '',
    description: 'description' in spec ? spec.description || '' : '',
    iconImage: 'iconImage' in spec ? spec.iconImage || '' : '',
    hidden: 'hidden' in spec ? spec.hidden || false : false,
  }
}

export function toPlanForm(plan: Plan): PlanFormData {
  const spec = plan.spec
  const prices = spec.prices?.length
    ? spec.prices.map((price) => ({
        billingCycle: price.billingCycle || 'monthly',
        customInterval: price.customInterval,
        customIntervalUnit: price.customIntervalUnit || 'month',
        standardPrice: price.standardPrice,
      }))
    : [createEmptyPlanPrice()]
  return {
    name: spec.name || '',
    providerId: spec.providerId || '',
    categoryId: spec.categoryId || '',
    modelId: spec.modelId || '',
    benefitTypes: spec.benefitTypes || [],
    description: spec.description || '',
    currency: spec.currency || 'CNY',
    prices,
    renewalType: spec.renewalType || 'unknown',
    paymentType: spec.paymentType || 'fixed',
    isMembershipTier: spec.isMembershipTier === true,
    includedPlanIds: spec.includedPlanIds || [],
    tierOrder: spec.tierOrder || '',
    isActive: spec.isActive !== false,
    tags: spec.tags || [],
  }
}

export function normalizeAmount(value: unknown): number | undefined {
  if (value === undefined || value === null || value === '') {
    return undefined
  }
  const amount = Number(value)
  return Number.isFinite(amount) ? amount : undefined
}

export function resourceDisplayName(resource: Resource): string {
  const spec = resource.spec
  if ('displayName' in spec) {
    return spec.displayName || spec.id
  }
  return spec.name || resource.metadata.name
}

export function resourceDescription(resource: Resource): string {
  const spec = resource.spec
  if ('description' in spec && spec.description) {
    return spec.description
  }
  return ''
}

export function resourceBusinessId(resource: Resource): string {
  return 'id' in resource.spec ? resource.spec.id : resource.metadata.name
}

export function resourceIconImage(resource: Resource): string | undefined {
  return 'iconImage' in resource.spec ? resource.spec.iconImage : undefined
}

export function resourceHidden(resource: Resource): boolean {
  return 'hidden' in resource.spec && resource.spec.hidden === true
}

export function resourceInactive(resource: Resource): boolean {
  return 'isActive' in resource.spec && resource.spec.isActive === false
}
