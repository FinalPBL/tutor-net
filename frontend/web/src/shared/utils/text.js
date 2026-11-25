export function truncateAtWord(text, limit) {
  if (text.length <= limit) return text
  const preview = text.slice(0, limit)
  if (/\s/.test(text.charAt(limit))) return preview.trimEnd()
  return preview.replace(/\S+$/, '').trimEnd()
}

export function formatOpportunityTitle(title) {
  return title
    .replace(/\s*[·•]\s*/g, '\u00a0·\u00a0')
    .replace(/\bGrade\s+(\d+)\b/g, 'Grade\u00a0$1')
}
