const BYTES_PER_KB = 1024
const BYTES_PER_MB = BYTES_PER_KB * BYTES_PER_KB
const formatter = new Intl.NumberFormat('en-US', { maximumFractionDigits: 1 })
export function formatFileSize(bytes) {
  return bytes >= BYTES_PER_MB ? formatter.format(bytes / BYTES_PER_MB) + ' MB' : formatter.format(bytes / BYTES_PER_KB) + ' KB'
}
