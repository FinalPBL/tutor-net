import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { RemoteFeedState } from '@/pages/home/ui/HomePage'

const originalReact = globalThis.React

beforeEach(() => { globalThis.React = React })
afterEach(() => {
  if (originalReact === undefined) delete globalThis.React
  else globalThis.React = originalReact
})

describe('Remote feed error state', () => {
  test('renders a retry action after the initial page fails', () => {
    const retry = vi.fn()
    const element = RemoteFeedState({ feed: { status: 'error', retry } })
    const markup = renderToStaticMarkup(element)
    const retryButton = element.props.children[1]

    expect(markup).toContain('Retry feed')
    expect(retryButton.props.onClick).toBe(retry)
    retryButton.props.onClick()
    expect(retry).toHaveBeenCalledOnce()
  })
})
