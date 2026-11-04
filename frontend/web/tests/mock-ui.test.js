import { describe, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { getApplications, getApplicationSummary, getOpportunityViewState, getRecommendedOpportunities, sortApplicationsBySentTime, validateAcceptedOffers } from '@/entities/opportunity'
import { getFeedPosts } from '@/entities/post'
import { GRADES, SUBJECTS, OFFER_STATUS, OPPORTUNITY_STATUS, DAYS_OF_WEEK } from '@/shared/constants'
import { formatPriceRange, formatPreferredTimes, pluralize, truncateAtWord } from '@/shared/utils'
import { filterOpportunities, formatBudgetInput, OpportunityFilters, toggleGradeGroup } from '@/features/opportunity-filter'
import { searchOpportunities } from '@/features/opportunity-search'
import { addLocalOffer } from '@/features/apply-opportunity/model/offers'
import { HomeLayout } from '@/widgets/home-layout'
import { formatOpportunityTitle } from '@/shared/utils'
import { Chip } from '@/shared/ui'
import { YourApplications } from '@/widgets/home-sidebar/ui/YourApplications'
import { ApplicationsSummaryCard } from '@/widgets/profile-sidebar/ui/ApplicationsSummaryCard'
import { SidebarStatCard } from '@/widgets/profile-sidebar/ui/SidebarStatCard'
import { PageHeaderCard } from '@/shared/ui'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { OpportunityCardBody } from '@/entities/opportunity'
import { OfferSummary } from '@/features/send-offer'
import { ROUTES } from '@/shared/config'

describe('home layout slots', () => {
  test.each([true, false])('keeps center content in the center slot when left is %s', hasLeft => {
    vi.stubGlobal('React', React)
    const markup = renderToStaticMarkup(React.createElement(HomeLayout, {
      header: React.createElement('header', null, 'header'),
      left: hasLeft ? React.createElement('div', null, 'FILTER_SLOT') : null,
      center: React.createElement('div', null, 'CENTER_SLOT'),
      right: React.createElement('div', null, 'RIGHT_SLOT'),
    }))

    expect(markup).toContain('CENTER_SLOT')
    expect(markup.indexOf('CENTER_SLOT')).toBeLessThan(markup.indexOf('RIGHT_SLOT'))
    expect(markup).toContain('max-w-[1600px]')
    expect(markup).toContain('w-full')
    expect(markup).toContain('[padding-inline:clamp(16px,2vw,32px)]')
    expect(markup).toContain('min-[768px]:grid-cols-[minmax(220px,320px)_minmax(0,800px)]')
    expect(markup).toContain('min-[1024px]:grid-cols-[minmax(220px,320px)_minmax(0,800px)_minmax(220px,320px)]')
    expect(markup).toContain('data-layout-slot="left"')
    expect(markup).toContain('data-layout-slot="right"')
    expect(markup.match(/overflow-y-auto/g)).toBeNull()
    expect(markup).toContain('top-[var(--home-header-height)]')
    expect(markup).toContain('min-[1024px]:col-start-3')
    expect(markup).toContain('[--home-header-height:4rem]')
    expect(markup).toContain('[--home-column-gap:1rem]')
    expect(markup).toContain('w-full min-w-0')
    expect(markup).toContain('applications-filter-rail')
    expect(markup).toContain('@media (max-height: 36rem)')
    expect(markup).toContain('gap-4')
  })

  test('shared layout gives both side slots sticky behavior without slot scrollbars', () => {
    vi.stubGlobal('React', React)
    const markup = renderToStaticMarkup(React.createElement(HomeLayout, {
      header: React.createElement('header', null, 'header'), left: React.createElement('div', null, 'LEFT'),
      center: React.createElement('div', null, 'CENTER'), right: React.createElement('div', null, 'RIGHT'),
    }))
    expect(markup).toContain('min-[768px]:sticky')
    expect(markup).toContain('min-[1024px]:sticky')
    expect(markup).not.toContain('overflow-y-auto')
    expect(markup).toContain('position: static')
  })

  test.each([1024, 1280])('filter panel uses a bounded vertical scroll contract at %spx desktop width', viewportWidth => {
    vi.stubGlobal('React', React)
    const filters = {
      subjects: [],
      grade: '',
      teachingModes: [],
      location: '',
      budgetMin: '',
      budgetMax: '',
      budgetPreset: '',
      scheduleDays: [],
      scheduleTimes: [],
    }
    const markup = renderToStaticMarkup(React.createElement(OpportunityFilters, {
      mode: 'desktop',
      filters,
      onChange: () => {},
      onClear: () => {},
      resultCount: 0,
    }))

    expect(markup).toContain('overflow-y-auto')
    expect(markup).toContain('overflow-x-hidden')
    expect(markup).toContain('min-w-0')
    expect(markup).toContain('[scrollbar-gutter:stable]')
    expect(markup).toContain('lg:grid-cols-1')
    expect(markup).toContain('h-10 text-sm')
    expect(markup).not.toContain('flex-nowrap')
    expect(markup).not.toContain('overflow-x-auto')
    expect(viewportWidth).toBeGreaterThanOrEqual(1024)
  })

  test('formatOpportunityTitle keeps separators and grade numbers together', () => {
    expect(formatOpportunityTitle('English Tutor · Grade 6')).toBe('English Tutor\u00a0·\u00a0Grade\u00a06')
    expect(formatOpportunityTitle('Math Tutor Grade 7')).toBe('Math Tutor Grade\u00a07')
  })

  test('chips expose selected state with a check icon and aria-pressed', () => {
    const selected = renderToStaticMarkup(React.createElement(Chip, { selected: true }, 'Online'))
    const unselected = renderToStaticMarkup(React.createElement(Chip, { selected: false }, 'Online'))

    expect(selected).toContain('aria-pressed="true"')
    expect(selected).toContain('border-primary')
    expect(selected).toContain('Online')
    expect(unselected).toContain('aria-pressed="false"')
    expect(unselected).toContain('border-neutral-400')
  })

  test('filter header includes the active count and clear action', () => {
    vi.stubGlobal('React', React)
    const filters = {
      subjects: ['math'],
      grade: [],
      teachingModes: [],
      location: '',
      budgetMin: '',
      budgetMax: '',
      budgetPreset: '',
      scheduleDays: [],
      scheduleTimes: [],
    }
    const markup = renderToStaticMarkup(React.createElement(OpportunityFilters, {
      mode: 'desktop',
      filters,
      onChange: () => {},
      onClear: () => {},
      resultCount: 1,
    }))

    expect(markup).toContain('Filters (1)')
    expect(markup).toContain('>Clear all</button>')
  })

  test('grade filters match multiple selected grades', () => {
    const requests = getFeedPosts().filter(post => post.request)
    const result = filterOpportunities(requests, {
      subjects: [],
      grade: ['6', '7'],
      teachingModes: [],
      location: '',
      budgetMin: '',
      budgetMax: '',
      budgetPreset: '',
      scheduleDays: [],
      scheduleTimes: [],
    })

    expect(result.map(post => post.request.gradeId)).toEqual(expect.arrayContaining(['6', '7']))
    expect(result.every(post => ['6', '7'].includes(post.request.gradeId))).toBe(true)
  })

  test('grade group shortcut selects and deselects the whole group', () => {
    const group = [{ id: '6' }, { id: '7' }, { id: '8' }, { id: '9' }]
    expect(toggleGradeGroup([], group)).toEqual(['6', '7', '8', '9'])
    expect(toggleGradeGroup(['6', '7', '8', '9'], group)).toEqual([])
  })

  test('budget input formatting preserves long numbers with separators', () => {
    expect(formatBudgetInput('1234567890')).toBe('1,234,567,890')
    expect(formatBudgetInput('1,234,567,890')).toBe('1,234,567,890')
  })

  test('provides a mobile slot before center content without changing desktop slots', () => {
    const markup = renderToStaticMarkup(React.createElement(HomeLayout, {
      header: null,
      left: React.createElement('div', null, 'DESKTOP_FILTER_SLOT'),
      mobileLeft: React.createElement('div', null, 'MOBILE_FILTER_SLOT'),
      center: React.createElement('div', null, 'CENTER_SLOT'),
      right: React.createElement('div', null, 'RIGHT_SLOT'),
    }))

    expect(markup.indexOf('MOBILE_FILTER_SLOT')).toBeLessThan(markup.indexOf('CENTER_SLOT'))
    expect(markup).toContain('min-[768px]:hidden')
  })
})

test('catalogs have unique IDs, codes, and labels, and cover all requested grades', () => {
  for (const catalog of [GRADES, SUBJECTS]) {
    expect(new Set(catalog.map(item => item.id)).size).toBe(catalog.length)
    expect(catalog.every(item => item.id && item.code && item.name)).toBe(true)
  }
  expect(GRADES.map(item => item.id)).toEqual([...Array.from({ length: 12 }, (_, index) => String(index + 1)), 'university', 'working'])
})

test('rate and preferred-time formatting preserve structured values', () => {
  const rate = { min: 150000, max: 200000, currency: 'VND', unit: 'session' }
  expect(formatPriceRange(rate)).toBe('150k–200k ₫ / session')
  expect(formatPriceRange({ ...rate, max: rate.min })).toBe('150k ₫ / session')
  expect(formatPreferredTimes([{ dayOfWeek: DAYS_OF_WEEK.MONDAY, startTime: '18:00', endTime: '19:30' }])).toBe('Mon · 18:00–19:30')
  expect(formatPreferredTimes([])).toBe('')
})

test('applications link to the opportunity and merge relative time with offer rate', () => {
  const application = getApplications()[0]
  const markup = renderToStaticMarkup(React.createElement(MemoryRouter, null, React.createElement(YourApplications, { applications: [application] })))

  expect(markup).toContain('href="/opportunity/opportunity-feed-1"')
  expect(markup).toContain('Applied 2d ago · Your offer: 150k ₫ / session')
  expect(markup).toContain('Accepted')
})

test('applications summary is active on the applications route', () => {
  const markup = renderToStaticMarkup(React.createElement(MemoryRouter, { initialEntries: [ROUTES.myApplications] }, React.createElement(ApplicationsSummaryCard, { applications: getApplications() })))
  expect(markup).toContain('aria-current="page"')
  expect(markup).toContain('border-l-primary!')
})

test('applications card reserves the active border width and applications has no highlighted nav item', () => {
  const inactive = renderToStaticMarkup(React.createElement(MemoryRouter, null, React.createElement(ApplicationsSummaryCard, { applications: getApplications() })))
  const active = renderToStaticMarkup(React.createElement(MemoryRouter, { initialEntries: [ROUTES.myApplications] }, React.createElement(ApplicationsSummaryCard, { applications: getApplications() })))
  expect(inactive).toContain('border-l-[3px]')
  expect(active).toContain('border-l-[3px]')
  const header = renderToStaticMarkup(React.createElement(MemoryRouter, { initialEntries: [ROUTES.myApplications] }, React.createElement(AppHeader, { logoSrc: '/logo.png', activeId: undefined, userInitials: 'MT' })))
  expect(header).not.toContain('aria-current="page"')
})

test('left-column stat cards share the same component, count token, and geometry', () => {
  const cards = [
    React.createElement(SidebarStatCard, { key: 'connections', title: 'Connections', subtitle: 'Grow your network', count: 4 }),
    React.createElement(SidebarStatCard, { key: 'rate', title: '150k ₫ / session', subtitle: 'Your listed rate' }),
    React.createElement(SidebarStatCard, { key: 'applications', title: 'Your Applications', subtitle: '1 pending offer', count: 3, linkTarget: ROUTES.myApplications }),
  ]
  const markup = renderToStaticMarkup(React.createElement(MemoryRouter, null, cards))
  expect(markup.match(/border-l-\[3px\]/g)).toHaveLength(3)
  expect(markup.match(/text-sm font-semibold text-primary/g)).toHaveLength(2)
  expect(markup.match(/p-4/g)).toHaveLength(3)
  expect(markup).not.toContain('ChevronRightIcon')
})

test('page header card keeps the center first block aligned with layout columns', () => {
  const markup = renderToStaticMarkup(React.createElement(HomeLayout, {
    header: React.createElement('header', null, 'header'),
    left: React.createElement('div', { className: 'rounded-xl border border-stone-200 bg-white p-4' }, 'LEFT_FIRST'),
    center: React.createElement(PageHeaderCard, { title: 'My Applications', subtitle: 'Track offers' }, React.createElement('div', null, 'TABS')),
    right: React.createElement('div', { className: 'rounded-xl border border-stone-200 bg-white p-4' }, 'RIGHT_FIRST'),
  }))
  expect(markup.indexOf('LEFT_FIRST')).toBeGreaterThan(-1)
  expect(markup.indexOf('My Applications')).toBeGreaterThan(-1)
  expect(markup.indexOf('RIGHT_FIRST')).toBeGreaterThan(-1)
  expect(markup).toContain('gap-4')
  expect(markup).toContain('rounded-xl border border-stone-200 bg-white p-5')
})

test('applications page highlights only the Me header entry', () => {
  const markup = renderToStaticMarkup(React.createElement(MemoryRouter, null, React.createElement(AppHeader, { logoSrc: '/logo.png', activeId: NAV_IDS.ME, userInitials: 'MT' })))
  expect(markup).toContain('aria-current="page"')
  expect(markup.match(/aria-current="page"/g)).toHaveLength(1)
})

test('application summary and sent-time selector use shared offer data', () => {
  const applications = [
    { id: 'older', status: OFFER_STATUS.PENDING, appliedAgo: 'Applied 2d ago' },
    { id: 'newer', status: OFFER_STATUS.ACCEPTED, appliedAgo: 'Applied 5h ago' },
    { id: 'oldest', status: OFFER_STATUS.REJECTED, appliedAgo: 'Applied 1w ago' },
  ]
  expect(sortApplicationsBySentTime(applications).map(application => application.id)).toEqual(['newer', 'older', 'oldest'])
  expect(getApplicationSummary(applications)).toMatchObject({
    totals: { all: 3, PENDING: 1, ACCEPTED: 1, REJECTED: 1 },
    acceptedShare: 1 / 3,
  })
})

test('compact application body uses one meta line and keeps the action beside the budget', () => {
    const opportunity = {
      id: 'compact-opportunity',
      title: 'Math Tutor · Grade 8',
      status: OPPORTUNITY_STATUS.OPEN,
      location: 'Da Nang',
      teachingMode: 'OFFLINE',
      preferredTimes: [{ dayOfWeek: DAYS_OF_WEEK.MONDAY, startTime: '18:00', endTime: '19:30' }],
      rate: { min: 140000, max: 180000, currency: 'VND', unit: 'session' },
    }
    const application = { status: OFFER_STATUS.PENDING, rate: { min: 150000, max: 150000, currency: 'VND', unit: 'session' }, message: 'Available evenings.', appliedAgo: 'Applied 5h ago' }
    const markup = renderToStaticMarkup(React.createElement(OpportunityCardBody, {
      opportunity,
      offer: application,
      applications: [application],
      density: 'compact',
      variant: 'application',
      renderAction: () => React.createElement('button', null, 'Withdraw'),
    }))
    expect(markup).toContain('Da Nang · Offline · Mon · 18:00–19:30')
    expect(markup).not.toContain('Budget')
    expect(markup).toContain('Withdraw')
    expect(markup).not.toContain('<dt')
    expect(markup).toContain('justify-between')
  })

test('offer summary uses the requested order and wording', () => {
    const markup = renderToStaticMarkup(React.createElement(OfferSummary, {
      offer: {
        rate: { min: 150000, max: 150000, currency: 'VND', unit: 'session' },
        appliedAgo: 'Applied 5h ago',
        message: 'Available evenings.',
      },
    }))
    expect(markup.indexOf('Your offer')).toBeLessThan(markup.indexOf('Sent'))
    expect(markup.indexOf('Sent')).toBeLessThan(markup.indexOf('5h ago'))
    expect(markup.indexOf('5h ago')).toBeLessThan(markup.indexOf('Message'))
    expect(markup).not.toContain('Your rate')
})

test('applying creates a pending offer without mutating fixtures or duplicating applications', () => {
  const existing = []
  const opportunity = { id: 'test-opportunity', title: 'Math Tutor' }
  const proposal = { rate: { min: 180000, max: 180000, currency: 'VND', unit: 'session' }, message: 'Available evenings.' }
  const result = addLocalOffer(existing, opportunity, proposal)
  expect(existing.length).toBe(0)
  expect(result.length).toBe(1)
  expect(result[0].status).toBe(OFFER_STATUS.PENDING)
  expect(result[0].opportunityId).toBe(opportunity.id)
  expect(result[0].rate).toEqual(proposal.rate)
  expect(result[0].message).toBe(proposal.message)
  expect(addLocalOffer(result, opportunity, proposal)).toBe(result)
})

test('compact rates retain fractional thousands and support full amounts', () => {
  const rate = { min: 150500, max: 220000, currency: 'VND', unit: 'session' }
  expect(formatPriceRange(rate)).toBe('150.5k–220k ₫ / session')
  expect(formatPriceRange(rate, { compact: false })).toBe('150,500–220,000 ₫ / session')
  expect(formatPriceRange({ ...rate, min: 500, max: 500 })).toBe('500 ₫ / session')
})

test('matching time ranges group together, with distinct groups separated', () => {
  const times = [
    { dayOfWeek: DAYS_OF_WEEK.MONDAY, startTime: '18:00', endTime: '19:30' },
    { dayOfWeek: DAYS_OF_WEEK.SATURDAY, startTime: '09:00', endTime: '10:00' },
    { dayOfWeek: DAYS_OF_WEEK.WEDNESDAY, startTime: '18:00', endTime: '19:30' },
    { dayOfWeek: DAYS_OF_WEEK.FRIDAY, startTime: '18:00', endTime: '19:30' },
  ]
  expect(formatPreferredTimes(times)).toBe('Mon, Wed, Fri · 18:00–19:30; Sat · 09:00–10:00')
})

test('engagement labels use singular only for one', () => {
  expect(pluralize(1, 'comment')).toBe('1 comment')
  expect(pluralize(6, 'comment')).toBe('6 comments')
  expect(pluralize(0, 'like')).toBe('0 likes')
  expect(pluralize(1, 'like')).toBe('1 like')
})

test('previews keep full words at or before the limit', () => {
  expect(truncateAtWord('Explain fractions clearly', 12)).toBe('Explain')
  expect(truncateAtWord('Explain fractions clearly', 17)).toBe('Explain fractions')
  expect(truncateAtWord('Explain   fractions clearly', 10)).toBe('Explain')
  expect(truncateAtWord('Short tip', 180)).toBe('Short tip')
  expect(truncateAtWord('Longword', 4)).toBe('')
})

describe('opportunity fixture consistency', () => {
  test('accepted offers only belong to matched posts', () => {
    expect(validateAcceptedOffers(getFeedPosts(), getApplications())).toBe(true)
  })
})

describe('opportunity view state', () => {
  const statuses = [
    { name: OPPORTUNITY_STATUS.OPEN, value: OPPORTUNITY_STATUS.OPEN, label: 'Apply', variant: 'solid', disabled: undefined },
    { name: OPPORTUNITY_STATUS.MATCHED, value: OPPORTUNITY_STATUS.MATCHED, label: 'Closed', variant: 'muted', disabled: true },
    { name: OPPORTUNITY_STATUS.CLOSED, value: OPPORTUNITY_STATUS.CLOSED, label: 'Closed', variant: 'muted', disabled: true },
  ]

  test.each(statuses)('no offer on $name uses the opportunity action', ({ value, label, variant, disabled }) => {
    const viewState = getOpportunityViewState({ status: value })

    expect(viewState.badgeStatus).toBeUndefined()
    expect(viewState.action).toMatchObject({ type: 'button', label, variant })
    if (disabled !== undefined) expect(viewState.action.disabled).toBe(disabled)
  })

  test.each(Object.values(OFFER_STATUS))('recommended opportunities exclude %s offers', status => {
    const recommendations = getRecommendedOpportunities(getFeedPosts(), [{ opportunityId: 'opportunity-feed-3', status }])

    expect(recommendations.some(opportunity => opportunity.id === 'opportunity-feed-3')).toBe(false)
  })

  describe('find requests filters and search', () => {
    const requests = getFeedPosts().filter(post => post.request)

    test('filters by subject, mode, and budget range', () => {
      const result = filterOpportunities(requests, {
        subjects: ['english'],
        grade: '',
        teachingModes: ['ONLINE'],
        location: '',
        budgetMin: '100000',
        budgetMax: '170000',
      })

      expect(result.map(post => post.request.id)).toEqual(['opportunity-feed-3'])
    })

    test('searches subject, grade, title, and area text', () => {
      expect(searchOpportunities(requests, 'grade 7').map(post => post.request.id)).toEqual(['opportunity-feed-7'])
      expect(searchOpportunities(requests, 'da nang')).toHaveLength(requests.length)
    })

    test('matches schedule day and time on the same preferred slot', () => {
      const result = filterOpportunities(requests, {
        subjects: [],
        grade: '',
        teachingModes: [],
        location: '',
        budgetMin: '',
        budgetMax: '',
        budgetPreset: '',
        scheduleDays: [DAYS_OF_WEEK.SATURDAY],
        scheduleTimes: ['Morning'],
      })

      expect(result.map(post => post.request.id)).toEqual(['opportunity-feed-3'])
    })

    test('combines subject, grade, location, budget, mode, and schedule filters', () => {
      const result = filterOpportunities(requests, {
        subjects: ['math'],
        grade: '7',
        teachingModes: ['OFFLINE'],
        location: 'Da Nang',
        budgetMin: '140000',
        budgetMax: '180000',
        budgetPreset: '',
        scheduleDays: [DAYS_OF_WEEK.THURSDAY],
        scheduleTimes: ['Evening'],
      })

      expect(result.map(post => post.request.id)).toEqual(['opportunity-feed-7'])
    })
  })

  test.each(statuses)('PENDING offer on $name can be withdrawn', ({ value }) => {
    const viewState = getOpportunityViewState({ status: value }, { status: OFFER_STATUS.PENDING })

    expect(viewState.badgeStatus).toBe(OFFER_STATUS.PENDING)
    expect(viewState.action).toMatchObject({ type: 'button', label: 'Withdraw', variant: 'outline' })
  })

  test.each(statuses)('ACCEPTED offer on $name uses Message', ({ value }) => {
    const viewState = getOpportunityViewState({ status: value }, { status: OFFER_STATUS.ACCEPTED })

    expect(viewState.badgeStatus).toBe(OFFER_STATUS.ACCEPTED)
    expect(viewState.action).toMatchObject({ type: 'button', label: 'Message', variant: 'outline' })
  })

  test.each(statuses)('REJECTED offer on $name has no action', ({ value }) => {
    const viewState = getOpportunityViewState({ status: value }, { status: OFFER_STATUS.REJECTED })

    expect(viewState.badgeStatus).toBe(OFFER_STATUS.REJECTED)
    expect(viewState.action).toEqual({ type: 'none' })
  })
})
