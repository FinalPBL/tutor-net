// eslint-disable-next-line no-unused-vars
import React from 'react'
import { useEffect, useRef } from 'react'
import { formatOpportunityTitle } from '@/shared/utils'
import { HOME_STYLES } from '@/shared/ui/homeStyles'

export function OpportunityTitle({ title }) {
  const containerRef = useRef(null)
  const textRef = useRef(null)
  const formatted = formatOpportunityTitle(title)
  const grade = formatted.match(/(?:\s*[·•]\s*)?Grade\s+\d+\s*$/)?.[0] ?? ''
  const name = grade ? formatted.slice(0, -grade.length) : formatted

  useEffect(() => {
    const container = containerRef.current
    const text = textRef.current
    const updateTooltip = () => {
      if (text.scrollWidth > text.clientWidth) container.title = title
      else container.removeAttribute('title')
    }
    updateTooltip()
    const observer = new ResizeObserver(updateTooltip)
    observer.observe(container)
    return () => observer.disconnect()
  }, [title])

  return (
    <p ref={containerRef} data-opportunity-title className={`flex min-w-0 items-baseline ${HOME_STYLES.itemTitle}`}>
      <span ref={textRef} className="min-w-0 truncate">{name}</span>
      {grade && <span data-opportunity-grade className="shrink-0 whitespace-nowrap">{grade}</span>}
    </p>
  )
}
