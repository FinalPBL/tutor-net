import { expect, test } from 'vitest'
import { build } from 'vite'
import { execFileSync } from 'node:child_process'
import { mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { env } from 'node:process'
import { fileURLToPath, pathToFileURL } from 'node:url'

test.skipIf(!env.CHROME_BIN).each([false, true])('Chrome checks Phase 1 accessibility (reduced motion: %s)', async reduced => {
  const directory = mkdtempSync(join(tmpdir(), 'tutornet-accessibility-'))
  try {
    await build({
      mode: 'test',
      configFile: fileURLToPath(new URL('../vite.config.js', import.meta.url)),
      logLevel: 'error',
      define: { 'process.env.NODE_ENV': JSON.stringify('development') },
      build: {
        outDir: directory, emptyOutDir: false, minify: false, cssCodeSplit: false,
        lib: { entry: fileURLToPath(new URL('./fixtures/accessibility-browser.jsx', import.meta.url)), formats: ['iife'], name: 'NetworkBrowserTest', fileName: 'fixture' },
      },
    })
    const files = readdirSync(directory)
    const scriptUrl = pathToFileURL(join(directory, files.find(file => file.endsWith('.js')))).href
    const css = readFileSync(join(directory, files.find(file => file.endsWith('.css'))), 'utf8')
    const path = join(directory, 'accessibility.html')
    writeFileSync(path, '<!doctype html><html><head><meta charset="utf-8"><style>' + css + '</style></head><body><div id="root"></div><script>window.addEventListener("error", function(event) { var pre = document.createElement("pre"); pre.id = "browser-results"; pre.textContent = JSON.stringify({success:false,error:event.message}); document.body.append(pre); });</script><script src="' + scriptUrl + '"></script></body></html>')
    const output = execFileSync(env.CHROME_BIN, [
      '--headless', ...(reduced ? ['--force-prefers-reduced-motion'] : []), '--allow-file-access-from-files', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
      '--disable-background-networking', '--disable-extensions', '--virtual-time-budget=30000',
      '--user-data-dir=' + join(directory, 'chrome-profile'), '--dump-dom', pathToFileURL(path).href,
    ], { encoding: 'utf8', timeout: 30000, maxBuffer: 6 * 1024 * 1024, stdio: ['ignore', 'pipe', 'pipe'] })
    const match = output.match(/<pre id="browser-results">([^<]+)<\/pre>/)
    expect(match, output.slice(0, 3000)).not.toBeNull()
    const result = JSON.parse(match[1].replaceAll('&gt;', '>').replaceAll('&lt;', '<').replaceAll('&amp;', '&'))
    expect(result, result.error).toMatchObject({ success: true })
    expect(result.checks).toHaveLength(4)
  } finally {
    rmSync(directory, { force: true, recursive: true })
  }
}, 45000)
