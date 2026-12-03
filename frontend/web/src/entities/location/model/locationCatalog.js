import { useEffect, useState } from 'react'
import { foldText } from '@/shared/utils'

// Vietnam's administrative catalog since 2025-07-01: 34 provinces/cities, each with its wards,
// communes and special zones (the district level no longer exists). Source and date are in the
// JSON file. Marketplace stores the location as free text (`province`, `district`, ≤ 100 chars),
// so the catalog only supplies the values; the request payload is unchanged.
const collator = new Intl.Collator('vi', { sensitivity: 'base' })
const PROVINCE_PREFIX = /^(thanh pho|tp\.?|tinh)\s+/
const WARD_PREFIX = /^(phuong|xa|dac khu)\s+/

// Comparison keys that also ignore the unit type ("Tỉnh Lâm Đồng" = "Lam Dong", "Phường Cầu Giấy" = "Cau Giay").
export const provinceKey = value => foldText(value).replace(PROVINCE_PREFIX, '')
export const wardKey = value => foldText(value).replace(WARD_PREFIX, '')

export function buildLocationCatalog(data) {
  const provinces = data.provinces
    .map(province => ({
      name: province.name,
      kind: province.kind,
      wards: [...province.wards].sort((a, b) => collator.compare(wardKey(a), wardKey(b)) || collator.compare(a, b)),
    }))
    .sort((a, b) => collator.compare(a.name, b.name))
  const byKey = new Map(provinces.map(province => [provinceKey(province.name), province]))
  return {
    provinces,
    // The catalog province for a stored value, also when it was typed by hand ("Ha Noi", "TP. Hà Nội").
    findProvince: value => (value ? byKey.get(provinceKey(value)) ?? null : null),
    findWard: (province, value) => (province && value ? province.wards.find(ward => wardKey(ward) === wardKey(value)) ?? null : null),
  }
}

let catalogPromise = null
let catalog = null
// Loaded once, on first use, as its own chunk (about 16 KB gzipped).
export function loadLocationCatalog() {
  catalogPromise ??= import('./vnAdministrativeUnits.json')
    .then(module => (catalog = buildLocationCatalog(module.default)))
    .catch(error => { catalogPromise = null; throw error })
  return catalogPromise
}

// { catalog, isPending, isError }. No QueryClient needed, so filters and forms can use it anywhere.
export function useLocationCatalog() {
  const [state, setState] = useState(() => ({ catalog, isError: false }))
  useEffect(() => {
    if (state.catalog) return undefined
    let active = true
    loadLocationCatalog().then(
      loaded => { if (active) setState({ catalog: loaded, isError: false }) },
      () => { if (active) setState({ catalog: null, isError: true }) },
    )
    return () => { active = false }
  }, [state.catalog])
  return { catalog: state.catalog, isPending: !state.catalog && !state.isError, isError: state.isError }
}

// A new province clears the ward/commune; choosing the same province keeps it.
export const changeProvince = (current, province) => ({ province, district: province === current.province ? current.district : '' })

const CURRENT = 'Current value'
// A value that is not in the catalog (typed before this selector, or from an older catalog) stays
// selectable as it is, so editing a request never changes its location unless the user does.
const withCurrent = (options, value) => (value && !options.some(option => option.value === value) ? [{ value, label: value, hint: CURRENT }, ...options] : options)

// Options for both selects. Wards follow the catalog province matched without diacritics or unit
// type, so an older "Ha Noi" still lists Hà Nội's wards.
export function locationOptions(catalog, { province, district }) {
  const match = catalog?.findProvince(province) ?? null
  return {
    match,
    provinces: withCurrent((catalog?.provinces ?? []).map(item => ({ value: item.name, label: item.name, hint: item.kind === 'city' ? 'City' : undefined })), province),
    districts: withCurrent((match?.wards ?? []).map(ward => ({ value: ward, label: ward })), district),
  }
}
