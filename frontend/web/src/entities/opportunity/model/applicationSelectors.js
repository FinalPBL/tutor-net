import { OFFER_STATUS } from '@/shared/constants'

const AGE_UNITS = Object.freeze({ m: 60 * 1000, h: 60 * 60 * 1000, d: 24 * 60 * 60 * 1000, w: 7 * 24 * 60 * 60 * 1000 })

function getSentAge(value = '') {
  if (/just now/i.test(value)) return 0
  const match = value.match(/(\d+)\s*([mhdw])/i)
  return match ? Number(match[1]) * AGE_UNITS[match[2].toLowerCase()] : Number.POSITIVE_INFINITY
}

export function sortApplicationsBySentTime(applications = []) {
  return [...applications].sort((left, right) => {
    const ageDifference = getSentAge(left.appliedAgo) - getSentAge(right.appliedAgo)
    return ageDifference || String(right.id).localeCompare(String(left.id))
  })
}

export function getApplicationSummary(applications = []) {
  const totals = {
    all: applications.length,
    [OFFER_STATUS.PENDING]: applications.filter(application => application.status === OFFER_STATUS.PENDING).length,
    [OFFER_STATUS.ACCEPTED]: applications.filter(application => application.status === OFFER_STATUS.ACCEPTED).length,
    [OFFER_STATUS.REJECTED]: applications.filter(application => application.status === OFFER_STATUS.REJECTED).length,
  }
  return {
    totals,
    acceptedShare: totals.all ? totals[OFFER_STATUS.ACCEPTED] / totals.all : 0,
  }
}
