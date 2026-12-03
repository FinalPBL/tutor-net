// Browser smoke for the PR #93 social integration on the local social stack
// (~/.tutornet-local/social-stack.sh). Uses two existing smoke accounts and removes every post it
// creates (its comments and likes go with it). Never touches personal accounts.
//   node e2e/selenium/smoke/social-pr93-smoke.mjs <wave> <account A email> <account B email> <image.png>
//   wave: content (SOCIAL-01..03) | feed (SOCIAL-06, Feed up) | fallback (Feed stopped) | graph (SOCIAL-04/05)
//         | comms (SOCIAL-07, Notification up) | comms-down (Notification stopped)
//   graph: the 4th argument is a third account C (A follows C, C follows B → B is suggested to A);
//   every follow the run makes is undone at the end.
// A should have no published profile and B a published one, so both author cases are seen.
import { Builder, By } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { E2E_PASSWORD } from '../config.js'

const BASE = 'http://localhost:5173'
const [WAVE, A, B, IMAGE] = process.argv.slice(2)
if (!WAVE || !A || !B || !IMAGE) throw new Error('usage: social-pr93-smoke.mjs <content|feed|fallback|graph|comms|comms-down> <A email> <B email> <image.png>')
const RUN = Date.now().toString(36)
const log = (step, value = '') => console.log(`✓ ${step}${value ? ` — ${value}` : ''}`)
const assert = (value, message) => { if (!value) throw new Error(message) }

const driver = await new Builder().forBrowser('chrome')
  .setChromeOptions(new chrome.Options().addArguments('--headless=new', '--window-size=1366,1000', `--user-data-dir=${join(mkdtempSync(join(tmpdir(), 'social-smoke-')), 'profile')}`)).build()
const path = async () => new URL(await driver.getCurrentUrl()).pathname
const find = (xpath, timeout = 20000) => driver.wait(async () => (await driver.findElements(By.xpath(xpath)))[0], timeout, xpath)
const click = async xpath => { const el = await find(xpath); await driver.executeScript('arguments[0].scrollIntoView({ block: "center" })', el); await el.click() }
const api = (url, init = {}) => driver.executeAsyncScript(`const done = arguments[arguments.length - 1];
  fetch(arguments[0], { ...arguments[1], headers: { 'content-type': 'application/json', authorization: 'Bearer ' + localStorage.getItem('access_token') } })
    .then(async r => done({ status: r.status, body: r.headers.get('content-type')?.includes('json') ? await r.json() : null }), e => done({ status: 0, error: String(e) }))`, url, init)
const me = () => driver.executeScript('return JSON.parse(atob(localStorage.getItem("access_token").split(".")[1].replace(/-/g,"+").replace(/_/g,"/"))).sub')
async function signIn(email) {
  await driver.get(`${BASE}/login`)
  await driver.executeScript('localStorage.clear(); sessionStorage.clear()')
  await driver.get(`${BASE}/login`)
  await driver.findElement(By.id('identifier')).sendKeys(email)
  await driver.findElement(By.css('input[type="password"]')).sendKeys(E2E_PASSWORD)
  await driver.findElement(By.css('button[type="submit"]')).click()
  await driver.wait(async () => (await path()) !== '/login', 30000, `signed in as ${email}`)
  await driver.get(`${BASE}/`)
}
const card = text => `//article[.//*[contains(normalize-space(.), "${text}")]][.//*[@data-social-post-id]]`
async function compose(text, image) {
  await click('//button[contains(., "Share what you")]')
  await (await find('//textarea[@id="post-content"]')).sendKeys(text)
  if (image) await driver.findElement(By.css('input[aria-label="Choose a photo"]')).sendKeys(image)
  await click('//button[normalize-space(.)="Post"]')
  await find(card(text), 30000)
}
const postIdOf = async text => (await find(`${card(text)}//*[@data-social-post-id]`)).getAttribute('data-social-post-id')

const created = []
const follows = [] // { by, target } made by this run, undone at the end
try {
  if (WAVE === 'content') {
    // ---- A: text post and image post (SOCIAL-01), own name and link (SOCIAL-02).
    await signIn(A)
    const aId = await me()
    const aName = (await api('/api/v1/profiles/me')).body?.fullName ?? null
    const textPost = `SOCIAL smoke ${RUN} text`
    const imagePost = `SOCIAL smoke ${RUN} image`
    await compose(textPost)
    created.push({ id: await postIdOf(textPost), by: A })
    await compose(imagePost, IMAGE)
    created.push({ id: await postIdOf(imagePost), by: A })
    await driver.wait(async () => driver.executeScript(`return [...document.querySelectorAll('[data-social-post-id="${created[1].id}"] img[alt="Post image"]')].some(img => img.complete && img.naturalWidth > 0)`), 20000, 'image shown')
    const ownLink = await find(`${card(textPost)}//*[@data-post-header]//a[@href="/me"][normalize-space(.)!=""]`)
    assert(!aName || (await ownLink.getText()).includes(aName), `own post header should show "${aName}", got "${await ownLink.getText()}"`)
    log('SOCIAL-01 text and image posts published; image loads from its signed URL', created.map(c => c.id).join(', '))
    log('SOCIAL-02 own posts show the own Profile name and link to My Profile', aName ?? '(no name)')

    // ---- B: sees A's post; A has no published profile → neutral label, no link.
    await signIn(B)
    const bId = await me()
    const bCard = (await api(`/api/v1/profiles/${bId}/summary`)).body
    await find(card(textPost))
    const header = await (await find(`${card(textPost)}//*[@data-post-header]`)).getText()
    const links = await driver.findElements(By.xpath(`${card(textPost)}//*[@data-post-header]//a`))
    const aSummary = await api(`/api/v1/profiles/${aId}/summary`)
    if (aSummary.status === 404) {
      assert(header.includes('TutorNET member') && links.length === 0, `unpublished author must be neutral without link: ${header}`)
      log('SOCIAL-02 an author the directory does not return is "TutorNET member" without a link')
    } else log('SOCIAL-02 author A is published', aSummary.body?.fullName)
    const time = await find(`${card(textPost)}//*[@data-post-header]//time`)
    assert(await time.getAttribute('datetime'), 'post time')
    log('SOCIAL-02 exact publication time on the post', await time.getAttribute('datetime'))

    // ---- B comments in the UI, then 11 more through the API (pagination, SOCIAL-03).
    await click(`${card(textPost)}//button[.//*[normalize-space(.)="Comment"] or normalize-space(.)="Comment"][not(@type="submit")]`)
    await (await find(`${card(textPost)}//textarea`)).sendKeys(`First comment ${RUN}`)
    await click(`${card(textPost)}//button[@type="submit"][normalize-space(.)="Comment"]`)
    await find(`${card(textPost)}//li[@data-comment-id][contains(., "First comment ${RUN}")]`)
    for (let n = 1; n <= 11; n++) assert((await api(`/api/v1/posts/${created[0].id}/comments`, { method: 'POST', body: JSON.stringify({ content: `Comment ${n} ${RUN}` }) })).status < 300, 'comment via API')
    log('SOCIAL-03 B commented from the UI (+11 through the API for paging)')

    // ---- A: paging, author link of B, comment like/unlike persisted, no Delete on others' comments.
    await signIn(A)
    await click(`${card(textPost)}//button[.//*[normalize-space(.)="Comment"] or normalize-space(.)="Comment"][not(@type="submit")]`)
    await find(`${card(textPost)}//li[@data-comment-id]`)
    const firstPage = (await driver.findElements(By.xpath(`${card(textPost)}//li[@data-comment-id]`))).length
    assert(firstPage === 10, `first page should show 10 comments, saw ${firstPage}`)
    await click(`${card(textPost)}//button[starts-with(normalize-space(.), "View earlier comments")]`)
    await driver.wait(async () => (await driver.findElements(By.xpath(`${card(textPost)}//li[@data-comment-id]`))).length === 12, 15000, '12 comments')
    const order = await driver.executeScript(`return [...document.querySelectorAll('[data-social-post-id="${created[0].id}"] li[data-comment-id] p')].map(p => p.textContent)`)
    assert(order[0].includes('First comment') && order[11].includes('Comment 11'), `oldest first, newest last: ${order[0]} … ${order[11]}`)
    log('SOCIAL-03 10 comments per page, "View earlier comments" loads the rest, oldest → newest')
    const comment = `${card(textPost)}//li[@data-comment-id][contains(., "First comment ${RUN}")]`
    if (bCard?.fullName) {
      const href = await (await find(`${comment}//a`)).getAttribute('href')
      assert(href.endsWith(`/tutors/${bId}`) || href.endsWith(`/learners/${bId}`), `commenter link ${href}`)
      log('SOCIAL-02 a published commenter links to the public profile (ProfileLink route)', new URL(href).pathname)
    }
    assert((await driver.findElements(By.xpath(`${comment}//button[normalize-space(.)="Delete"]`))).length === 0, 'no Delete on another user\'s comment')
    await click(`${comment}//button[contains(@aria-label, "Like comment")]`)
    await find(`${comment}//button[@aria-pressed="true"]`)
    await driver.navigate().refresh()
    await click(`${card(textPost)}//button[.//*[normalize-space(.)="Comment"] or normalize-space(.)="Comment"][not(@type="submit")]`)
    await click(`${card(textPost)}//button[starts-with(normalize-space(.), "View earlier comments")]`)
    await find(`${comment}//button[@aria-pressed="true"]`)
    assert((await (await find(comment)).getText()).includes('1 like'), 'like count 1')
    await click(`${comment}//button[contains(@aria-label, "Like comment")]`)
    await find(`${comment}//button[@aria-pressed="false"]`)
    log('SOCIAL-03 comment like persists after reload; unlike restores it; no Delete on others\' comments')

    // ---- Post like/unlike (SOCIAL-01).
    const likeBtn = `${card(imagePost)}//button[@aria-pressed][.//*[contains(., "Like")] or contains(., "Like")]`
    await click(likeBtn)
    await driver.wait(async () => (await (await find(likeBtn)).getAttribute('aria-pressed')) === 'true', 10000, 'post liked')
    await click(likeBtn)
    await driver.wait(async () => (await (await find(likeBtn)).getAttribute('aria-pressed')) === 'false', 10000, 'post unliked')
    log('SOCIAL-01 post like and unlike')

    // ---- A deletes an own comment and an own post from the UI (owner only, Backend rule).
    await (await find(`${card(textPost)}//textarea`)).sendKeys(`Own comment ${RUN}`)
    await click(`${card(textPost)}//button[@type="submit"][normalize-space(.)="Comment"]`)
    const own = `${card(textPost)}//li[@data-comment-id][contains(., "Own comment ${RUN}")]`
    await click(`${own}//button[normalize-space(.)="Delete"]`)
    await driver.wait(async () => (await driver.findElements(By.xpath(own))).length === 0, 10000, 'own comment removed')
    await click(`${card(imagePost)}//button[normalize-space(.)="Delete post"]`)
    await click('//dialog[@open]//button[normalize-space(.)="Delete post"]')
    await driver.wait(async () => (await driver.findElements(By.xpath(card(imagePost)))).length === 0, 10000, 'image post removed')
    created.splice(1, 1)
    log('SOCIAL-01 own comment and own post deleted from the UI')
  }
  if (WAVE === 'feed') {
    // ---- B (published) posts a long text with an image: shown at once (pending), then from Feed.
    await signIn(B)
    const bId = await me()
    const long = `FEED smoke ${RUN} ` + 'Lorem ipsum dolor sit amet, consectetur adipiscing elit. '.repeat(12) + `END-${RUN}`
    const short = `FEED smoke ${RUN} short`
    await compose(short)
    const pendingId = await postIdOf(short)
    created.push({ id: pendingId, by: B })
    log('SOCIAL-06 a new post shows at once, before the Feed has it', `source=${await (await find(`//*[@data-social-post-id="${pendingId}"]`)).getAttribute('data-post-source')}`)
    const longId = (await api('/api/v1/posts', { method: 'POST', body: JSON.stringify({ content: long }) })).body.id
    created.push({ id: longId, by: B })
    const inFeed = async postId => (await api('/api/v1/feed?itemType=SOCIAL_POST&limit=50')).body?.items?.some(item => item.sourceId === postId)
    await driver.wait(async () => (await inFeed(pendingId)) && (await inFeed(longId)), 30000, 'Feed projection received both posts')
    log('SOCIAL-06 Feed projection received the posts through Kafka')
    await driver.navigate().refresh()
    const longCard = `//*[@data-social-post-id="${longId}"]`
    await find(longCard)
    assert((await (await find(longCard)).getAttribute('data-post-source')) === 'feed', 'long post comes from Feed')
    // Long text is collapsed behind "more"; expanded, it must end with the marker the Feed preview cut off.
    await driver.wait(async () => {
      const more = await driver.findElements(By.xpath(`${longCard}//button[normalize-space(.)="more"]`))
      if (more[0]) await more[0].click()
      if ((await (await find(longCard)).getText()).includes(`END-${RUN}`)) return true
      const less = await driver.findElements(By.xpath(`${longCard}//button[normalize-space(.)="less"]`))
      if (less[0]) await less[0].click()
      return false
    }, 15000, 'full text from Social Content')
    log('SOCIAL-06 a Feed entry shows the full text (Feed keeps 500 characters), read from the post itself')

    // ---- A: the author is named through the directory; Follow without Social Graph rolls back.
    await signIn(A)
    await find(longCard)
    const header = await (await find(`${longCard}//*[@data-post-header]`)).getText()
    const bName = (await api(`/api/v1/profiles/${bId}/summary`)).body?.fullName
    assert(bName && header.includes(bName), `author name "${bName}" expected in "${header}"`)
    const href = await (await find(`${longCard}//*[@data-post-header]//a[normalize-space(.)!=""]`)).getAttribute('href')
    assert(new URL(href).pathname === `/tutors/${bId}`, `author link ${href}`)
    log('SOCIAL-02/06 Feed author named from the Profile directory and linked to the public profile', bName)
    const followBtn = `${longCard}//*[@data-post-header]//button[@aria-pressed][starts-with(@aria-label, "Follow")]`
    assert((await (await find(followBtn)).getAttribute('aria-pressed')) === 'false', 'not followed yet (Feed followedAuthor=false)')
    const graphUp = (await api('/api/v1/me/suggestions')).status === 200
    if (!graphUp) {
      await click(followBtn)
      await find(`${longCard}//p[@role="alert"][contains(., "follow")]`)
      assert((await (await find(followBtn)).getAttribute('aria-pressed')) === 'false', 'follow rolled back after the failure')
      log('SOCIAL-04 with the Social Graph down, Follow fails visibly and is rolled back')
      assert((await (await find('//*[contains(., "Suggestions are not available right now")]')).isDisplayed()), 'suggestions unavailable notice')
      log('SOCIAL-05 People you may know says suggestions are not available (no sample people)')
    }
    const pos = await driver.executeScript(`return [...document.querySelectorAll('[data-social-post-id]')].map(el => el.dataset.socialPostId)`)
    log('SOCIAL-06 Home order from Feed', pos.slice(0, 4).map(x => x.slice(0, 8)).join(' > '))
  }
  if (WAVE === 'graph') {
    const C = IMAGE
    await signIn(B); const bId = await me()
    await signIn(C); const cId = await me()
    await signIn(A); const aId = await me()
    const bName = (await api(`/api/v1/profiles/${bId}/summary`)).body?.fullName
    assert(bName, 'B must have a published profile to be suggested')
    // A follows C; C follows B → B is two follows away from A.
    assert((await api(`/api/v1/me/following/${cId}`, { method: 'PUT' })).status < 300, 'A follows C'); follows.push({ by: A, target: cId })
    await signIn(C)
    assert((await api(`/api/v1/me/following/${bId}`, { method: 'PUT' })).status < 300, 'C follows B'); follows.push({ by: C, target: bId })
    await signIn(A)
    await driver.wait(async () => (await api('/api/v1/me/suggestions')).body?.some?.(person => person.userId === bId), 30000, 'B suggested to A (Neo4j projection)')
    log('SOCIAL-05 two-step follow projected: B suggested to A by the Social Graph')

    // Home: B in People you may know (real name, profile link, mutual follows) with Follow.
    await driver.navigate().refresh()
    const suggested = `//li[@data-suggested-user="${bId}"]`
    const text = await (await find(suggested)).getText()
    assert(text.includes(bName) && /1 mutual follow/.test(text), `suggestion card: ${text}`)
    const sHref = await (await find(`${suggested}//a[normalize-space(.)!=""]`)).getAttribute('href')
    assert(new URL(sHref).pathname === `/tutors/${bId}`, `suggestion link ${sHref}`)
    log('SOCIAL-05 People you may know on Home: name, role, mutual follows and profile link', bName)

    // Follow from the suggestion: B's posts in the feed follow at once, nothing moves.
    const bPost = `//*[@data-social-post-id][.//*[@data-post-header][contains(., "${bName}")]]`
    await find(bPost)
    const order = () => driver.executeScript(`return [...document.querySelectorAll('[data-social-post-id]')].map(el => el.dataset.socialPostId)`)
    const before = await order()
    await click(`${suggested}//button[starts-with(@aria-label, "Follow")]`)
    follows.push({ by: A, target: bId })
    await driver.wait(async () => (await (await find(`${suggested}//button[starts-with(@aria-label, "Follow")]`)).getAttribute('aria-pressed')) === 'true', 10000, 'suggestion shows Following')
    await driver.wait(async () => (await (await find(`${bPost}//*[@data-post-header]//button[starts-with(@aria-label, "Follow")]`)).getAttribute('aria-pressed')) === 'true', 10000, 'B post shows Following')
    assert(JSON.stringify(await order()) === JSON.stringify(before), 'posts must not move when following')
    log('SOCIAL-04 Follow from a suggestion: Following on the card and on B\'s posts at once, no post moved')

    // After a reload the Feed says A follows B, and ranks B's posts first.
    await driver.wait(async () => (await api('/api/v1/feed?itemType=SOCIAL_POST&limit=10')).body?.items?.some(item => item.authorUserId === bId && item.followedAuthor), 30000, 'Feed followedAuthor')
    await driver.navigate().refresh()
    await driver.wait(async () => (await (await find(`${bPost}//*[@data-post-header]//button[starts-with(@aria-label, "Follow")]`)).getAttribute('aria-pressed')) === 'true', 15000, 'Following after reload')
    const first = await driver.executeScript(`return document.querySelector('[data-social-post-id] [data-post-header]')?.textContent`)
    assert(first.includes(bName), `followed author ranked first, got "${first}"`)
    log('SOCIAL-06 after reload the Feed ranks the followed author first and the state persists')

    // Unfollow from the post; persists after reload.
    await click(`${bPost}//*[@data-post-header]//button[starts-with(@aria-label, "Follow")]`)
    await driver.wait(async () => (await (await find(`${bPost}//*[@data-post-header]//button[starts-with(@aria-label, "Follow")]`)).getAttribute('aria-pressed')) === 'false', 10000, 'unfollowed')
    follows.splice(follows.findIndex(f => f.by === A && f.target === bId), 1)
    await driver.wait(async () => (await api('/api/v1/feed?itemType=SOCIAL_POST&limit=10')).body?.items?.filter(item => item.authorUserId === bId).every(item => !item.followedAuthor), 30000, 'Feed unfollowed')
    await driver.navigate().refresh()
    assert((await (await find(`${bPost}//*[@data-post-header]//button[starts-with(@aria-label, "Follow")]`)).getAttribute('aria-pressed')) === 'false', 'unfollow persisted')
    log('SOCIAL-04 Unfollow from the post persists after reload')

    // My Network: the same suggestions, follow lists still not available (no API).
    await driver.get(`${BASE}/network`)
    await find('//h2[normalize-space(.)="People you may know"]')
    await find('//*[contains(., "Following, followers and connections")]')
    log('SOCIAL-05 My Network: suggestions section; following/followers/connections say not available')
    void aId
  }
  if (WAVE === 'comms') {
    // SOCIAL-07 on the comms runtime: the inbox and the unread badge come from the Notification
    // service. Read-only: nothing is marked as read (the API cannot undo it).
    await signIn(A)
    const unread = (await api('/api/v1/notifications/unread-count')).body?.count ?? 0
    await driver.get(`${BASE}/notifications`)
    const listed = (await api('/api/v1/notifications?page=0&size=20')).body?.length ?? 0
    if (listed) {
      await find('//ul[@aria-label="Notification list"]/li[@data-notification-id]')
      const shown = (await driver.findElements(By.css('li[data-notification-id]'))).length
      assert(shown === Math.min(listed, 20), `notifications shown ${shown}, API ${listed}`)
    } else await find('//*[contains(., "No notifications yet")]')
    log('SOCIAL-07 Notifications page lists the Notification service answer', `${listed} item(s), ${unread} unread`)
    const badge = await driver.executeScript(`return [...document.querySelectorAll('header .sr-only')].map(e => e.textContent).find(t => /unread notifications/.test(t)) ?? ''`)
    assert(unread ? badge.startsWith(`${unread} unread notifications`) : !badge, `navbar badge "${badge}" for ${unread} unread`)
    log('SOCIAL-07 navbar unread badge from /notifications/unread-count', badge || 'none (0 unread)')
    // Messaging is not routed by the local edge (no Web UI uses it while BE-033 blocks chat).
  }
  if (WAVE === 'comms-down') {
    await signIn(A)
    await driver.get(`${BASE}/notifications`)
    await find('//*[contains(., "Notifications are not available right now")]', 30000)
    const badge = await driver.executeScript(`return [...document.querySelectorAll('header .sr-only')].map(e => e.textContent).find(t => /unread notifications/.test(t)) ?? ''`)
    assert(!badge, 'no badge while the service is down')
    log('SOCIAL-07 Notification service down: the page says so, no badge, nothing invented')
  }
  if (WAVE === 'fallback') {
    // Feed stopped beforehand: Home says so and shows the newest Social Content posts.
    await signIn(A)
    await find('//p[@role="status"][contains(., "Ranking is not available right now")]')
    await find('//*[@data-social-post-id]')
    const sources = await driver.executeScript(`return [...new Set([...document.querySelectorAll('[data-post-source]')].map(el => el.dataset.postSource))]`)
    assert(sources.length === 1 && sources[0] === 'social-content', `fallback source ${sources}`)
    log('SOCIAL-06 Feed down: Home shows the newest Social Content posts and says ranking is unavailable')
  }
  console.log(`\nsocial-pr93 ${WAVE} smoke: PASS`)
} catch (error) {
  console.error(`\nsocial-pr93 ${WAVE} smoke: FAIL — ${error.message}`)
  process.exitCode = 1
} finally {
  // Remove what this run created (as A, the author). Deleting a post removes its comments and likes.
  try {
    for (const by of [...new Set(follows.map(f => f.by))]) {
      await signIn(by)
      for (const { target } of follows.filter(f => f.by === by)) { const r = await api(`/api/v1/me/following/${target}`, { method: 'DELETE' }); console.log(`  cleanup follow → ${target}: ${r.status}`) }
    }
    for (const author of [...new Set(created.map(c => c.by))]) {
      await signIn(author)
      for (const { id } of created.filter(c => c.by === author)) { const r = await api(`/api/v1/posts/${id}`, { method: 'DELETE' }); console.log(`  cleanup post ${id}: ${r.status}`) }
    }
  } finally { await driver.quit() }
}
