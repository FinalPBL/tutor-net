import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { OpportunityCard } from '@/widgets/opportunity-card'
import { OpportunityPrimaryAction, WithdrawOfferButton } from '@/features/send-offer'
import { getOpportunityViewState } from '@/entities/opportunity'
import { getFeedPosts } from '@/entities/post'
import { OFFER_STATUS, OPPORTUNITY_STATUS, POST_ACTION_LABELS } from '@/shared/constants'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

const fixture = getFeedPosts().find(post => post.request)
const combinations = Object.values(OPPORTUNITY_STATUS).flatMap(postStatus =>
  [undefined, ...Object.values(OFFER_STATUS)].map(offerStatus => [postStatus, offerStatus]))

function renderCard(variant, postStatus, offerStatus, canApply = true) {
  const post = { ...fixture, request: { ...fixture.request, status: postStatus } }
  const offer = offerStatus ? { opportunityId: post.request.id, status: offerStatus } : undefined
  return renderToStaticMarkup(React.createElement(MemoryRouter, null,
    React.createElement(OpportunityCard, {
      variant, post, offer, engagement: variant === 'feed' ? post.engagement : undefined, applications: offer ? [offer] : [], canApply,
      onOpen: vi.fn(), onApply: vi.fn(), onWithdraw: vi.fn(), onDismiss: vi.fn(),
    })))
}

function body(markup) {
  const start = markup.indexOf('<section data-opportunity-body')
  expect(start).toBeGreaterThanOrEqual(0)
  const end = markup.indexOf('</section>', start)
  return markup.slice(start, end + '</section>'.length)
}

describe('single opportunity body across card variants', () => {
  test('details use the shared container-query grid token', () => {
    const markup = renderCard('feed', OPPORTUNITY_STATUS.OPEN, undefined)
    expect(markup).toContain('details-body')
    expect(markup).toContain('[--details-two-col:45rem]')
    expect(markup).toContain('details-grid')
  })

  test.each(combinations)('identical markup for post %s and offer %s', (postStatus, offerStatus) => {
    const feed = renderCard('feed', postStatus, offerStatus)
    const list = renderCard('list', postStatus, offerStatus)
    const sharedBody = body(feed)
    expect(sharedBody).toBe(body(list))
    expect(sharedBody).toContain('Location')
    expect(sharedBody).toContain('Preferred times')
    expect(sharedBody).toContain('Applicants')
    expect(sharedBody).toContain('Da Nang · Offline')
    expect(sharedBody).toContain('150k–200k ₫ / session')
    expect(sharedBody).toContain('font-semibold text-stone-900')
    expect(sharedBody).not.toContain('>OFFLINE<')
    expect(sharedBody).not.toContain('aria-label="Save"')
    for (const card of [feed, list]) {
      expect(card.match(/data-opportunity-body/g)).toHaveLength(1)
      expect(card.match(/aria-label="Save"/g)).toHaveLength(1)
    }
    expect(feed).not.toContain('aria-label="Like"')
    expect(feed).not.toContain('aria-label="Comment"')
    expect(feed).toContain(`aria-label="${POST_ACTION_LABELS.SEND}"`)
    expect(feed).not.toContain(fixture.engagement.likes + ' likes')
    expect(feed).not.toContain(fixture.engagement.comments + ' comments')
    expect(feed).toContain('aria-label="Save"')
    expect(list).toContain('aria-label="Save"')
    expect(list).toContain(`aria-label="${POST_ACTION_LABELS.SEND}"`)
    expect(list.match(/aria-label="Save"/g)).toHaveLength(1)
    expect(list).toContain('min-h-[var(--post-action-height)]')
    expect(list).toContain('>Share</span>')
    expect(list).not.toContain(' likes</span>')
    expect(list).not.toContain(' comments</span>')
    expect(list).not.toContain('Follow')
    expect(list).not.toContain('aria-label="More options"')
    const opportunity = { ...fixture.request, status: postStatus }
    const offer = offerStatus ? { status: offerStatus } : undefined
    const viewState = getOpportunityViewState(opportunity, offer)
    if (viewState.action.type === 'none') {
      expect(sharedBody).not.toContain('data-opportunity-actions')
      expect(sharedBody).not.toContain('border-t')
      expect(sharedBody).toContain('150k–200k ₫ / session')
    } else {
      expect(sharedBody).toContain('data-opportunity-actions')
      expect(sharedBody).toContain('>' + viewState.action.label + '</button>')
      if (viewState.action.disabled) expect(sharedBody).toContain('disabled=""')
      if (viewState.action.kind === 'withdraw') {
        expect(sharedBody).toContain('<dialog')
        expect(sharedBody).toContain('Withdraw your application?')
      }
    }
    expect(feed).toContain('is looking for a tutor')
    expect(feed).toContain('aria-label="Hide post"')
    for (const action of ['Like', 'Comment', 'Hide post']) {
      expect(list).not.toContain('aria-label="' + action + '"')
    }
    expect(list.indexOf('aria-label="Save"')).toBeGreaterThan(list.indexOf('</section>'))
    expect(feed.indexOf('aria-label="Save"')).toBeGreaterThan(feed.indexOf('</section>'))
    for (const card of [feed, list]) expect(card.match(/aria-label="Save"/g)).toHaveLength(1)
  })

  test('read-only variants still have the identical body and no primary button', () => {
    const feed = body(renderCard('feed', OPPORTUNITY_STATUS.OPEN, undefined, false))
    expect(feed).toBe(body(renderCard('list', OPPORTUNITY_STATUS.OPEN, undefined, false)))
    expect(feed).not.toContain('>Apply</button>')
    expect(feed).not.toContain('data-opportunity-actions')
  })

  test('Message dispatch and withdrawal confirmation are shared feature behavior', () => {
    const onMessage = vi.fn()
    const onApply = vi.fn()
    const accepted = getOpportunityViewState(fixture.request, { status: OFFER_STATUS.ACCEPTED })
    const message = OpportunityPrimaryAction({ action: accepted.action, onApply, onMessage })
    message.props.onApply()
    expect(onMessage).toHaveBeenCalledOnce()
    expect(onApply).not.toHaveBeenCalled()
    const pending = getOpportunityViewState(fixture.request, { status: OFFER_STATUS.PENDING })
    const onWithdraw = vi.fn()
    const withdraw = OpportunityPrimaryAction({ action: pending.action, onWithdraw })
    expect(withdraw.type).toBe(WithdrawOfferButton)
    expect(withdraw.props.onConfirm).toBe(onWithdraw)
  })
})

test('engagement belongs only to the feed layer, outside opportunity data', () => {
  for (const post of getFeedPosts()) {
    expect(post.engagement).toEqual({ likes: expect.any(Number), comments: expect.any(Number) })
    expect(post).not.toHaveProperty('likes')
    expect(post).not.toHaveProperty('comments')
    if (post.request) {
      for (const field of ['engagement', 'likes', 'comments', 'reactions']) {
        expect(post.request).not.toHaveProperty(field)
      }
    }
  }
})
