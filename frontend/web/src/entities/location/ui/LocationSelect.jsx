// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { SearchableSelect, TextField } from '@/shared/ui'
import { changeProvince, locationOptions, useLocationCatalog } from '@/entities/location/model/locationCatalog'

// Province/city, then the wards and communes of that province. Values are the catalog names, sent
// as the request's `province` and `district` strings. Changing the province clears the second value.
export function LocationSelect({
  idPrefix, province, district, onChange, onBlur, provinceRequired = false, errors = {}, size = 'default',
  provinceLabel = 'Province or city', districtLabel = 'Ward or commune', clearable = false, className = 'grid gap-3 sm:grid-cols-2',
}) {
  const { catalog, isPending, isError } = useLocationCatalog()
  const provinceText = provinceRequired ? provinceLabel : `${provinceLabel} (optional)`
  const districtText = `${districtLabel} (optional)`

  if (isError) {
    // The catalog chunk could not load: keep the form usable with plain text, as before.
    return (
      <div className={className}>
        <div data-field="province"><TextField id={`${idPrefix}province`} label={provinceText} required={provinceRequired} size={size} maxLength={100} value={province} onChange={event => onChange({ province: event.target.value, district })} onBlur={() => onBlur?.('province')} error={errors.province} /></div>
        <div data-field="district"><TextField id={`${idPrefix}district`} label={districtText} size={size} maxLength={100} value={district} onChange={event => onChange({ province, district: event.target.value })} onBlur={() => onBlur?.('district')} error={errors.district} /></div>
      </div>
    )
  }

  const { match, provinces: provinceOptions, districts: districtOptions } = locationOptions(catalog, { province, district })
  const districtDisabled = isPending || (!province && !district)

  return (
    <div className={className}>
      <div data-field="province">
        <SearchableSelect id={`${idPrefix}province`} label={provinceText} required={provinceRequired} size={size} clearable={clearable || !provinceRequired}
          disabled={isPending} placeholder={isPending ? 'Loading locations…' : 'Search province or city'} options={provinceOptions} value={province}
          onChange={value => onChange(changeProvince({ province, district }, value))} onBlur={() => onBlur?.('province')} error={errors.province} />
      </div>
      <div data-field="district">
        <SearchableSelect id={`${idPrefix}district`} label={districtText} size={size} clearable disabled={districtDisabled}
          placeholder={districtDisabled ? 'Choose a province or city first' : 'Search ward or commune'} options={districtOptions} value={district}
          emptyText={match ? 'No matches' : 'No list for this province'} onChange={value => onChange({ province, district: value })}
          onBlur={() => onBlur?.('district')} error={errors.district} />
      </div>
    </div>
  )
}
