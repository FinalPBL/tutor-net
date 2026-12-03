// FIX-23: dependent Province/City → Ward/Commune selection on the official 2025 catalog.
// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import { buildLocationCatalog, changeProvince, loadLocationCatalog, locationOptions, LocationSelect } from '@/entities/location'
import { foldText, matchesFoldedText } from '@/shared/utils'
import data from '@/entities/location/model/vnAdministrativeUnits.json'
import { SearchableSelect } from '@/shared/ui'
import { filterOpportunities, INITIAL_OPPORTUNITY_FILTERS } from '@/features/opportunity-filter'
import { getGroupedFilters } from '@/features/opportunity-filter/model/activeFilterGroups'

const catalog = buildLocationCatalog(data)

describe('location catalog', () => {
  it('holds the 34 provinces and cities and their 3,321 communal units, without duplicates', () => {
    expect(catalog.provinces).toHaveLength(34)
    expect(catalog.provinces.reduce((sum, province) => sum + province.wards.length, 0)).toBe(3321)
    expect(new Set(catalog.provinces.map(province => province.name)).size).toBe(34)
    for (const province of catalog.provinces) expect(new Set(province.wards).size).toBe(province.wards.length)
    // Every value fits the Marketplace limit (province/district ≤ 100).
    expect(catalog.provinces.every(province => province.name.length <= 100 && province.wards.every(ward => ward.length <= 100))).toBe(true)
  })

  it('names provinces without the unit type and keeps the ward type', () => {
    const hanoi = catalog.findProvince('Hà Nội')
    expect(hanoi).toMatchObject({ name: 'Hà Nội', kind: 'city' })
    expect(hanoi.wards).toContain('Phường Cầu Giấy')
    expect(catalog.findProvince('Lâm Đồng')).toMatchObject({ kind: 'province' })
  })

  it('finds provinces and wards ignoring diacritics, đ, case and the unit type', () => {
    for (const value of ['ha noi', 'HA NOI', 'Thành phố Hà Nội', 'TP. Hà Nội', 'tp ha noi']) expect(catalog.findProvince(value)?.name).toBe('Hà Nội')
    expect(catalog.findProvince('tinh dak lak')?.name).toBe('Đắk Lắk')
    expect(catalog.findProvince('Bình Dương')).toBeNull() // merged into Hồ Chí Minh City in 2025
    expect(catalog.findWard(catalog.findProvince('Hà Nội'), 'cau giay')).toBe('Phường Cầu Giấy')
  })

  it('loads lazily and caches the same catalog', async () => {
    const first = await loadLocationCatalog()
    expect(first.provinces).toHaveLength(34)
    expect(await loadLocationCatalog()).toBe(first)
  })
})

describe('search text folding', () => {
  it('matches with or without Vietnamese diacritics', () => {
    expect(foldText('  Phường   Cầu Giấy ')).toBe('phuong cau giay')
    expect(foldText('Đà Nẵng')).toBe('da nang')
    expect(matchesFoldedText('Phường Cầu Giấy', 'cau giay')).toBe(true)
    expect(matchesFoldedText('Phường Cầu Giấy', 'Cầu Giấy')).toBe(true)
    expect(matchesFoldedText('Phường Cầu Giấy', 'cau giấy')).toBe(true)
    expect(matchesFoldedText('Phường Cầu Giấy', 'dong da')).toBe(false)
    expect(matchesFoldedText('anything', '')).toBe(true)
  })
})

describe('dependent selection', () => {
  it('clears the ward when the province changes and keeps it otherwise', () => {
    const current = { province: 'Hà Nội', district: 'Phường Cầu Giấy' }
    expect(changeProvince(current, 'Hồ Chí Minh')).toEqual({ province: 'Hồ Chí Minh', district: '' })
    expect(changeProvince(current, 'Hà Nội')).toEqual(current)
    expect(changeProvince(current, '')).toEqual({ province: '', district: '' })
  })

  it('lists only the wards of the chosen province', () => {
    const { districts } = locationOptions(catalog, { province: 'Đà Nẵng', district: '' })
    expect(districts.map(option => option.value)).toEqual(catalog.findProvince('Đà Nẵng').wards)
    expect(districts.some(option => option.value === 'Phường Cầu Giấy')).toBe(false)
    expect(locationOptions(catalog, { province: '', district: '' }).districts).toEqual([])
  })

  it('keeps an older free-text location selectable as the current value when editing', () => {
    const { provinces, districts, match } = locationOptions(catalog, { province: 'Ha Noi', district: 'Cầu Giấy' })
    expect(provinces[0]).toEqual({ value: 'Ha Noi', label: 'Ha Noi', hint: 'Current value' })
    expect(districts[0]).toEqual({ value: 'Cầu Giấy', label: 'Cầu Giấy', hint: 'Current value' })
    expect(match.name).toBe('Hà Nội') // its wards are still offered
    const exact = locationOptions(catalog, { province: 'Hà Nội', district: 'Phường Cầu Giấy' })
    expect(exact.provinces.some(option => option.hint === 'Current value')).toBe(false)
    expect(exact.districts.some(option => option.hint === 'Current value')).toBe(false)
  })
})

describe('LocationSelect markup', () => {
  it('renders two labelled comboboxes, province required only when asked', () => {
    const markup = renderToStaticMarkup(<LocationSelect idPrefix="request-" province="" district="" provinceRequired onChange={() => {}} />)
    expect(markup).toContain('id="request-province"')
    expect(markup).toContain('id="request-district"')
    expect(markup.match(/role="combobox"/g)).toHaveLength(2)
    expect(markup).toContain('Province or city<span class="ml-1 text-red-600">*</span>')
    expect(markup).toContain('Ward or commune (optional)')
    expect(renderToStaticMarkup(<LocationSelect idPrefix="f-" province="" district="" onChange={() => {}} />)).toContain('Province or city (optional)')
  })

  it('SearchableSelect shows the chosen label and its errors', () => {
    const markup = renderToStaticMarkup(<SearchableSelect id="p" label="Province" value="b" options={[{ value: 'a', label: 'A' }, { value: 'b', label: 'Bé' }]} onChange={() => {}} error="Choose one." />)
    expect(markup).toContain('value="Bé"')
    expect(markup).toContain('aria-invalid="true"')
    expect(markup).toContain('Choose one.')
  })
})

describe('Find Requests location filter', () => {
  const requests = [
    { id: 'cg', location: 'Phường Cầu Giấy, Hà Nội' },
    { id: 'old', location: 'Cau Giay, Ha Noi' },
    { id: 'dn', location: 'Phường Hải Châu, Đà Nẵng' },
  ].map(request => ({ ...request, subjectId: 'm', gradeId: 'g', teachingMode: 'OFFLINE', rate: { min: 0, max: 0 }, preferredTimes: [] }))
  const ids = filters => filterOpportunities(requests, { ...INITIAL_OPPORTUNITY_FILTERS, ...filters }).map(request => request.id)

  it('filters by province, then by ward, also matching older text without diacritics', () => {
    expect(ids({ location: 'Hà Nội' })).toEqual(['cg', 'old'])
    expect(ids({ location: 'Hà Nội', locationArea: 'Phường Cầu Giấy' })).toEqual(['cg'])
    expect(ids({ location: 'Đà Nẵng' })).toEqual(['dn'])
    expect(ids({})).toEqual(['cg', 'old', 'dn'])
  })

  it('shows one active chip for the location and clears both values', () => {
    const groups = getGroupedFilters({ ...INITIAL_OPPORTUNITY_FILTERS, location: 'Hà Nội', locationArea: 'Phường Cầu Giấy' })
    const group = groups.find(item => item.key === 'location')
    expect(group.label).toBe('Location: Phường Cầu Giấy, Hà Nội')
    expect(group.clear()).toEqual({ location: '', locationArea: '' })
  })
})
