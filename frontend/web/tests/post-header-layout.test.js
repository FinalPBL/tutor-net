import { afterEach, beforeAll, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { execFileSync } from 'node:child_process'
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { env } from 'node:process'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { build } from 'vite'
import { OpportunityCard } from '@/widgets/opportunity-card'
import { Chip, TextField, OpportunityTitle } from '@/shared/ui'
import { getFeedPosts } from '@/entities/post'

afterEach(() => vi.unstubAllGlobals())

let css
let script
beforeAll(async () => {
  if (!env.CHROME_BIN) return
  const bundle = await build({
    configFile: fileURLToPath(new URL('../vite.config.js', import.meta.url)),
    logLevel: 'error',
    define: { 'process.env.NODE_ENV': JSON.stringify('development') },
    build: {
      write: false,
      cssCodeSplit: false,
      lib: {
        entry: fileURLToPath(new URL('./fixtures/post-header-layout-browser.jsx', import.meta.url)),
        formats: ['iife'],
        name: 'PostHeaderLayoutFixture',
      },
    },
  })
  const output = [bundle].flat().flatMap(result => result.output)
  css = output.find(file => file.type === 'asset' && file.fileName.endsWith('.css')).source
  script = output.find(file => file.type === 'chunk' && file.isEntry).code
}, 30000)

// Use installed Chrome and compile the application's Tailwind styles for this fixture.
test.skipIf(!env.CHROME_BIN)('Chrome measures equal header heights and body offsets for both variants', () => {
  vi.stubGlobal('React', React)
  const post = getFeedPosts().find(item => item.request)
  const cards = ['feed', 'list'].map(variant => renderToStaticMarkup(React.createElement(MemoryRouter, null,
    React.createElement(OpportunityCard, { variant, post, engagement: post.engagement, onDismiss: vi.fn() })))).join('')
  const controls = renderToStaticMarkup(React.createElement('aside', { id: 'control-fixture' },
    React.createElement(OpportunityTitle, { title: 'Mathematics tutoring with extensive exam preparation and weekly progress reviews · Grade 12' }),
    React.createElement(Chip, { size: 'sm' }, 'Math'),
    React.createElement(TextField, { id: 'filter-input', size: 'filter', label: 'Max' })))
  const directory = mkdtempSync(join(tmpdir(), 'tutornet-header-layout-'))
  try {
    const fixturePath = join(directory, 'cards.html')
    writeFileSync(fixturePath, '<!doctype html><html><head><meta charset="utf-8"><style>' + css + '</style></head><body><main>' + cards + '</main>' + controls + '<pre id="measurements"></pre><script>' + `
      const results = [];
      for (const width of [320, 480, 640]) {
        document.querySelector('main').style.width = width + 'px';
        const cards = [...document.querySelectorAll('article')].map(card => {
          const header = card.querySelector('[data-post-header]');
          const avatar = header.firstElementChild.getBoundingClientRect();
          const right = header.querySelector('[data-post-header-actions]').getBoundingClientRect();
          return {
            headerHeight: header.getBoundingClientRect().height,
            bodyOffset: card.querySelector('[data-opportunity-body]').getBoundingClientRect().top - card.getBoundingClientRect().top,
            avatarOffset: avatar.top - card.getBoundingClientRect().top,
            avatarHeight: avatar.height,
            rightHeight: right.height,
            rightCenter: right.top + right.height / 2 - avatar.top,
          };
        });
        const controls = document.querySelector('#control-fixture');
        controls.style.width = '200px';
        const title = controls.querySelector('[data-opportunity-title]').getBoundingClientRect();
        const grade = controls.querySelector('[data-opportunity-grade]');
        const gradeRect = grade.getBoundingClientRect();
        const chip = controls.querySelector('button');
        results.push({ width, cards, controls: {
          gradeRight: gradeRect.right, titleRight: title.right,
          gradeWidth: grade.clientWidth, fullGradeWidth: grade.scrollWidth,
          chipHeight: chip.getBoundingClientRect().height,
          chipFontSize: getComputedStyle(chip).fontSize,
          inputHeight: controls.querySelector('input').getBoundingClientRect().height,
          subLabelFontSize: getComputedStyle(controls.querySelector('label')).fontSize,
        } });
      }
      document.getElementById('measurements').textContent = JSON.stringify(results);
    ` + '</script></body></html>')
    const output = execFileSync(env.CHROME_BIN, [
      '--headless', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
      '--disable-background-networking', '--disable-extensions',
      '--user-data-dir=' + join(directory, 'chrome-profile'), '--dump-dom', pathToFileURL(fixturePath).href,
    ], { encoding: 'utf8', timeout: 20000, stdio: ['ignore', 'pipe', 'pipe'] })
    const measurements = JSON.parse(output.match(/<pre id="measurements">([^<]+)<\/pre>/)[1])
    expect(measurements).toHaveLength(3)
    for (const { cards: [feed, list], controls } of measurements) {
      expect(controls.gradeRight).toBeLessThanOrEqual(controls.titleRight)
      expect(controls.gradeWidth).toBe(controls.fullGradeWidth)
      expect(controls.chipHeight).toBe(32)
      expect(controls.chipFontSize).toBe('14px')
      expect(controls.inputHeight).toBe(40)
      expect(controls.subLabelFontSize).toBe('13px')
      expect(feed.headerHeight).toBeGreaterThan(0)
      expect(feed.bodyOffset).toBeGreaterThan(0)
      expect(feed).toEqual(list)
      expect(list.rightHeight).toBe(list.avatarHeight)
      expect(list.rightCenter).toBe(list.avatarHeight / 2)
    }
  } finally {
    rmSync(directory, { recursive: true, force: true })
  }
}, 30000)

test.skipIf(!env.CHROME_BIN)('Chrome checks Find Requests toolbar alignment and filter fade scroll states', () => {
  const directory = mkdtempSync(join(tmpdir(), 'tutornet-sticky-toolbar-'))
  try {
    const fixturePath = join(directory, 'toolbar.html')
    writeFileSync(fixturePath, `<!doctype html><html><head><meta charset="utf-8"><style>${css}</style></head>
      <body class="bg-stone-100" style="--home-header-height:4rem;--home-column-gap:1rem">
        <header id="header" style="position:sticky;top:0;height:var(--home-header-height)"></header>
        <main id="center" style="width:24rem;margin:8rem auto 0">
          <div id="toolbar" style="position:sticky;top:var(--home-header-height);padding-top:var(--home-column-gap);background:#f5f5f4">Toolbar</div>
          <div style="min-height:100vh">Results</div>
        </main>
        <div id="fade-host" style="--scroll-fade-background:white;width:16rem;height:6rem"></div>
        <pre id="measurements"></pre>
        <script>window.addEventListener('error', event => {
          document.querySelector('#measurements').textContent = JSON.stringify({ error: event.error?.stack ?? event.message });
        });</script><script>${script.replaceAll('</script', '<\\/script')}</script>
      </body></html>`)
    const output = execFileSync(env.CHROME_BIN, [
      '--headless', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
      '--disable-background-networking', '--disable-extensions', '--virtual-time-budget=5000',
      '--user-data-dir=' + join(directory, 'chrome-profile'), '--dump-dom', pathToFileURL(fixturePath).href,
    ], { encoding: 'utf8', timeout: 20000, stdio: ['ignore', 'pipe', 'pipe'] })
    const match = output.match(/<pre id="measurements">([^<]+)<\/pre>/)
    expect(match, 'Chrome did not produce toolbar measurements').not.toBeNull()
    const measurements = JSON.parse(match[1])
    expect(measurements.error).toBeUndefined()
    expect(measurements.first.toolbarTop).toBe(measurements.first.headerBottom)
    expect(measurements.first.toolbarWidth).toBe(measurements.first.centerWidth)
    expect(measurements.first.bottomFade).toBe(true)
    expect(measurements.atEndBottomFade).toBe(false)
  } finally {
    rmSync(directory, { recursive: true, force: true })
  }
}, 30000)
