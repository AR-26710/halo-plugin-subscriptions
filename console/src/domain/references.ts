import type {
  Account,
  BenefitType,
  Category,
  EntitlementPeriod,
  Model,
  PaymentMethod,
  Plan,
  Provider,
  Subscription,
  Tag,
  Transaction,
} from '@/api/generated'
import { t } from '@/locales'

export type ReferenceResourceKind = 'Category' | 'Model' | 'BenefitType' | 'PaymentMethod' | 'Tag'

const BUSINESS_ID_PREFIXES: Record<ReferenceResourceKind, string> = {
  Category: 'category',
  Model: 'model',
  BenefitType: 'benefit_type',
  PaymentMethod: 'payment_method',
  Tag: 'tag',
}

/** 业务 ID 随机部分的固定位数，固定前缀与下划线不计入。 */
export const BUSINESS_ID_RANDOM_LENGTH = 8

function randomHex(length: number): string {
  const bytes = new Uint8Array(length / 2)
  if (typeof crypto !== 'undefined' && typeof crypto.getRandomValues === 'function') {
    crypto.getRandomValues(bytes)
  } else {
    for (let index = 0; index < bytes.length; index++) {
      bytes[index] = Math.floor(Math.random() * 256)
    }
  }
  return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('')
}

/** 新建引用资源时由系统生成业务 ID；格式兼容 spec.id 的小写字母、数字和下划线约定。 */
export function generateBusinessId(kind: ReferenceResourceKind): string {
  return `${BUSINESS_ID_PREFIXES[kind]}_${randomHex(BUSINESS_ID_RANDOM_LENGTH)}`
}

export interface SubscriptionReferences {
  providers: Provider[]
  accounts: Account[]
  plans: Plan[]
  categories: Category[]
  models: Model[]
  benefitTypes: BenefitType[]
  paymentMethods: PaymentMethod[]
  tags: Tag[]
}

export interface ReferenceNameMaps {
  providers: ReadonlyMap<string, string>
  accounts: ReadonlyMap<string, string>
  plans: ReadonlyMap<string, string>
  categories: ReadonlyMap<string, string>
  models: ReadonlyMap<string, string>
  benefitTypes: ReadonlyMap<string, string>
  paymentMethods: ReadonlyMap<string, string>
  tags: ReadonlyMap<string, string>
}

/** Halo 删除资源时会先写入 deletionTimestamp，待回收完成才从列表中移除。 */
function isResourceDeleting(resource: {
  metadata?: { deletionTimestamp?: string | null }
}): boolean {
  return Boolean(resource.metadata?.deletionTimestamp)
}

/** 过滤仍在删除中的资源，避免删除成功后列表继续展示旧数据。 */
export function excludeDeletingResources<
  T extends { metadata?: { deletionTimestamp?: string | null } },
>(items: T[]): T[] {
  return items.filter((item) => !isResourceDeleting(item))
}

export function emptySubscriptionReferences(): SubscriptionReferences {
  return {
    providers: [],
    accounts: [],
    plans: [],
    categories: [],
    models: [],
    benefitTypes: [],
    paymentMethods: [],
    tags: [],
  }
}

export function createReferenceNameMaps(references: SubscriptionReferences): ReferenceNameMaps {
  return {
    providers: new Map(
      references.providers.map((item) => [item.metadata.name, item.spec.displayName]),
    ),
    accounts: new Map(references.accounts.map((item) => [item.metadata.name, item.spec.name])),
    plans: new Map(references.plans.map((item) => [item.metadata.name, item.spec.name])),
    categories: new Map(
      references.categories.map((item) => [item.spec.id, item.spec.displayName]),
    ),
    models: new Map(references.models.map((item) => [item.spec.id, item.spec.displayName])),
    benefitTypes: new Map(
      references.benefitTypes.map((item) => [item.spec.id, item.spec.displayName]),
    ),
    paymentMethods: new Map(
      references.paymentMethods.map((item) => [item.spec.id, item.spec.name]),
    ),
    tags: new Map(references.tags.map((item) => [item.spec.id, item.spec.name])),
  }
}

export function referenceLabel(
  names: ReadonlyMap<string, string>,
  id?: string,
  emptyLabel: string = t('common.not_set'),
): string {
  if (!id) return emptyLabel
  return names.get(id) ?? id
}

export function providerLabel(
  names: ReadonlyMap<string, string>,
  providerId?: string,
  legacyProvider?: string,
  emptyLabel: string = t('common.not_set'),
): string {
  const displayName = providerId ? names.get(providerId) : undefined
  return displayName || legacyProvider || providerId || emptyLabel
}

export function accountLabel(
  names: ReadonlyMap<string, string>,
  accountId?: string,
  emptyLabel: string | null = t('common.not_set'),
): string {
  if (!accountId) return emptyLabel ?? ''
  return names.get(accountId) ?? accountId
}

export function planLabel(
  names: ReadonlyMap<string, string>,
  planId?: string,
  emptyLabel: string | null = t('common.not_set'),
): string {
  if (!planId) return emptyLabel ?? ''
  return names.get(planId) ?? planId
}

interface ReferenceResource {
  spec: {
    id: string
    hidden?: boolean
  }
}

/** 新建时排除隐藏项；编辑时保留已选隐藏项，并为失效引用保留原 ID 选项。 */
export function toReferenceOptions<T extends ReferenceResource>(
  items: T[],
  selected: string | string[] | undefined,
  label: (item: T) => string,
): Array<{ label: string; value: string }> {
  const selectedIds = (Array.isArray(selected) ? selected : [selected]).filter(
    (id): id is string => Boolean(id),
  )
  const selectedSet = new Set(selectedIds)
  const options = items
    .filter((item) => !item.spec.hidden || selectedSet.has(item.spec.id))
    .map((item) => ({ label: label(item), value: item.spec.id }))
  const knownIds = new Set(items.map((item) => item.spec.id))
  for (const id of selectedIds) {
    if (!knownIds.has(id)) options.push({ label: id, value: id })
  }
  return options
}

/** 基于 metadata.name 的资源选项生成器。 */
export function toNameReferenceOptions<T extends { metadata: { name: string } }>(
  items: T[],
  selected: string | string[] | undefined,
  label: (item: T) => string,
): Array<{ label: string; value: string }> {
  const selectedIds = (Array.isArray(selected) ? selected : [selected]).filter(
    (id): id is string => Boolean(id),
  )
  const selectedSet = new Set(selectedIds)
  const options = items
    .filter((item) => !(item as unknown as { spec?: { hidden?: boolean } }).spec?.hidden || selectedSet.has(item.metadata.name))
    .map((item) => ({ label: label(item), value: item.metadata.name }))
  const knownIds = new Set(items.map((item) => item.metadata.name))
  for (const id of selectedIds) {
    if (!knownIds.has(id)) options.push({ label: id, value: id })
  }
  return options
}

export type { Account, Plan, Subscription, Transaction, EntitlementPeriod }
