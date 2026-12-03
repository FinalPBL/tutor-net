import { expect, test } from 'vitest'
import { build } from 'vite'
import { execFileSync } from 'node:child_process'
import { mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { env } from 'node:process'
import { fileURLToPath, pathToFileURL } from 'node:url'

// Runs tests/fixtures/layout-regression-browser.jsx in headless Chrome (set CHROME_BIN), like the
// other *-browser tests.
test.skipIf(!env.CHROME_BIN)('shared layout contains CTAs and preserves sidebar geometry across route navigation', async () => {
  const directory = mkdtempSync(join(tmpdir(), 'tutornet-profile-forms-'))
  try {
    await build({
      configFile: fileURLToPath(new URL('../vite.config.js', import.meta.url)),
      logLevel: 'error',
      define: { 'process.env.NODE_ENV': JSON.stringify('development'), 'import.meta.env.DEV': 'true' },
      build: {
        outDir: directory, emptyOutDir: false, minify: false, cssCodeSplit: false,
        lib: { entry: fileURLToPath(new URL('./fixtures/layout-regression-browser.jsx', import.meta.url)), formats: ['iife'], name: 'ProfileFormsBrowserTest', fileName: 'fixture' },
      },
    })
    const files = readdirSync(directory)
    const scriptUrl = pathToFileURL(join(directory, files.find(file => file.endsWith('.js')))).href
    const css = readFileSync(join(directory, files.find(file => file.endsWith('.css'))), 'utf8')
    const path = join(directory, 'profile-forms.html')
    writeFileSync(path, '<!doctype html><html><head><meta charset="utf-8"><style>' + css + '</style></head><body><div id="root"></div><script>window.addEventListener("error", function(event) { var pre = document.createElement("pre"); pre.id = "browser-results"; pre.textContent = JSON.stringify({success:false,error:event.message}); document.body.append(pre); });</script><script src="' + scriptUrl + '"></script></body></html>')
    const output = execFileSync(env.CHROME_BIN, [
      '--headless', '--allow-file-access-from-files', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
      '--disable-background-networking', '--disable-extensions', '--virtual-time-budget=120000',
      '--user-data-dir=' + join(directory, 'chrome-profile'), '--dump-dom', pathToFileURL(path).href,
    ], { encoding: 'utf8', timeout: 60000, maxBuffer: 6 * 1024 * 1024, stdio: ['ignore', 'pipe', 'pipe'] })
    const match = output.match(/<pre id="browser-results">([^<]+)<\/pre>/)
    expect(match, output.slice(0, 3000)).not.toBeNull()
    const result = JSON.parse(match[1].replaceAll('&gt;', '>').replaceAll('&lt;', '<').replaceAll('&amp;', '&'))
    expect(result, result.error).toMatchObject({ success: true })
    expect(result.navigation).toEqual([768, 1024, 1440, 1920])
    expect(result.checks).toEqual([390, 768, 1024, 1440, 1920].flatMap(width => ['three', 'two'].flatMap(columns => ['tutor', 'learner'].map(role => `${width}:${columns}:${role}`))))
  } finally {
    rmSync(directory, { force: true, recursive: true })
  }
}, 90000)
