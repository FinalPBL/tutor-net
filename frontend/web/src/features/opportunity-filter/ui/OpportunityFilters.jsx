// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { useState } from 'react'
import { useEffect } from 'react'
import { FILTER_CONTROL_TOKENS } from '@/shared/ui/filterControlTokens'
import { GRADES } from '@/shared/constants'
import { Card, Chip, CloseIcon } from '@/shared/ui'
import {
  BUDGET_PRESETS,
  DAY_OPTIONS,
  LOCATION_OPTIONS,
  SUBJECT_OPTIONS,
  TEACHING_MODE_FILTERS,
  TIME_OPTIONS,
} from '@/features/opportunity-filter/model/filterConfig'
import { getSectionFilterCounts, getBudgetPreset, updateBudgetRange, toggleBudgetPreset } from '@/features/opportunity-filter/model/effectiveFilters'
import { getActiveFilterCount, toggleGradeGroup } from '@/features/opportunity-filter/model/filterOpportunities'
import { ChipGroup } from '@/features/opportunity-filter/ui/ChipGroup'
import { RequestVisibilityControls } from '@/features/opportunity-filter/ui/RequestVisibilityControls'
import { FilterSection } from '@/features/opportunity-filter/ui/FilterSection'
import { PriceRangeInput } from '@/features/opportunity-filter/ui/PriceRangeInput'
import { formatDayLabel, formatGradeLabel, formatSubjectLabel, formatTeachingModeLabel, formatTimeLabel } from '@/features/opportunity-filter/model/filterLabels'

const DEFAULT_OPEN_SECTIONS = Object.freeze({ subjects: true, grade: false, mode: true, location: false, budget: true, schedule: false })
const GRADE_GROUPS = Object.freeze([
  { label: '1–5', grades: GRADES.slice(0, 5) },
  { label: '6–9', grades: GRADES.slice(5, 9) },
  { label: '10–12', grades: GRADES.slice(9, 12) },
])

function FilterContent({ filters, onChange, onClear, resultCount, onClose, focusSection }) {
  const [openSections, setOpenSections] = useState(DEFAULT_OPEN_SECTIONS)
  useEffect(() => {
    if (!focusSection) return
    document.getElementById(focusSection)?.scrollIntoView({ behavior: 'smooth', block: 'nearest' })
  }, [focusSection])
  const activeCount = getActiveFilterCount(filters)
  const sectionCounts = getSectionFilterCounts(filters)
  const selectedPreset = getBudgetPreset(filters)
  const budgetError = filters.budgetMin && filters.budgetMax && Number(filters.budgetMin) > Number(filters.budgetMax)
    ? 'Minimum must be less than or equal to maximum.'
    : ''

  const update = (key, value) => onChange(key === 'budgetMin' || key === 'budgetMax'
    ? updateBudgetRange(filters, key, value) : { ...filters, [key]: value })
  const toggle = (key, value) => update(key, filters[key].includes(value) ? filters[key].filter(item => item !== value) : [...filters[key], value])
  const selectedGrades = Array.isArray(filters.grade) ? filters.grade : (filters.grade ? [filters.grade] : [])
  const toggleGrade = value => update('grade', selectedGrades.includes(value) ? selectedGrades.filter(item => item !== value) : [...selectedGrades, value])
  const toggleGradeGroupSelection = grades => update('grade', toggleGradeGroup(selectedGrades, grades))
  const toggleSection = key => setOpenSections(current => ({ ...current, [key]: !current[key] }))

  return (
    <div className="flex min-h-0 min-w-0 flex-col">
      <div className="sticky top-0 z-10 flex min-w-0 items-center justify-between gap-2 border-b border-stone-200 bg-white pb-2">
        <h2 className="text-lg font-semibold text-stone-900">Filters{activeCount > 0 && ` (${activeCount})`}</h2>
        {activeCount > 0 && <button type="button" onClick={onClear} className="text-xs font-semibold text-primary hover:underline">Clear all ({activeCount})</button>}
      </div>
      <div className="mt-2 min-w-0 max-h-[calc(100vh-var(--home-sidebar-top)-5rem)] overflow-y-auto overflow-x-hidden pr-3 [box-sizing:border-box] [scrollbar-gutter:stable] max-lg:max-h-[calc(85vh-8rem)]">
        <FilterSection showDivider={false} id="subjects" title="Subject" count={sectionCounts.subjects} open={openSections.subjects || focusSection === 'subjects'} onToggle={() => toggleSection('subjects')}>
          <SubjectChips values={filters.subjects} onToggle={value => toggle('subjects', value)} />
        </FilterSection>
        <FilterSection id="grade" title="Grade" count={sectionCounts.grade} open={openSections.grade || focusSection === 'grade'} onToggle={() => toggleSection('grade')}>
          <GradeGroups selectedGrades={selectedGrades} onToggleGrade={toggleGrade} onToggleGroup={toggleGradeGroupSelection} />
        </FilterSection>
        <FilterSection id="mode" title="Teaching mode" count={sectionCounts.mode} open={openSections.mode || focusSection === 'mode'} onToggle={() => toggleSection('mode')}>
          <ChipGroup label="Teaching mode" options={TEACHING_MODE_FILTERS} values={filters.teachingModes} onToggle={value => toggle('teachingModes', value)} formatLabel={option => formatTeachingModeLabel(option.id)} />
        </FilterSection>
        <FilterSection id="location" title="Location" count={sectionCounts.location} open={openSections.location || focusSection === 'location'} onToggle={() => toggleSection('location')}>
          <label htmlFor="location" className={`sr-only ${FILTER_CONTROL_TOKENS.subLabel}`}>Location</label>
          <div className="relative">
            <input id="location" role="combobox" list="location-suggestions" aria-autocomplete="list" value={filters.location} onChange={event => update('location', event.target.value)} placeholder="Any district" className={`${FILTER_CONTROL_TOKENS.input} w-full rounded-lg border border-neutral-400 bg-white px-3.5 pr-10 outline-none focus:ring-2 focus:ring-primary`} />
            {filters.location && <button type="button" aria-label="Clear location" onClick={() => update('location', '')} className="absolute right-2 top-1/2 -translate-y-1/2 rounded p-1 text-stone-500 hover:text-primary"><CloseIcon className="h-4 w-4" /></button>}
          </div>
          <datalist id="location-suggestions">{LOCATION_OPTIONS.map(location => <option key={location} value={location} />)}</datalist>
        </FilterSection>
        <FilterSection id="budget" title="Budget" count={sectionCounts.budget} open={openSections.budget || focusSection === 'budget'} onToggle={() => toggleSection('budget')}>
          <PriceRangeInput min={filters.budgetMin} max={filters.budgetMax} error={budgetError} onChange={update} />
          <div className="mt-3 flex flex-wrap gap-1.5">
            {BUDGET_PRESETS.map(preset => <Chip key={preset.id} size="sm" selected={selectedPreset === preset.id} onClick={() => onChange(toggleBudgetPreset(filters, preset))}>{preset.label}</Chip>)}
          </div>
        </FilterSection>
        <FilterSection id="schedule" title="Schedule" count={sectionCounts.schedule} open={openSections.schedule || focusSection === 'schedule'} onToggle={() => toggleSection('schedule')}>
          <p className={`mb-2 ${FILTER_CONTROL_TOKENS.subLabel} text-stone-500`}>Days</p>
          <ChipGroup label="Days" options={DAY_OPTIONS} values={filters.scheduleDays} onToggle={value => toggle('scheduleDays', value)} formatLabel={option => formatDayLabel(option.id)} />
          <p className={`mb-2 mt-3 ${FILTER_CONTROL_TOKENS.subLabel} text-stone-500`}>Time of day</p>
          <ChipGroup label="Time of day" options={TIME_OPTIONS} values={filters.scheduleTimes} onToggle={value => toggle('scheduleTimes', value)} formatLabel={option => formatTimeLabel(option.id)} />
        </FilterSection>
        <RequestVisibilityControls filters={filters} onChange={onChange} />
      </div>
      <div className="sticky bottom-0 mt-3 flex items-center gap-3 border-t border-stone-200 bg-white pt-3 lg:hidden">
        {activeCount > 0 && <button type="button" onClick={onClear} className="text-xs font-semibold text-primary">Clear all</button>}
        <button type="button" onClick={onClose} className="ml-auto rounded-full bg-primary px-4 py-2 text-sm font-semibold text-white">Show {resultCount} results</button>
      </div>
    </div>
  )
}

function SubjectChips({ values, onToggle }) {
  const [expanded, setExpanded] = useState(false)
  const visibleOptions = expanded ? SUBJECT_OPTIONS : SUBJECT_OPTIONS.slice(0, 5)
  return (
    <ChipGroup
      label="Subject"
      options={[...visibleOptions, ...(SUBJECT_OPTIONS.length > 5 ? [{ id: 'more', name: expanded ? 'Show less' : '+ More', control: true }] : [])]}
      values={values}
      onToggle={value => value === 'more' ? setExpanded(current => !current) : onToggle(value)}
      formatLabel={option => formatSubjectLabel(option.id)}
    />
  )
}

function GradeGroups({ selectedGrades, onToggleGrade, onToggleGroup }) {
  return (
    <div className="space-y-2">
      <div className="flex flex-wrap gap-1.5">
        {GRADES.slice(0, 12).map(grade => (
          <Chip key={grade.id} size="sm" selected={selectedGrades.includes(grade.id)} onClick={() => onToggleGrade(grade.id)}>{formatGradeLabel(grade.id)}</Chip>
        ))}
        {GRADES.filter(grade => !/^\d+$/.test(grade.id)).map(grade => <Chip key={grade.id} size="sm" selected={selectedGrades.includes(grade.id)} onClick={() => onToggleGrade(grade.id)}>{grade.name}</Chip>)}
      </div>
      <div className="flex flex-wrap gap-3">
      {GRADE_GROUPS.map(group => {
        const groupIds = group.grades.map(grade => grade.id)
        const groupSelected = groupIds.every(id => selectedGrades.includes(id))
        return <button type="button" key={group.label} aria-pressed={groupSelected} onClick={() => onToggleGroup(group.grades)} className="text-xs font-medium text-primary hover:underline">{group.label}</button>
      })}
      </div>
    </div>
  )
}

export function OpportunityFilters({ filters, onChange, onClear, resultCount, mode = 'all', focusSection }) {
  const [isDrawerOpen, setIsDrawerOpen] = useState(false)
  const activeCount = getActiveFilterCount(filters)

  return (
    <>
      {(mode === 'all' || mode === 'mobile') && <div>
        <button type="button" onClick={() => setIsDrawerOpen(true)} className="flex w-full items-center justify-between rounded-xl border border-stone-200 bg-white px-4 py-3 text-sm font-semibold text-stone-800">
          <span>Filters{activeCount > 0 && ` (${activeCount})`}</span>
        </button>
      </div>
      }
      {(mode === 'all' || mode === 'desktop') && <Card padding="compact" className="min-w-0 max-h-[calc(100vh-var(--home-sidebar-top))] overflow-hidden [box-sizing:border-box]">
        <FilterContent filters={filters} onChange={onChange} onClear={onClear} resultCount={resultCount} focusSection={focusSection} />
      </Card>
      }
      {isDrawerOpen && (mode === 'all' || mode === 'mobile') && <div className="fixed inset-0 z-30 bg-black/30" role="presentation" onClick={() => setIsDrawerOpen(false)}>
        <div className="absolute inset-x-0 bottom-0 max-h-[85vh] rounded-t-2xl bg-white p-4" role="dialog" aria-modal="true" aria-label="Filters" onClick={event => event.stopPropagation()}>
          <FilterContent filters={filters} onChange={onChange} onClear={onClear} resultCount={resultCount} focusSection={focusSection} onClose={() => setIsDrawerOpen(false)} />
        </div>
      </div>}
    </>
  )
}
