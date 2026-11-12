export function getCatalogOptions(catalog = []) {
  return catalog.map(item => ({ id: item.id, name: item.name, status: item.status }))
}

export function isCatalogSelectionValid(value, catalog = []) {
  return catalog.some(item => item.id === value && item.status === 'ACTIVE')
}

export function retryCatalogQueries(subjectQuery, gradeQuery) {
  return Promise.all([subjectQuery.refetch(), gradeQuery.refetch()])
}
