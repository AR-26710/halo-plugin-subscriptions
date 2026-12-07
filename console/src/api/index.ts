import { axiosInstance } from '@halo-dev/api-client'
import {
  AccountV1alpha1Api,
  BenefitTypeV1alpha1Api,
  CategoryV1alpha1Api,
  EntitlementPeriodV1alpha1Api,
  ModelV1alpha1Api,
  PaymentMethodV1alpha1Api,
  PlanV1alpha1Api,
  ProviderV1alpha1Api,
  SubscriptionV1alpha1Api,
  TagV1alpha1Api,
  TransactionV1alpha1Api,
} from './generated'

const subscriptionApiClient = new SubscriptionV1alpha1Api(undefined, '', axiosInstance)
const categoryApiClient = new CategoryV1alpha1Api(undefined, '', axiosInstance)
const modelApiClient = new ModelV1alpha1Api(undefined, '', axiosInstance)
const benefitTypeApiClient = new BenefitTypeV1alpha1Api(undefined, '', axiosInstance)
const paymentMethodApiClient = new PaymentMethodV1alpha1Api(undefined, '', axiosInstance)
const providerApiClient = new ProviderV1alpha1Api(undefined, '', axiosInstance)
const tagApiClient = new TagV1alpha1Api(undefined, '', axiosInstance)
const accountApiClient = new AccountV1alpha1Api(undefined, '', axiosInstance)
const planApiClient = new PlanV1alpha1Api(undefined, '', axiosInstance)
const transactionApiClient = new TransactionV1alpha1Api(undefined, '', axiosInstance)
const entitlementPeriodApiClient = new EntitlementPeriodV1alpha1Api(undefined, '', axiosInstance)

export {
  accountApiClient,
  benefitTypeApiClient,
  categoryApiClient,
  entitlementPeriodApiClient,
  modelApiClient,
  paymentMethodApiClient,
  planApiClient,
  providerApiClient,
  subscriptionApiClient,
  tagApiClient,
  transactionApiClient,
}
