// eslint-disable-next-line no-unused-vars
import React from 'react'
import { COMPOSER_TOKENS } from './composerTokens'

// Reuse the current signed image URL; viewing it adds no API operation or visibility grant.
export function PostPhoto({ src }) {
  return <a href={src} target="_blank" rel="noopener noreferrer" aria-label="View full post image (opens in a new tab)" className="block rounded-lg focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">
    <img src={src} alt="Post image" className={COMPOSER_TOKENS.postPhoto} loading="lazy" />
    <span className="mt-1 block text-right text-xs font-medium text-primary">View full image ↗</span>
  </a>
}
