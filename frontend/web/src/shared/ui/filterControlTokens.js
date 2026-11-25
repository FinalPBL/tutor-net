export const FILTER_CONTROL_TOKENS = Object.freeze({
  chip: 'h-8 text-sm',
  input: 'h-10 text-sm',
  sectionTitle: 'text-base',
  subLabel: 'text-[13px]',
})
export const CHIP_SIZES = Object.freeze({
  sm: `${FILTER_CONTROL_TOKENS.chip} px-2`,
  md: 'px-4 py-2 text-sm',
})
export const TEXT_FIELD_SIZES = Object.freeze({
  default: 'h-11 text-base',
  filter: FILTER_CONTROL_TOKENS.input,
})
export const TEXT_FIELD_TOGGLE_SIZES = Object.freeze({
  default: 'h-11 w-11',
  filter: 'h-10 w-10',
})
