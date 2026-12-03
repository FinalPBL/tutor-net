import { describe, expect, test } from 'vitest'
import { isMessagingDemoEnabled } from '@/entities/conversation'

describe('messaging mode boundary', () => {
  test('keeps real mode fixture-free unless demo is explicitly enabled', () => {
    expect(isMessagingDemoEnabled({ DEV: true })).toBe(false)
    expect(isMessagingDemoEnabled({ DEV: true, VITE_MESSAGING_MODE: 'real' })).toBe(false)
    expect(isMessagingDemoEnabled({ DEV: false, VITE_MESSAGING_MODE: 'demo' })).toBe(false)
    expect(isMessagingDemoEnabled({ DEV: true, VITE_MESSAGING_MODE: 'demo' })).toBe(true)
  })
})
