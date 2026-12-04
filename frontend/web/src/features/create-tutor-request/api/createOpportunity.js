export async function createOpportunity(opportunity, { mode = import.meta.env?.MODE } = {}) {
  if (mode !== 'test') {
    throw Object.assign(new Error('Marketplace create request is unavailable until the published subject/grade and fee contract is mapped.'), { code: 'BACKEND_CONTRACT_GAP' })
  }
  return opportunity
}
