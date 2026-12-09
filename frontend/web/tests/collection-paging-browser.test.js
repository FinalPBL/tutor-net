import { expect, test } from 'vitest'
import { build } from 'vite'
import { execFileSync } from 'node:child_process'
import { mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { env } from 'node:process'
import { fileURLToPath, pathToFileURL } from 'node:url'

test.skipIf(!env.CHROME_BIN)('Chrome exercises real paged Notifications and Messaging pages', async () => {
  const directory = mkdtempSync(join(tmpdir(), 'tutornet-collection-paging-'))
  try {
    await build({
      configFile: fileURLToPath(new URL('../vite.config.js', import.meta.url)),
      logLevel: 'error',
      define: {
        'process.env.NODE_ENV': JSON.stringify('development'),
        'import.meta.env.VITE_FIREBASE_API_KEY': JSON.stringify('browser-fixture'),
        'import.meta.env.VITE_FIREBASE_AUTH_DOMAIN': JSON.stringify('localhost'),
        'import.meta.env.VITE_FIREBASE_PROJECT_ID': JSON.stringify('browser-fixture'),
        'import.meta.env.VITE_FIREBASE_APP_ID': JSON.stringify('browser-fixture'),
      },
      plugins: [{
        name: 'browser-firebase-stub',
        enforce: 'pre',
        resolveId(source) {
          if (['firebase/app', 'firebase/auth', 'firebase/firestore'].includes(source)) return fileURLToPath(new URL('./fixtures/firebase-browser-stub.js', import.meta.url))
        },
      }],
      build: {
        outDir: directory, emptyOutDir: false, minify: false, cssCodeSplit: false,
        lib: { entry: fileURLToPath(new URL('./fixtures/collection-paging-browser.jsx', import.meta.url)), formats: ['iife'], name: 'CollectionPagingBrowserTest', fileName: 'fixture' },
      },
    })
    const files = readdirSync(directory)
    const scriptUrl = pathToFileURL(join(directory, files.find(file => file.endsWith('.js')))).href
    const css = readFileSync(join(directory, files.find(file => file.endsWith('.css'))), 'utf8')
    const htmlPath = join(directory, 'collection-paging.html')
    writeFileSync(htmlPath, '<!doctype html><html><head><meta charset="utf-8"><style>' + css + '</style></head><body><div id="app"></div><script>window.addEventListener("error", function(event) { var pre=document.createElement("pre"); pre.id="browser-results"; pre.textContent=JSON.stringify({success:false,error:event.message}); document.body.append(pre); });</script><script src="' + scriptUrl + '"></script></body></html>')
    const output = execFileSync(env.CHROME_BIN, [
      '--headless', '--allow-file-access-from-files', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
      '--disable-background-networking', '--disable-extensions', '--virtual-time-budget=30000',
      '--user-data-dir=' + join(directory, 'chrome-profile'), '--dump-dom', pathToFileURL(htmlPath).href,
    ], { encoding: 'utf8', timeout: 30000, maxBuffer: 6 * 1024 * 1024, stdio: ['ignore', 'pipe', 'pipe'] })
    const match = output.match(/<pre id="browser-results">([^<]+)<\/pre>/)
    expect(match, output.slice(0, 3000)).not.toBeNull()
    const result = JSON.parse(match[1].replaceAll('&gt;', '>').replaceAll('&lt;', '<').replaceAll('&amp;', '&'))
    expect(result, result.error).toMatchObject({ success: true })
    expect(result.checks).toEqual(['notifications-pages-and-unread-count', 'messaging-pages-and-late-actor-response'])
  } finally { rmSync(directory, { force: true, recursive: true }) }
}, 45000)
