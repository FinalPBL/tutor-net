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

// Search key that ignores Vietnamese diacritics, đ/Đ, case and repeated spaces:
// "Phường Cầu Giấy", "phuong cau giay" and "PHUONG  CAU GIAY" fold to the same text.
export function foldText(value) {
  return String(value ?? '')
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replace(/[đĐ]/g, 'd')
    .toLowerCase()
    .replace(/\s+/g, ' ')
    .trim()
}

export const matchesFoldedText = (text, query) => {
  const needle = foldText(query)
  return !needle || foldText(text).includes(needle)
}
