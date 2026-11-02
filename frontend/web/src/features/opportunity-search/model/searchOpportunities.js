export function searchOpportunities(opportunities, searchText) {
  const query = searchText.trim().replace(/\s+/g, ' ').toLowerCase()
  if (!query) return opportunities

  return opportunities.filter(opportunity => {
    const request = opportunity.request ?? opportunity
    return [request.title, request.location, request.subjectId, request.gradeId]
      .filter(Boolean)
      .some(value => String(value).toLowerCase().includes(query))
  })
}
