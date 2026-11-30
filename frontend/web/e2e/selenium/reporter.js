// node:test reporter: statuses come only from test:pass / test:fail events; expected and
// actual results are joined from the per-test evidence files written by the harness.
import { readFile, writeFile, mkdir } from 'node:fs/promises'
import { resolve } from 'node:path'
import { inspect } from 'node:util'
import { RUN_DIR } from './config.js'

const ID = /^(FR01|REG|VER|SES|PRO|MKT)-\d{3}/

export default async function* reporter(source) {
  const tests = []
  const fileErrors = []
  for await (const { type, data } of source) {
    if (type === 'test:stdout' || type === 'test:stderr') { yield data.message; continue }
    if (type === 'test:diagnostic' && /Screenshot/.test(data.message)) { yield `  # ${data.message}\n`; continue }
    if (type !== 'test:pass' && type !== 'test:fail') continue
    const id = data.name.match(ID)?.[0]
    if (!id) {
      if (type === 'test:fail') {
        fileErrors.push({ name: data.name, file: data.file, error: inspect(data.details?.error, { depth: 6 }) })
        yield `FAIL (file-level) ${data.name}\n${inspect(data.details?.error, { depth: 4 })}\n`
      }
      continue
    }
    const status = data.skip || data.todo ? 'SKIP' : type === 'test:pass' ? 'PASS' : 'FAIL'
    const result = { id, name: data.name, status, durationMs: Math.round(data.details?.duration_ms ?? 0),
      error: status === 'FAIL' ? String(data.details?.error?.cause?.message ?? data.details?.error?.message ?? data.details?.error) : null }
    tests.push(result)
    yield `${status.padEnd(4)} ${data.name} (${(result.durationMs / 1000).toFixed(1)} s)${result.error ? `\n     ${result.error.split('\n')[0]}` : ''}\n`
  }
  for (const test of tests) {
    try {
      const evidence = JSON.parse(await readFile(resolve(RUN_DIR, 'evidence', `${test.id}.json`), 'utf8'))
      Object.assign(test, { title: evidence.title, expected: evidence.expected, actual: evidence.actual ?? null, screenshot: evidence.screenshot ?? null, browserVersion: evidence.browserVersion })
    } catch { /* evidence missing: reported as-is */ }
  }
  const summary = {
    total: tests.length,
    passed: tests.filter(t => t.status === 'PASS').length,
    failed: tests.filter(t => t.status === 'FAIL').length,
    skipped: tests.filter(t => t.status === 'SKIP').length,
    fileErrors: fileErrors.length,
  }
  await mkdir(RUN_DIR, { recursive: true })
  await writeFile(resolve(RUN_DIR, 'results.json'), JSON.stringify({ summary, tests, fileErrors }, null, 2))
  const cell = v => String(v ?? '').replace(/\|/g, '\\|').replace(/\n/g, ' ')
  const md = [
    `# Selenium E2E (real Identity) — ${RUN_DIR.split('/').pop()}`, '',
    `**${summary.passed}/${summary.total} PASS**, ${summary.failed} FAIL, ${summary.skipped} SKIP, ${summary.fileErrors} file-level errors.`, '',
    '| ID | Test case | Expected | Status | Time | Actual / error |', '|---|---|---|---|---|---|',
    ...tests.map(t => `| ${t.id} | ${cell(t.title ?? t.name)} | ${cell(t.expected)} | ${t.status} | ${(t.durationMs / 1000).toFixed(1)} s | ${cell(t.error ?? JSON.stringify(t.actual))} |`),
    ...(fileErrors.length ? ['', '## File-level errors', ...fileErrors.map(e => `- ${e.name}: ${cell(e.error.split('\n')[0])}`)] : []),
  ].join('\n')
  await writeFile(resolve(RUN_DIR, 'SUMMARY.md'), md + '\n')
  yield `\nSUMMARY ${summary.passed}/${summary.total} PASS, ${summary.failed} FAIL, ${summary.skipped} SKIP, ${summary.fileErrors} file-level errors\n`
}
