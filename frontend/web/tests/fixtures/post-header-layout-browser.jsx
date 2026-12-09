import { createRoot } from 'react-dom/client'
import { ScrollFade } from '@/shared/ui/molecules/ScrollFade'
import '@/app/index.css'

const host = document.querySelector('#fade-host')
createRoot(host).render(<ScrollFade testId="filter-sections-scroll" className="h-24" scrollClassName="h-full">
  <div style={{ height: '20rem' }}>Filter content</div>
</ScrollFade>)

async function renderMeasurements() {
  const nextFrame = () => new Promise(resolve => setTimeout(resolve, 25))
  const hasBottomFade = () => Boolean(host.querySelector('[data-scroll-fade="bottom"]'))
  for (let attempt = 0; attempt < 40 && !hasBottomFade(); attempt += 1) await nextFrame()
  const scroller = host.querySelector('[data-testid="filter-sections-scroll"]')
  const header = document.querySelector('#header').getBoundingClientRect()
  const center = document.querySelector('#center').getBoundingClientRect()
  window.scrollTo(0, 180)
  const toolbar = document.querySelector('#toolbar').getBoundingClientRect()
  const first = {
    headerBottom: header.bottom,
    toolbarTop: toolbar.top,
    centerWidth: center.width,
    toolbarWidth: toolbar.width,
    bottomFade: hasBottomFade(),
  }
  scroller.scrollTop = scroller.scrollHeight
  scroller.dispatchEvent(new Event('scroll'))
  for (let attempt = 0; attempt < 40 && hasBottomFade(); attempt += 1) await nextFrame()
  document.querySelector('#measurements').textContent = JSON.stringify({ first, atEndBottomFade: hasBottomFade() })
}

renderMeasurements()
