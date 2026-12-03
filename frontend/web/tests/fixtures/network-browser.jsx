import { createRoot } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { MyNetworkPage } from '@/pages/my-network'
import { resetNetwork, getNetwork } from '@/entities/user/model/networkStore'
import '@/app/index.css'

const pause = () => new Promise(resolve => setTimeout(resolve, 240))
const assert = (condition, message) => { if (!condition) throw new Error(message) }
async function run() {
  const checks = []
  for (const width of [1440, 1280, 768, 390]) {
    resetNetwork()
    const frame = document.createElement('iframe')
    frame.style.cssText = `width:${width}px;height:1000px;border:0`
    document.body.append(frame)
    const doc = frame.contentDocument
    doc.open()
    doc.write(`<html><head><style>${document.querySelector('style').textContent}</style></head><body><div id="app"></div></body></html>`)
    doc.close()
    const root = createRoot(doc.getElementById('app'))
    root.render(<MemoryRouter initialEntries={['/network']}><MyNetworkPage /></MemoryRouter>)
    await pause()
    const button = label => doc.querySelector(`button[aria-label="${label}"]`)
    assert(doc.documentElement.scrollWidth <= width, `Overflow at ${width}`)
    assert(button('My Network').getAttribute('aria-current') === 'page', 'Route active')
    const view = frame.contentWindow
    // Finish compositor animations before measuring touch targets in headless iframes.
    for (const animation of doc.getAnimations()) animation.finish()
    const grid = doc.querySelector('.network-recommendation-grid')
    const cards = [...grid.children]
    const group = grid.closest('.network-recommendations')
    const groupStyle = view.getComputedStyle(group)
    const contentWidth = group.clientWidth - parseFloat(groupStyle.paddingLeft) - parseFloat(groupStyle.paddingRight)
    const columns = view.getComputedStyle(grid).gridTemplateColumns.split(' ').length
    assert(columns === (contentWidth >= 480 ? 2 : 1), `Container-based columns at ${width}`)
    const first = cards[0].getBoundingClientRect()
    const second = cards[1].getBoundingClientRect()
    assert(columns === 2 ? Math.abs(first.top - second.top) < 1 : second.top >= first.bottom, `Card arrangement at ${width}`)
    if (columns === 2) {
      assert(Math.abs(first.height - second.height) < 1, `Balanced card height at ${width}`)
      const follows = cards.map(card => card.querySelector('.network-recommendation-follow').getBoundingClientRect())
      assert(Math.abs(follows[0].top - follows[1].top) < 1, `Aligned Follow buttons at ${width}`)
    }
    const overlap = (a, b) => a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top
    for (const card of doc.querySelectorAll('.network-recommendation')) {
      const dismiss = card.querySelector('.network-dismiss')
      const follow = card.querySelector('.network-recommendation-follow button')
      const details = card.querySelector('.network-recommendation-details')
      assert(dismiss.getBoundingClientRect().width >= 44 && dismiss.getBoundingClientRect().height >= 44, `Dismiss touch target at ${width}`)
      assert(!overlap(dismiss.getBoundingClientRect(), details.getBoundingClientRect()), `Dismiss overlaps details at ${width}`)
      assert(follow.getBoundingClientRect().height >= 44, `Follow touch target at ${width}`)
      follow.focus()
      assert(doc.activeElement === follow, `Follow focus at ${width}`)
      assert(parseFloat(view.getComputedStyle(follow).outlineWidth) >= 2, `Visible focus at ${width}`)
      if (columns === 1) {
        const avatar = card.querySelector('.network-recommendation-avatar').getBoundingClientRect()
        assert(details.getBoundingClientRect().left >= avatar.right, `Compact horizontal card at ${width}`)
      }
    }
    for (const row of doc.querySelectorAll('.network-invitation')) {
      const [ignore, accept] = row.querySelectorAll('button')
      assert(!overlap(ignore.getBoundingClientRect(), accept.getBoundingClientRect()), `Invitation actions overlap at ${width}`)
      assert(accept.getBoundingClientRect().height >= 44, `Accept touch target at ${width}`)
      const bounds = row.getBoundingClientRect()
      const avatar = row.firstElementChild.getBoundingClientRect()
      const actions = row.querySelector('.network-invitation-actions').getBoundingClientRect()
      assert(actions.right <= bounds.right + 1 && actions.left >= bounds.left, `Invitation controls fit ${width}`)
      if (width >= 1024) assert(Math.abs(actions.top + actions.height / 2 - avatar.top - avatar.height / 2) < 1, `Desktop invitation in one row ${width}`)
    }
    for (const side of doc.querySelectorAll('[data-layout-slot]')) {
      assert(view.getComputedStyle(side).position === (width >= 1024 || width >= 768 && side.dataset.layoutSlot === 'left' ? 'sticky' : 'relative'), `Sidebar positioning at ${width}`)
    }
    view.scrollTo(0, doc.documentElement.scrollHeight)
    await pause()
    assert(doc.querySelector('footer').getBoundingClientRect().bottom <= view.innerHeight + 1, `Sidebar footer reachable at ${width}`)
    view.scrollTo(0, 0)
    assert(doc.body.textContent.includes('You have 8 connections. Stay connected with your learning community.'), `Natural connection state at ${width}`)

    const seeAll = [...doc.querySelectorAll('button')].find(item => item.textContent === 'See all')
    seeAll.click()
    await pause()
    assert(button('Accept invitation from Minh Nguyen'), 'See all expands')
    button('Accept invitation from Mai Tran').click()
    button('Accept invitation from Mai Tran')?.click()
    await pause()
    assert(getNetwork().connectionIds.length === 1, 'Accept is idempotent')
    assert(doc.querySelector('.network-page:last-child').textContent.includes('Mai Tran'), 'Accepted profile in connections')
    assert(!doc.body.textContent.includes('mock data') && !doc.body.textContent.includes('profiles available'), 'No developer text')
    button('Ignore invitation from Lan Pham').click()
    await pause()
    assert(getNetwork().connectionIds.length === 1, 'Ignore keeps count')
    button('Follow Ba Khang Huynh').click()
    await pause()
    assert(button('Unfollow Ba Khang Huynh').getAttribute('aria-pressed') === 'true', 'Follow toggles')
    assert(getNetwork().connectionIds.length === 1, 'Follow keeps connections count')
    button('Dismiss recommendation for Ba Khang Huynh').click()
    await pause()
    assert(!button('Unfollow Ba Khang Huynh'), 'Dismiss hides user')
    assert(getNetwork().followedIds.includes('p-1'), 'Dismiss preserves Follow state')
    button('Ignore invitation from Minh Nguyen').click()
    await pause()
    assert(doc.body.textContent.includes('No pending invitations'), 'Empty invitations')
    assert(doc.documentElement.scrollWidth <= width, `Overflow after interactions at ${width}`)
    checks.push(width)
    root.unmount()
    frame.remove()
  }
  return checks
}
run().then(checks => {
  const result = document.createElement('pre'); result.id = 'browser-results'; result.textContent = JSON.stringify({ success: true, checks }); document.body.append(result)
}).catch(error => {
  const result = document.createElement('pre'); result.id = 'browser-results'; result.textContent = JSON.stringify({ success: false, error: error.message }); document.body.append(result)
})
