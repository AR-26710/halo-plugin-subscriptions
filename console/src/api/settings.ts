import {
  benefitTypeApiClient,
  categoryApiClient,
  entitlementPeriodApiClient,
  modelApiClient,
  paymentMethodApiClient,
  planApiClient,
  tagApiClient,
} from '@/api'
import { listSettingsResources as fetchSettingsResourcesPage } from '@/api/console'
import type { PageResult } from '@/api/console'
import type {
  BenefitType,
  BenefitTypeSpec,
  Category,
  CategorySpec,
  Model,
  ModelSpec,
  PaymentMethod,
  PaymentMethodSpec,
  Plan,
  PlanPrice,
  PlanSpec,
  Tag,
  TagSpec,
} from '@/api/generated'
import type {
  PlanFormData,
  Resource,
  ResourceKind,
  SettingsFormData,
  SettingsKind,
} from '@/domain/settings'
import { PLAN_REFERENCE_FIELDS, RESOURCE_CONFIGS } from '@/domain/settings'
import { normalizeAmount } from '@/utils/amount'
import { excludeDeletingResources, generateBusinessId } from '@/domain/references'

export const SETTINGS_API_VERSION = 'subscription.plugin.firefly.i/v1alpha1'

export async function listSettingsResources(params: {
  kind: SettingsKind
  page: number
  size: number
  keyword?: string
}): Promise<PageResult<Resource>> {
  const result = await fetchSettingsResourcesPage(params)
  return {
    ...result,
    items: excludeDeletingResources(result.items as Resource[]),
  }
}

function createMetadata(kind: SettingsKind) {
  return {
    generateName: RESOURCE_CONFIGS[kind].generateName,
    name: '',
  }
}

export async function savePlanSettings(
  existing: Plan | undefined,
  data: PlanFormData,
): Promise<void> {
  const prices: PlanPrice[] = data.prices.map((price) => ({
    billingCycle: price.billingCycle as PlanPrice['billingCycle'],
    customInterval:
      price.billingCycle === 'custom' ? normalizeAmount(price.customInterval) : undefined,
    customIntervalUnit:
      price.billingCycle === 'custom'
        ? (price.customIntervalUnit as PlanPrice['customIntervalUnit'])
        : undefined,
    standardPrice: normalizeAmount(price.standardPrice),
  }))
  const spec: PlanSpec = {
    name: data.name.trim(),
    providerId: data.providerId || undefined,
    categoryId: data.categoryId || undefined,
    modelId: data.modelId || undefined,
    benefitTypes: data.benefitTypes.length ? data.benefitTypes : undefined,
    description: data.description.trim() || undefined,
    currency: data.currency as PlanSpec['currency'],
    prices: prices.length ? prices : undefined,
    renewalType: data.renewalType as PlanSpec['renewalType'],
    paymentType: data.paymentType || undefined,
    isMembershipTier: data.isMembershipTier,
    includedPlanIds: data.includedPlanIds.length ? data.includedPlanIds : undefined,
    tierOrder: data.tierOrder.trim() || undefined,
    isActive: data.isActive,
    tags: data.tags.length ? data.tags : undefined,
  }
  if (existing) {
    await planApiClient.updatePlan({
      name: existing.metadata.name,
      plan: { ...existing, spec },
    })
  } else {
    await planApiClient.createPlan({
      plan: {
        apiVersion: SETTINGS_API_VERSION,
        kind: 'Plan',
        metadata: createMetadata('Plan'),
        spec,
      },
    })
  }
}

export async function saveSettingsResource(
  kind: ResourceKind,
  existing: Resource | undefined,
  data: SettingsFormData,
): Promise<void> {
  const existingWithId = existing as Exclude<Resource, Plan> | undefined
  const id = existingWithId?.spec.id || generateBusinessId(kind)
  switch (kind) {
    case 'Category': {
      const spec: CategorySpec = {
        id,
        displayName: data.displayName.trim(),
        description: data.description.trim(),
        iconImage: data.iconImage.trim(),
        hidden: data.hidden,
      }
      if (existing) {
        await categoryApiClient.updateCategory({
          name: existing.metadata.name,
          category: { ...(existing as Category), spec },
        })
      } else {
        await categoryApiClient.createCategory({
          category: {
            apiVersion: SETTINGS_API_VERSION,
            kind: 'Category',
            metadata: createMetadata(kind),
            spec,
          },
        })
      }
      return
    }
    case 'Model': {
      const spec: ModelSpec = {
        id,
        displayName: data.displayName.trim(),
        description: data.description.trim(),
        iconImage: data.iconImage.trim(),
        hidden: data.hidden,
      }
      if (existing) {
        await modelApiClient.updateModel({
          name: existing.metadata.name,
          model: { ...(existing as Model), spec },
        })
      } else {
        await modelApiClient.createModel({
          model: {
            apiVersion: SETTINGS_API_VERSION,
            kind: 'Model',
            metadata: createMetadata(kind),
            spec,
          },
        })
      }
      return
    }
    case 'BenefitType': {
      const spec: BenefitTypeSpec = {
        id,
        displayName: data.displayName.trim(),
        description: data.description.trim(),
        hidden: data.hidden,
      }
      if (existing) {
        await benefitTypeApiClient.updateBenefitType({
          name: existing.metadata.name,
          benefitType: { ...(existing as BenefitType), spec },
        })
      } else {
        await benefitTypeApiClient.createBenefitType({
          benefitType: {
            apiVersion: SETTINGS_API_VERSION,
            kind: 'BenefitType',
            metadata: createMetadata(kind),
            spec,
          },
        })
      }
      return
    }
    case 'PaymentMethod': {
      const spec: PaymentMethodSpec = {
        id,
        name: data.name.trim(),
        iconImage: data.iconImage.trim(),
        description: data.description.trim(),
      }
      if (existing) {
        await paymentMethodApiClient.updatePaymentMethod({
          name: existing.metadata.name,
          paymentMethod: { ...(existing as PaymentMethod), spec },
        })
      } else {
        await paymentMethodApiClient.createPaymentMethod({
          paymentMethod: {
            apiVersion: SETTINGS_API_VERSION,
            kind: 'PaymentMethod',
            metadata: createMetadata(kind),
            spec,
          },
        })
      }
      return
    }
    case 'Tag': {
      const spec: TagSpec = {
        id,
        name: data.name.trim(),
      }
      if (existing) {
        await tagApiClient.updateTag({
          name: existing.metadata.name,
          tag: { ...(existing as Tag), spec },
        })
      } else {
        await tagApiClient.createTag({
          tag: {
            apiVersion: SETTINGS_API_VERSION,
            kind: 'Tag',
            metadata: createMetadata(kind),
            spec,
          },
        })
      }
    }
  }
}

export async function deleteSettingsResource(
  kind: SettingsKind,
  resource: Resource,
): Promise<void> {
  const name = resource.metadata.name
  switch (kind) {
    case 'Category':
      await categoryApiClient.deleteCategory({ name })
      return
    case 'Model':
      await modelApiClient.deleteModel({ name })
      return
    case 'BenefitType':
      await benefitTypeApiClient.deleteBenefitType({ name })
      return
    case 'PaymentMethod':
      await paymentMethodApiClient.deletePaymentMethod({ name })
      return
    case 'Tag':
      await tagApiClient.deleteTag({ name })
      return
    case 'Plan':
      await planApiClient.deletePlan({ name })
  }
}

/**
 * 统计资源被引用的次数：套餐模板查询自身被权益周期引用，其余资源查询被套餐模板引用。
 */
export async function countSettingsReferences(
  kind: SettingsKind,
  businessId: string,
): Promise<number> {
  if (kind === 'PaymentMethod') {
    return 0
  }
  const field = kind === 'Plan' ? 'spec.planId' : PLAN_REFERENCE_FIELDS[kind]
  if (!field) {
    return 0
  }
  const params = {
    page: 1,
    size: 1,
    fieldSelector: [`${field}=${businessId}`],
  }
  const { data } =
    kind === 'Plan'
      ? await entitlementPeriodApiClient.listEntitlementPeriod(params)
      : await planApiClient.listPlan(params)
  return data.total ?? 0
}
