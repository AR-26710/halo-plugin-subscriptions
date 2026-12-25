import type { BenefitType, Category, Model, PaymentMethod, Plan, Tag } from '@/api/generated'
import type { ReferenceResourceKind } from '@/domain/references'
import { t } from '@/locales'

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

function resourceConfig(
  labelKey: string,
  generateName: string,
  emptyMessageKey: string,
): ResourceConfig {
  return {
    get label() {
      return t(labelKey)
    },
    get emptyMessage() {
      return t(emptyMessageKey)
    },
    generateName,
  }
}

export const RESOURCE_CONFIGS: Record<SettingsKind, ResourceConfig> = {
  Category: resourceConfig('resource.category', 'category-', 'resource.empty.category'),
  Model: resourceConfig('resource.model', 'model-', 'resource.empty.model'),
  BenefitType: resourceConfig(
    'resource.benefit_type',
    'benefit-type-',
    'resource.empty.benefit_type',
  ),
  PaymentMethod: resourceConfig(
    'resource.payment_method',
    'payment-method-',
    'resource.empty.payment_method',
  ),
  Tag: resourceConfig('resource.tag', 'tag-', 'resource.empty.tag'),
  Plan: resourceConfig('plan.noun', 'plan-', 'resource.empty.plan'),
}

/** 各资源在套餐模板中的引用字段，用于删除前的引用检查。 */
export const PLAN_REFERENCE_FIELDS: Partial<Record<SettingsKind, string>> = {
  Category: 'spec.categoryId',
  Model: 'spec.modelId',
  BenefitType: 'spec.benefitTypes',
  Tag: 'spec.tags',
}

export const RESOURCE_TABS: Array<{ id: SettingsKind; label: string }> = [
  { id: 'Category', get label() { return t('resource.category') } },
  { id: 'Model', get label() { return t('resource.model') } },
  { id: 'BenefitType', get label() { return t('resource.benefit_type') } },
  { id: 'PaymentMethod', get label() { return t('resource.payment_method') } },
  { id: 'Tag', get label() { return t('resource.tag') } },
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
