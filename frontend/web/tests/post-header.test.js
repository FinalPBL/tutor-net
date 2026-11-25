import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { PostHeader } from '@/shared/ui'
import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'
import { getFeedPosts } from '@/entities/post'
import { ChipGroup } from '@/features/opportunity-filter/ui/ChipGroup'
import { OpportunityFilters, INITIAL_OPPORTUNITY_FILTERS, formatSubjectLabel } from '@/features/opportunity-filter'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())
const author = getFeedPosts().find(post => post.request).author
const renderHeader = variant => renderToStaticMarkup(React.createElement(PostHeader, { author, variant, onDismiss: vi.fn() }))

test('feed and list use identical header tokens, avatar size and two-line text styles', () => {
  const feed = renderHeader('feed')
  const list = renderHeader('list')
  for (const markup of [feed, list]) {
    for (const token of ['minHeight', 'verticalPadding', 'horizontalPadding', 'gap', 'name', 'subtitle', 'rightSlot']) {
      expect(markup).toContain(POST_HEADER_TOKENS[token])
    }
    expect(POST_HEADER_TOKENS.avatarSize).toBe('md')
    expect(markup).toContain('h-12 w-12 text-base')
    expect(markup).not.toContain('h-8 w-8 text-xs')
    expect(markup.match(/<p /g)).toHaveLength(2)
    expect(markup).toContain('>Parent · Da Nang · 2h</p>')
    expect(markup).not.toContain('>2h</p>')
  }
  expect(feed).toContain('is looking for a tutor')
  expect(list).not.toContain('is looking for a tutor')
})

test('only right-slot controls differ and list Save has the same icon hit area', () => {
  const feed = renderHeader('feed')
  const list = renderHeader('list')
  for (const label of ['More options', 'Hide post']) {
    expect(feed).toContain('aria-label="' + label + '"')
    expect(list).not.toContain('aria-label="' + label + '"')
  }
  expect(feed).toContain('+ Follow')
  expect(feed).not.toContain('aria-label="Save"')
  expect(list).not.toContain('Follow')
  expect(list.match(/aria-label="Save"/g)).toHaveLength(1)
  expect(list).toContain(POST_HEADER_TOKENS.iconHitArea)
})

test('feed subtitles consistently contain role, area and relative time', () => {
  for (const post of getFeedPosts()) {
    expect(post.author.subtitle.split(' · ')).toHaveLength(3)
    expect(post.author.subtitle.split(' · ')[1]).toBe('Da Nang')
  }
})

test.each(['+ More', 'Show less'])('subject control preserves its %s label', name => {
  const markup = renderToStaticMarkup(React.createElement(ChipGroup, {
    label: 'Subjects', options: [{ id: 'more', name, control: true }], values: [],
    onToggle: vi.fn(), formatLabel: option => formatSubjectLabel(option.id),
  }))
  expect(markup).toContain('>' + name + '</span>')
  expect(markup).not.toContain('>more</span>')
})

test('filter header keeps one divider above the first section', () => {
  const markup = renderToStaticMarkup(React.createElement(OpportunityFilters, {
    mode: 'desktop', filters: INITIAL_OPPORTUNITY_FILTERS, onChange: vi.fn(), onClear: vi.fn(),
  }))
  const beforeSubjects = markup.slice(0, markup.indexOf('<section id="subjects"'))
  const subjectsStart = markup.match(/<section id="subjects" class="([^"]*)"/)[1]
  expect(beforeSubjects.match(/\bborder-b(?=\s|")/g)).toHaveLength(1)
  expect(subjectsStart).not.toContain('border-t')
  expect(markup).toContain('>+ More</span>')
})
