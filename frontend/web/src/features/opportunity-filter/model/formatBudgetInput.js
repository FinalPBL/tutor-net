export function formatBudgetInput(value) {
  const digits = String(value).replaceAll(',', '').replace(/\D/g, '')
  return digits ? Number(digits).toLocaleString('en-US') : ''
}
