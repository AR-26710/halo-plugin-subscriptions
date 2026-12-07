import { describe, expect, it } from 'vitest'
import { effectiveEntitlementStatus } from '@/domain/transaction'

const NOW = new Date('2026-11-24T12:00:00Z')

function statusOf(status: string, startDate?: string, endDate?: string) {
  return effectiveEntitlementStatus({ status, startDate, endDate }, NOW)
}

describe('effectiveEntitlementStatus', () => {
  it('keeps time-driven status inside the window', () => {
    expect(statusOf('active', '2026-11-01T00:00:00Z', '2026-12-01T00:00:00Z')).toBe('active')
    expect(statusOf('paused', '2026-11-01T00:00:00Z', '2026-12-01T00:00:00Z')).toBe('paused')
  })

  it('marks periods expired once the end date has passed', () => {
    expect(statusOf('active', '2026-10-01T00:00:00Z', '2026-11-23T00:00:00Z')).toBe('expired')
    expect(statusOf('paused', '2026-10-01T00:00:00Z', '2026-11-23T00:00:00Z')).toBe('expired')
  })

  it('shows pending before the start date instead of expired', () => {
    expect(statusOf('active', '2026-11-25T00:00:00Z', '2026-12-25T00:00:00Z')).toBe('pending')
    expect(statusOf('pending', '2026-11-25T00:00:00Z', '2026-12-25T00:00:00Z')).toBe('pending')
  })

  it('keeps manual statuses untouched', () => {
    expect(statusOf('revoked', '2026-10-01T00:00:00Z', '2026-11-23T00:00:00Z')).toBe('revoked')
    expect(statusOf('expired', '2026-11-01T00:00:00Z', '2026-12-01T00:00:00Z')).toBe('expired')
  })

  it('keeps status when the window is missing or invalid', () => {
    expect(statusOf('active')).toBe('active')
    expect(statusOf('active', undefined, '')).toBe('active')
    expect(statusOf('active', 'not-a-date', 'also-not-a-date')).toBe('active')
    expect(effectiveEntitlementStatus({}, NOW)).toBeUndefined()
  })

  it('treats the window boundaries as inclusive', () => {
    expect(statusOf('active', '2026-11-24T12:00:00Z', '2026-12-01T00:00:00Z')).toBe('active')
    expect(statusOf('active', '2026-11-01T00:00:00Z', '2026-11-24T12:00:00Z')).toBe('active')
  })
})
