// Profile validation hardening: equivalence partitions (EP) and boundary values (BVA) for the
// FE validators, each boundary taken from the Profile Service validators and confirmed live
// on 2026-11-25 (see docs/integration/profile-service.md#validation-rules). No rule goes
// beyond the contract except the documented existing UI limits.
import React from 'react'
import { describe, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import {
  PROFILE_RULES, codePoints, textError, yearError, validatePersonalFields, validateEducationFields, serverFieldErrors,
  avatarSignatureType, avatarFileError, toPersonalPatch, initialsOf,
} from '@/entities/profile'
import { toEducationPayload } from '@/features/edit-education'
import { getLearnerFieldErrors } from '@/features/learner-profile-setup/model/validation'
import { Avatar, SelectField, TextAreaField } from '@/shared/ui'

vi.stubGlobal('React', React)
const EMOJI = '😀' // one code point, two UTF-16 units
const L = 'Field'
const PNG = [137, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 13]
const JPG = [255, 216, 255, 224, 0, 16, 74, 70, 73, 70]
const file = (bytes, type, size) => {
  const blob = new Blob([new Uint8Array(bytes)], { type })
  return size === undefined ? blob : Object.assign(blob.slice(0, blob.size, type), { size })
}
const sized = (bytes, type, size) => ({ type, size, slice: () => new Blob([new Uint8Array(bytes)]) })

describe('text fields: trimmed, code points, blank = empty', () => {
  test.each([
    // [partition, value, max, required, expected]
    ['required, empty', '', 150, true, /Enter your field/],
    ['required, whitespace only', '   \t ', 150, true, /Enter your field/],
    ['required, 1 char (min)', 'a', 150, true, ''],
    ['required, max - 1', 'a'.repeat(149), 150, true, ''],
    ['required, max', 'a'.repeat(150), 150, true, ''],
    ['required, max + 1', 'a'.repeat(151), 150, true, /at most 150/],
    ['max in emoji (300 UTF-16 units)', EMOJI.repeat(150), 150, true, ''],
    ['max + 1 in emoji', EMOJI.repeat(151), 150, true, /at most 150/],
    ['surrounding spaces do not count', `  ${'a'.repeat(150)}  `, 150, true, ''],
    ['optional, empty', '', 150, false, ''],
    ['optional, whitespace only (sent as null)', '   ', 150, false, ''],
    ['optional, max + 1', 'b'.repeat(151), 150, false, /at most 150/],
  ])('%s', (_, value, max, required, expected) => {
    const error = textError(value, { label: L, required, max })
    if (expected === '') expect(error).toBe('')
    else expect(error).toMatch(expected)
  })
  test('code points match the Backend count', () => {
    expect(codePoints(EMOJI.repeat(3))).toBe(3)
    expect(EMOJI.repeat(3).length).toBe(6)
  })
})

describe('personal information (PATCH /profiles/me)', () => {
  const ok = { fullName: 'Learner', bio: '', locationId: '' }
  test.each([
    ['valid minimum', ok, {}],
    ['fullName blank', { ...ok, fullName: '  ' }, { fullName: /Enter your full name/ }],
    ['fullName 150 code points', { ...ok, fullName: EMOJI.repeat(150) }, {}],
    ['fullName 151', { ...ok, fullName: 'n'.repeat(151) }, { fullName: /150/ }],
    ['bio 500 (existing UI limit)', { ...ok, bio: 'b'.repeat(500) }, {}],
    ['bio 501', { ...ok, bio: 'b'.repeat(501) }, { bio: /500/ }],
    ['location from the list', { ...ok, locationId: 'l-1' }, {}],
    ['location not in the list', { ...ok, locationId: 'tampered' }, { locationId: /from the list/ }],
  ])('%s', (_, values, expected) => {
    const errors = validatePersonalFields(values, { locationIds: ['l-1'] })
    expect(Object.keys(errors).sort()).toEqual(Object.keys(expected).sort())
    for (const [key, pattern] of Object.entries(expected)) expect(errors[key]).toMatch(pattern)
  })
  test('blank optional text is sent as null, never as spaces (Backend rejects "  ")', () => {
    expect(toPersonalPatch({ fullName: ' A ', bio: '   ', locationId: '' })).toEqual({ fullName: 'A', bio: null, locationId: null })
  })
  test('a location is not checked against the list until the list has loaded', () => {
    expect(validatePersonalFields({ fullName: 'A', bio: '', locationId: 'x' })).toEqual({})
  })
})

describe('learner profile (learner.currentGrade, locationId)', () => {
  const options = { gradeIds: ['9', 'university'], locationIds: ['l-1'] }
  test.each([
    ['both chosen', { grade: '9', location: 'l-1' }, []],
    ['grade missing (UI rule)', { grade: '', location: 'l-1' }, ['grade']],
    // Location is optional, as in the contract (not a learner completion field).
    ['location empty (optional)', { grade: '9', location: '' }, []],
    ['grade outside the list', { grade: '13', location: 'l-1' }, ['grade']],
    ['location outside the list', { grade: '9', location: 'other' }, ['location']],
  ])('%s', (_, values, fields) => {
    expect(Object.keys(getLearnerFieldErrors(values, options)).sort()).toEqual(fields)
  })
  test('every stored grade name fits learner.currentGrade (≤ 50)', async () => {
    const { GRADES } = await import('@/shared/constants')
    for (const grade of GRADES) expect(codePoints(grade.name)).toBeLessThanOrEqual(PROFILE_RULES.currentGrade.max)
  })
})

describe('education years: integer 1..9999, end ≥ start (Fields.year, YearRange)', () => {
  test.each([
    ['empty (null)', '', ''],
    ['min - 1 = 0', '0', /1 to 9999/],
    ['min = 1', '1', ''],
    ['min + 1 = 2', '2', ''],
    ['typical 2022', '2022', ''],
    ['max - 1 = 9998', '9998', ''],
    ['max = 9999', '9999', ''],
    ['max + 1 = 10000', '10000', /1 to 9999/],
    ['negative', '-1', /1 to 9999/],
    ['decimal', '2022.5', /1 to 9999/],
    ['exponent', '1e3', /1 to 9999/],
    ['leading zeros 0005 = 5', '0005', ''],
  ])('%s', (_, value, expected) => {
    const error = yearError(value, { label: 'Start year' })
    if (expected === '') expect(error).toBe('')
    else expect(error).toMatch(expected)
  })
  test('text the browser could not parse is an error, not a silent null', () => {
    expect(yearError('', { label: 'Start year', badInput: true })).toMatch(/whole number/)
  })
  test.each([
    ['start = end', '2022', '2022', {}],
    ['end = start + 1', '2022', '2023', {}],
    ['end = start - 1', '2023', '2022', { endYear: /before start/ }],
    ['only start', '2022', '', {}],
    ['only end', '', '2020', {}],
    // BACKEND_CONTRACT_GAP: the contract accepts any year 1..9999 (confirmed: 1 → 5 is stored).
    ['start = 1, end = 5 (accepted by contract)', '1', '5', {}],
  ])('range: %s', (_, startYear, endYear, expected) => {
    const errors = validateEducationFields({ institutionName: 'DUT', startYear, endYear })
    expect(Object.keys(errors)).toEqual(Object.keys(expected))
    for (const [key, pattern] of Object.entries(expected)) expect(errors[key]).toMatch(pattern)
  })
  test('years are sent as JSON integers (strings are rejected by the Backend)', () => {
    expect(toEducationPayload({ institutionName: 'DUT', startYear: '0005', endYear: '2026' })).toMatchObject({ startYear: 5, endYear: 2026 })
  })
})

describe('education text fields', () => {
  const base = { institutionName: 'DUT', degree: '', fieldOfStudy: '', startYear: '', endYear: '', description: '' }
  test.each([
    ['institution blank', { institutionName: '  ' }, ['institutionName']],
    ['institution 255', { institutionName: 'i'.repeat(255) }, []],
    ['institution 255 emoji', { institutionName: EMOJI.repeat(255) }, []],
    ['institution 256', { institutionName: 'i'.repeat(256) }, ['institutionName']],
    ['degree 150', { degree: 'd'.repeat(150) }, []],
    ['degree 151', { degree: 'd'.repeat(151) }, ['degree']],
    ['field of study 255', { fieldOfStudy: 'f'.repeat(255) }, []],
    ['field of study 256', { fieldOfStudy: 'f'.repeat(256) }, ['fieldOfStudy']],
    // BACKEND_CONTRACT_GAP: description has no contract limit (20 000 characters are stored).
    ['description 20 000', { description: 'x'.repeat(20000) }, []],
  ])('%s', (_, change, fields) => {
    expect(Object.keys(validateEducationFields({ ...base, ...change })).sort()).toEqual(fields)
  })
})

describe('avatar file (FileValidation)', () => {
  const decodes = size => async () => size
  test.each([
    ['PNG within limits', sized(PNG, 'image/png', 1024), decodes({ width: 10, height: 10 }), ''],
    ['JPEG within limits', sized(JPG, 'image/jpeg', 1024), decodes({ width: 10, height: 10 }), ''],
    ['empty file (0 B)', sized(PNG, 'image/png', 0), decodes({ width: 1, height: 1 }), /JPG or PNG image up to 5 MB/],
    ['exactly 5 MiB', sized(PNG, 'image/png', 5 * 1024 * 1024), decodes({ width: 10, height: 10 }), ''],
    ['5 MiB + 1 B', sized(PNG, 'image/png', 5 * 1024 * 1024 + 1), decodes({ width: 10, height: 10 }), /up to 5 MB/],
    ['GIF type', sized([71, 73, 70, 56, 57, 97, 0, 0, 0], 'image/gif', 10), decodes({ width: 1, height: 1 }), /JPG or PNG/],
    ['text named .png', sized([...new TextEncoder().encode('not an image')], 'image/png', 12), decodes({ width: 1, height: 1 }), /JPG or PNG/],
    ['PNG bytes declared as JPEG', sized(PNG, 'image/jpeg', 12), decodes({ width: 1, height: 1 }), /different extension/],
    ['PNG header that cannot be decoded', sized(PNG, 'image/png', 12), decodes(null), /cannot be read/],
    ['25 000 000 pixels (max)', sized(PNG, 'image/png', 1024), decodes({ width: 5000, height: 5000 }), ''],
    ['25 000 001 pixels', sized(PNG, 'image/png', 1024), decodes({ width: 25_000_001, height: 1 }), /25 megapixels/],
    ['decoder unavailable: the Backend decides', sized(PNG, 'image/png', 1024), decodes(undefined), ''],
  ])('%s', async (_, candidate, decode, expected) => {
    const error = await avatarFileError(candidate, { decode })
    if (expected === '') expect(error).toBe('')
    else expect(error).toMatch(expected)
  })
  test('signature detection', () => {
    expect(avatarSignatureType(new Uint8Array(PNG))).toBe('image/png')
    expect(avatarSignatureType(new Uint8Array(JPG))).toBe('image/jpeg')
    expect(avatarSignatureType(new Uint8Array([1, 2, 3, 4]))).toBeNull()
    expect(file(PNG, 'image/png')).toBeInstanceOf(Blob)
  })
})

describe('inline errors follow the Register form pattern', () => {
  test('Backend field errors map to the form fields', () => {
    const fields = [{ field: 'learner.currentGrade', message: 'Blank or too long' }, { field: 'locationId', message: 'Invalid UUID' }, { field: 'file', message: 'Unreadable file' }, { field: 'endYear', message: 'End must not precede start' }]
    expect(serverFieldErrors(fields)).toEqual({ grade: 'Blank or too long', locationId: 'Invalid UUID', photo: 'Unreadable file', endYear: 'End must not precede start' })
    expect(serverFieldErrors(fields, { aliases: { locationId: 'location' } })).toMatchObject({ location: 'Invalid UUID' })
  })
  test('select and textarea show the message, mark the control invalid and link it', () => {
    const select = renderToStaticMarkup(<SelectField id="grade" label="Grade" placeholder="Select" options={[]} error="Please select" />)
    expect(select).toContain('aria-invalid="true"')
    expect(select).toContain('aria-describedby="grade-error"')
    expect(select).toContain('border-red-500')
    expect(select).toContain('Please select')
    const area = renderToStaticMarkup(<TextAreaField id="bio" label="Bio" error="Too long" />)
    expect(area).toContain('aria-invalid="true"')
    expect(area).toContain('border-red-500')
    expect(renderToStaticMarkup(<SelectField id="g" label="G" placeholder="S" options={[]} />)).not.toContain('aria-invalid')
  })
})

describe('regression: names with characters outside the BMP (found by PRO-015)', () => {
  test('initials never split a surrogate pair', () => {
    expect(initialsOf(EMOJI.repeat(150))).toBe(EMOJI)
    expect(initialsOf(`${EMOJI}a ${EMOJI}b`)).toBe(EMOJI + EMOJI)
    expect(initialsOf('nguyễn văn')).toBe('NV')
    expect(/[\uD800-\uDBFF](?![\uDC00-\uDFFF])/.test(initialsOf(`${EMOJI} x`))).toBe(false)
  })
  test('the Avatar fallback uses whole characters', () => {
    const markup = renderToStaticMarkup(<Avatar name={`${EMOJI}x ${EMOJI}y`} />)
    expect(markup).toContain(EMOJI + EMOJI)
    expect(/[\uD800-\uDBFF](?![\uDC00-\uDFFF])/.test(markup)).toBe(false)
  })
})

