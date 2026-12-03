import { MobileFilterDrawer } from './MobileFilterDrawer'
// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { useEffect, useId, useRef, useState } from 'react'
import { FILTER_CONTROL_TOKENS } from '@/shared/ui/filterControlTokens'
import { GRADES } from '@/shared/constants'
import { Card, Chip, ScrollFade } from '@/shared/ui'
import { LocationSelect } from '@/entities/location'
import {
  BUDGET_PRESETS,
  DAY_OPTIONS,
  FILTER_GROUPS,
  FILTER_SECTIONS,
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

const GRADE_GROUPS = Object.freeze([
  { label: '1–5', grades: GRADES.slice(0, 5) },
  { label: '6–9', grades: GRADES.slice(5, 9) },
  { label: '10–12', grades: GRADES.slice(9, 12) },
])

function getSecondaryActiveCount(sectionCounts) {
  return FILTER_SECTIONS
    .filter(section => section.group === 'secondary')
    .reduce((total, section) => total + sectionCounts[section.countKey], 0)
}

function getInitialOpenSections(sectionCounts) {
  return Object.fromEntries(FILTER_SECTIONS.map(section => [
    section.id,
    section.defaultOpen || section.group === 'secondary' && sectionCounts[section.countKey] > 0,
  ]))
}

function FilterContent({ filters, onChange, onClear, resultCount, onClose, focusSection, isDrawer = false, unavailableSections = {}, hiddenVisibility = [] }) {
  const instanceId = useId()
  const idPrefix = isDrawer ? `${instanceId}-` : ''
  const sectionCounts = getSectionFilterCounts(filters)
  const [openSections, setOpenSections] = useState(() => getInitialOpenSections(sectionCounts))
  const previousSecondaryActive = useRef(getSecondaryActiveCount(sectionCounts) > 0)
  useEffect(() => {
    if (!focusSection) return
    document.getElementById(`${idPrefix}${focusSection}`)?.scrollIntoView({ behavior: 'smooth', block: 'nearest' })
  }, [focusSection, idPrefix])
  const activeCount = getActiveFilterCount(filters)
  useEffect(() => {
    const secondaryActive = getSecondaryActiveCount(sectionCounts) > 0
    if (secondaryActive !== previousSecondaryActive.current) {
      setOpenSections(current => Object.fromEntries(FILTER_SECTIONS.map(section => [
        section.id,
        section.group === 'secondary' ? secondaryActive : current[section.id],
      ])))
      previousSecondaryActive.current = secondaryActive
    }
  }, [sectionCounts])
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
  const sectionContent = {
    subjects: <SubjectChips values={filters.subjects} onToggle={value => toggle('subjects', value)} />,
    grade: <GradeGroups selectedGrades={selectedGrades} onToggleGrade={toggleGrade} onToggleGroup={toggleGradeGroupSelection} />,
    mode: <ChipGroup label="Teaching mode" options={TEACHING_MODE_FILTERS} values={filters.teachingModes} onToggle={value => toggle('teachingModes', value)} formatLabel={option => formatTeachingModeLabel(option.id)} />,
    budget: <>
      <PriceRangeInput idPrefix={idPrefix} min={filters.budgetMin} max={filters.budgetMax} error={budgetError} onChange={update} />
      <div className="mt-3 flex flex-wrap gap-1.5">
        {BUDGET_PRESETS.map(preset => <Chip key={preset.id} size="sm" selected={selectedPreset === preset.id} onClick={() => onChange(toggleBudgetPreset(filters, preset))}>{preset.label}</Chip>)}
      </div>
    </>,
    location: <LocationSelect idPrefix={`${idPrefix}location-`} size="filter" clearable className="grid gap-3"
      province={filters.location} district={filters.locationArea} onChange={next => onChange({ ...filters, location: next.province, locationArea: next.district })} />,
    schedule: <>
      <p className={`mb-2 ${FILTER_CONTROL_TOKENS.subLabel} text-stone-500`}>Days</p>
      <ChipGroup label="Days" options={DAY_OPTIONS} values={filters.scheduleDays} onToggle={value => toggle('scheduleDays', value)} formatLabel={option => formatDayLabel(option.id)} />
      <p className={`mb-2 mt-3 ${FILTER_CONTROL_TOKENS.subLabel} text-stone-500`}>Time of day</p>
      <ChipGroup label="Time of day" options={TIME_OPTIONS} values={filters.scheduleTimes} onToggle={value => toggle('scheduleTimes', value)} formatLabel={option => formatTimeLabel(option.id)} />
      <p className="mt-2 text-xs text-stone-500">By session start: morning before 12:00, afternoon 12:00–16:45, evening from 17:00.</p>
    </>,
  }

  return (
    <div data-testid="filter-panel-content" className="flex min-h-0 min-w-0 flex-1 flex-col overflow-hidden">
      <div className="flex h-12 min-w-0 shrink-0 items-center justify-between gap-2 border-b border-stone-200 bg-white">
        <h2 className="text-lg font-semibold text-stone-900">Filters{activeCount > 0 && ` (${activeCount})`}</h2>
        {activeCount > 0 && <button type="button" onClick={onClear} className="text-xs font-semibold text-primary hover:underline">Clear all ({activeCount})</button>}
      </div>
      <ScrollFade className="mt-2 flex-1" scrollClassName="h-full min-w-0 overflow-x-hidden pr-3 pb-[var(--home-card-padding)] [--scroll-fade-background:white] [box-sizing:border-box] [scrollbar-gutter:stable] [scrollbar-width:thin] [&::-webkit-scrollbar]:w-1.5 [&::-webkit-scrollbar-thumb]:rounded-full [&::-webkit-scrollbar-thumb]:bg-stone-300" testId="filter-sections-scroll">
        {FILTER_GROUPS.map((group, groupIndex) => {
          const sections = FILTER_SECTIONS.filter(section => section.group === group.id)
          const secondaryCount = sections.reduce((total, section) => total + sectionCounts[section.countKey], 0)
          return <div key={group.id}>
            {group.label && <div className="flex items-center gap-2 px-1 pb-1 pt-3 text-xs font-semibold uppercase tracking-wide text-stone-500"><span>{group.label}</span>{secondaryCount > 0 && <span className="h-1.5 w-1.5 rounded-full bg-primary" aria-label={`${secondaryCount} active filters`} />}</div>}
            {sections.map((section, sectionIndex) => (
              <FilterSection key={section.id} showDivider={groupIndex > 0 || sectionIndex > 0} id={`${idPrefix}${section.id}`} title={section.title} count={sectionCounts[section.countKey]} open={openSections[section.id] || focusSection === section.id} onToggle={() => toggleSection(section.id)}>
                {/* FIX-21: a filter the data cannot support is one line of explanation, not a block of disabled controls. */}
                {unavailableSections[section.id]
                  ? <><p id={`${idPrefix}${section.id}-unavailable`} className="text-xs text-stone-500">{unavailableSections[section.id]}</p></>
                  : sectionContent[section.id]}
              </FilterSection>
            ))}
          </div>
        })}
        <RequestVisibilityControls filters={filters} onChange={onChange} hidden={hiddenVisibility} />
      </ScrollFade>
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

export function OpportunityFilters({ filters, onChange, onClear, resultCount, mode = 'all', focusSection, unavailableSections, hiddenVisibility }) {
  const [isDrawerOpen, setIsDrawerOpen] = useState(false)
  const activeCount = getActiveFilterCount(filters)

  return (
    <>
      {(mode === 'all' || mode === 'mobile') && <div>
        <button type="button" aria-haspopup="dialog" aria-expanded={isDrawerOpen} onClick={() => setIsDrawerOpen(true)} className="flex w-full items-center justify-between rounded-xl border border-stone-200 bg-white px-4 py-3 text-sm font-semibold text-stone-800">
          <span>Filters{activeCount > 0 && ` (${activeCount})`}</span>
        </button>
      </div>
      }
      {(mode === 'all' || mode === 'desktop') && <Card padding="compact" className="hidden min-[768px]:flex min-h-0 min-w-0 flex-col overflow-hidden [box-sizing:border-box]">
        <FilterContent filters={filters} onChange={onChange} onClear={onClear} resultCount={resultCount} focusSection={focusSection} unavailableSections={unavailableSections} hiddenVisibility={hiddenVisibility} />
      </Card>
      }
      {isDrawerOpen && (mode === 'all' || mode === 'mobile') && <MobileFilterDrawer onClose={() => setIsDrawerOpen(false)}>
        <FilterContent isDrawer filters={filters} onChange={onChange} onClear={onClear} resultCount={resultCount} focusSection={focusSection} unavailableSections={unavailableSections} hiddenVisibility={hiddenVisibility} onClose={() => setIsDrawerOpen(false)} />
      </MobileFilterDrawer>}
    </>
  )
}
