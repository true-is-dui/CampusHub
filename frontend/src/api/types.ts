import type { components, operations } from './schema'

export type Schema<K extends keyof components['schemas']> = components['schemas'][K]
export type Result<K extends keyof operations> =
  operations[K]['responses'][200] extends { content: { 'application/json': { data: infer T } } } ? T : never
export type Query<K extends keyof operations> = NonNullable<operations[K]['parameters']['query']>
export type JsonBody<K extends keyof operations> =
  NonNullable<operations[K]['requestBody']> extends { content: { 'application/json': infer T } } ? T : never
export type ErrorCode = Schema<'ErrorResponse'>['code']
type Multipart<K extends keyof operations> =
  NonNullable<operations[K]['requestBody']> extends { content: { 'multipart/form-data': infer T } } ? T : never
export type FormBody<K extends keyof operations, F extends keyof Multipart<K>> = {
  [P in keyof Multipart<K>]: P extends F ? Blob : Multipart<K>[P]
}
export type Campus = Schema<'PickupSummary'>['campus']
export type PickupStatus = Schema<'PickupSummary'>['status']
export type CancelReason = NonNullable<Schema<'PickupSummary'>['cancelReason']>
export type RewardType = Schema<'PickupSummary'>['rewardType']
export type ParticipantRole = Schema<'PickupEvaluationItem'>['revieweeRoleInBusiness']
export type RatingLevel = Schema<'PickupEvaluationItem'>['ratingLevel']
