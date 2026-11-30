const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
// Marketplace opportunities have UUID ids; the mock feed's ids are not UUIDs.
export const isMarketplaceId = id => typeof id === 'string' && UUID.test(id)
