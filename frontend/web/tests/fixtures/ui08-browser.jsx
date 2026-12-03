/* eslint-disable react-refresh/only-export-components */
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { createRoot } from 'react-dom/client'
import { Card, PostActionBar, PillButton, FeatureUnavailable } from '@/shared/ui'
import { NotificationItem } from '@/pages/notifications/ui/NotificationItem'
import { ConversationItem } from '@/pages/messaging/ui/ConversationItem'
import { MessageBubble } from '@/pages/messaging/ui/MessageBubble'
import { COMPOSER_TOKENS } from '@/widgets/home-feed/ui/composerTokens'
import '@/app/index.css'
import '@/pages/messaging/ui/messaging.css'
import '@/pages/notifications/ui/notifications.css'

// Pure presentation/DOM checks; no API adapters, session fixtures, or service connections.
const pause = () => new Promise(resolve => setTimeout(resolve, 40))
const assert = (value, message) => { if (!value) throw new Error(message) }
let liked = 0, saved = 0, commented = 0, shared = 0, retried = 0, opened = 0
const photo = 'data:image/svg+xml,' + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" width="1200" height="600"><rect width="1200" height="600" fill="#e7e5e4" /></svg>')
function Social({ busy = false }) {
  return <Card padding="flush"><div className="mx-4"><img data-photo src={photo} alt="Image sizing test" className={COMPOSER_TOKENS.postPhoto} /><PostActionBar postId="presentation-check" liked={false} likeCount={0} commentCount={0} likeBusy={busy} saved={false} onToggleLike={() => liked++} onToggleSaved={() => saved++} onComment={() => commented++} onSend={async () => { shared++; return { status: 'copied' } }} /></div></Card>
}
const person = { name: 'Long Name '.repeat(20), avatar: {} }
function Chat({ active = true }) {
  const unavailable = <FeatureUnavailable compact showBadge={false} title="Messaging unavailable">Try again later.</FeatureUnavailable>
  return <div className="messaging-shell"><header className="h-16 shrink-0">Messaging</header><main className={`messaging-workspace ${active ? 'has-active' : ''}`}>
    <section className="messaging-list"><div className="messaging-list-heading"><h1>Messaging</h1></div><div className="messaging-search"><input type="search" aria-label="Search conversations" placeholder="Search conversations" /></div><div className="messaging-list-scroll">{active ? <ul><ConversationItem conversation={{ id: 'conversation', peerUserId: 'person' }} person={person} name={person.name} preview="Contract text" at={1796342400000} selected onSelect={() => {}} /></ul> : <div className="messaging-mobile-state">{unavailable}</div>}</div></section>
    {active ? <section className="messaging-chat"><header className="messaging-chat-header"><button className="messaging-back">Back</button><h2 className="min-w-0 flex-1">{person.name}</h2></header><div className="messaging-history"><ol className="messaging-messages">
      <MessageBubble message={{ id: 'incoming', text: 'Message'.repeat(300), sentAt: 1796342400000 }} outgoing={false} />
      <MessageBubble message={{ id: 'pending', text: 'Pending message', pending: true }} outgoing />
      <MessageBubble message={{ id: 'failed', text: 'Failed message', failed: true }} outgoing onRetry={() => retried++} />
    </ol></div><form className="messaging-composer"><div><label htmlFor="draft">Message</label><textarea id="draft" placeholder="Write a message…" /></div><PillButton type="button" variant="solid" aria-label="Send message">Send</PillButton></form></section> : <section className="messaging-idle">{unavailable}</section>}
  </main></div>
}
async function run() {
  const checks = []
  for (const width of [390, 768, 1024, 1440, 1920]) {
    const frame = document.createElement('iframe'); frame.style.cssText = `width:${width}px;height:900px;border:0;display:block`; document.body.append(frame)
    const doc = frame.contentDocument; doc.open(); doc.write('<!doctype html><html><head></head><body><div id="root"></div></body></html>'); doc.close()
    document.querySelectorAll('style').forEach(style => doc.head.append(style.cloneNode(true)))
    const root = createRoot(doc.getElementById('root'))
    root.render(<Social />); await pause()
    const image = doc.querySelector('[data-photo]').getBoundingClientRect()
    assert(image.width > 200 && image.height <= 480 && Math.abs(image.width / image.height - 2) < .01, `${width}: published photo sizing`)
    const actions = ['Like', 'Comment', 'Save', 'Share'].map(label => doc.querySelector(`[aria-label="${label}"]`))
    const buttonWidth = actions[0].getBoundingClientRect().width
    actions.forEach(button => { const box = button.getBoundingClientRect(); assert(box.left >= 0 && box.right <= width && Math.abs(box.width - buttonWidth) < 1, `${width}: social action overflow/alignment`); button.click() })
    await pause(); assert(doc.body.textContent.includes('Link copied'), `${width}: share feedback`)
    root.render(<Social busy />); await pause(); assert(doc.querySelector('[aria-label="Like"]').disabled, `${width}: busy Like stays disabled`)
    const before = opened
    root.render(<ul><NotificationItem item={{ id: 'notice', type: 'OFFER_RECEIVED', title: 'Long notice '.repeat(20), body: 'Body'.repeat(100), isRead: false, createdAt: '2026-12-04T00:00:00Z' }} onOpen={() => opened++} /></ul>); await pause()
    doc.querySelector('button').click(); assert(opened === before + 1, `${width}: mark read action`)
    assert(doc.documentElement.scrollWidth <= width + 1, `${width}: notification horizontal overflow`)
    root.render(<Chat />); await pause()
    assert(doc.documentElement.scrollWidth <= width + 1 && doc.documentElement.scrollHeight <= 901, `${width}: chat page overflow (width=${doc.documentElement.scrollWidth}, height=${doc.documentElement.scrollHeight}, shell=${doc.querySelector('.messaging-shell').getBoundingClientRect().height}, viewport=${frame.contentWindow.innerHeight}, shellTop=${doc.querySelector('.messaging-shell').getBoundingClientRect().top}, rootHeight=${doc.getElementById('root').getBoundingClientRect().height}, bodyHeight=${doc.body.getBoundingClientRect().height}, overflow=${frame.contentWindow.getComputedStyle(doc.querySelector('.messaging-shell')).overflow}, workspace=${doc.querySelector('.messaging-workspace').getBoundingClientRect().height}, history=${doc.querySelector('.messaging-history').getBoundingClientRect().height})`)
    const send = doc.querySelector('[aria-label="Send message"]').getBoundingClientRect()
    assert(send.bottom <= 900 && send.right <= width, `${width}: message composer not reachable`)
    const bubbles = doc.querySelectorAll('.messaging-bubble')
    const incoming = frame.contentWindow.getComputedStyle(bubbles[0]).backgroundColor
    const outgoing = frame.contentWindow.getComputedStyle(bubbles[1]).backgroundColor
    assert(incoming !== outgoing, `${width}: incoming/outgoing indistinguishable`)
    const previous = retried; [...doc.querySelectorAll('button')].find(button => button.textContent === 'Retry').click(); assert(retried === previous + 1, `${width}: failed message retry`)
    assert(doc.querySelector('.messaging-history').scrollHeight > doc.querySelector('.messaging-history').clientHeight, `${width}: history should scroll inside chat`)
    root.render(<Chat active={false} />); await pause()
    const notices = [...doc.querySelectorAll('h2')].filter(node => node.textContent === 'Messaging unavailable' && node.getClientRects().length)
    assert(notices.length === 1, `${width}: unavailable must be visible once`)
    checks.push(width); root.unmount(); frame.remove()
  }
  assert(liked === 5 && saved === 5 && commented === 5 && shared === 5, 'social handlers preserved')
  return checks
}
run().then(checks => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify({ success: true, checks }); document.body.append(pre) }).catch(error => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify({ success: false, error: error.message }); document.body.append(pre) })
