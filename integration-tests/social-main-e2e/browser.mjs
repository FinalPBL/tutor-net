import assert from 'node:assert/strict'
import { spawn, execFileSync } from 'node:child_process'
import { mkdtemp, readFile, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { randomUUID } from 'node:crypto'
import { setTimeout as delay } from 'node:timers/promises'

const gateway = 'http://127.0.0.1:18589'
const web = 'http://127.0.0.1:15174'
const mail = 'http://127.0.0.1:18025'
const nonce = randomUUID().slice(0, 8)
const password = 'TutorNET-test-' + randomUUID()
async function wait(label, action, ms = 60000) {
  const end = Date.now() + ms
  let lastError
  while (Date.now() < end) {
    try { const value = await action(); if (value) return value } catch (error) { lastError = error }
    await delay(550)
  }
  throw new Error('Timed out: ' + label, { cause: lastError })
}
async function request(path, { method = 'GET', body, token, origin = gateway, type = 'application/json', rateRetries = 3 } = {}) {
  const response = await fetch(origin + path, {
    method, body: body === undefined ? undefined : JSON.stringify(body),
    headers: { ...(body === undefined ? {} : { 'Content-Type': type }), ...(token ? { Authorization: 'Bearer ' + token } : {}) },
    signal: AbortSignal.timeout(35000),
  })
  const text = await response.text()
  if (!response.ok) {
    let code
    try { code = JSON.parse(text).code } catch { /* HTML error */ }
    if (code === 'RATE_LIMIT_UNAVAILABLE' && rateRetries > 0) {
      await delay(1000)
      return request(path, { method, body, token, origin, type, rateRetries: rateRetries - 1 })
    }
    throw new Error(method + ' ' + path + ' returned ' + response.status + ' ' + (code ?? ''))
  }
  return text ? JSON.parse(text) : null
}
async function register(label) {
  const email = label + '+' + nonce + '@example.test'
  const { userId } = await request('/api/v1/auth/register', { method: 'POST', body: { email, password } })
  const verification = await wait('verification email for ' + label, async () => {
    const { messages } = await request('/api/v1/messages', { origin: mail })
    const found = messages.find(message => message.To?.some(to => to.Address === email))
    if (!found) return null
    const msg = await request('/api/v1/message/' + found.ID, { origin: mail })
    return (msg.Text + ' ' + msg.HTML).match(/[#?&]token=([A-Za-z0-9_-]+)/)?.[1]
  })
  await request('/api/v1/auth/verification/confirm', { method: 'POST', body: { token: verification } })
  return { userId, email }
}
async function loginApi(account) {
  const { accessToken } = await request('/api/v1/auth/login', { method: 'POST', body: { email: account.email, password } })
  return accessToken
}
await wait('gateway and service readiness', async () => {
  const ports = [18080, 18083, 18084, 18085, 18086, 18589]
  const statuses = await Promise.all(ports.map(async port =>
    (await fetch('http://127.0.0.1:' + port + (port === 18589 ? '/actuator/health/readiness' : '/actuator/health'), { signal: AbortSignal.timeout(6000) })).ok))
  return statuses.every(Boolean)
}, 480000)
const a = await register('learner-a')
const b = await register('tutor-b')
const c = await register('learner-c')
assert.match(b.userId, /^[0-9a-f-]{36}$/i)
execFileSync('docker', ['exec', 'tutornet-social-main-identity-postgres-1', 'psql', '-v', 'ON_ERROR_STOP=1',
  '-U', 'identity_e2e', '-d', 'identity_e2e', '-c', "INSERT INTO user_roles (user_id,role_id,granted_at) SELECT '" +
  b.userId + "',id,now() FROM roles WHERE code='TUTOR' ON CONFLICT DO NOTHING"], { stdio: 'pipe' })
a.token = await loginApi(a)
b.token = await loginApi(b)
c.token = await loginApi(c)
for (const account of [a, b, c]) {
  await wait('Identity Kafka creates the Profile', () => request('/api/v1/profiles/me', { token: account.token }))
}
await request('/api/v1/profiles/me', { method: 'PATCH', type: 'application/merge-patch+json', token: b.token,
  body: { fullName: 'Tutor Before ' + nonce, bio: 'Tutor public bio ' + nonce,
    tutor: { experienceYears: 3, teachingMode: 'ONLINE' } } })
await request('/api/v1/profiles/me/educations', { method: 'POST', token: b.token,
  body: { institutionName: 'Tutor Education ' + nonce, degree: 'Bachelors', startYear: 2017, endYear: 2021 } })
const learnerName = 'Learner Browser ' + nonce
const candidateName = 'Candidate Browser ' + nonce
async function completeLearner(account, fullName) {
  await request('/api/v1/profiles/me', { method: 'PATCH', type: 'application/merge-patch+json', token: account.token,
    body: { fullName, bio: 'Private details check ' + nonce, learner: { currentGrade: '10' } } })
}
await completeLearner(a, learnerName)
console.log('Identity registration, Mailpit verification, login and Kafka Profile provisioning passed.')

const fixtures = ['iVBORw0KGgoAAAANSUhEUgAAAFAAAABQCAIAAAABc2X6AAAAk0lEQVR4nOXOMQEAMAyAMIZ/z52L9iAK8oYWiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYrwPbPt2/AZ+/FzLwAAAAAElFTkSuQmCC', 'iVBORw0KGgoAAAANSUhEUgAAAFAAAABQCAIAAAABc2X6AAAAlElEQVR4nOXOMQEAMAyAMIZ/z52L9iAK8mAokRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJ8Tqw7QPbwQGfud1FmgAAAABJRU5ErkJggg==']

async function uploadAvatar(account, fixtureIndex) {
  const data = new FormData()
  data.append('file', new Blob([Buffer.from(fixtures[fixtureIndex], 'base64')], { type: 'image/png' }), 'avatar.png')
  const response = await fetch(gateway + '/api/v1/profiles/me/avatar',
    { method: 'PUT', headers: { Authorization: 'Bearer ' + account.token }, body: data })
  assert.equal(response.status, 200)
}

async function validateGatewayFlow() {
  const name = 'Tutor API ' + nonce
  await request('/api/v1/profiles/me', { method: 'PATCH', type: 'application/merge-patch+json', token: b.token,
    body: { fullName: name } })
  async function avatar(index) {
    await uploadAvatar(b, index)
    const { url } = await request('/api/v1/profiles/' + b.userId + '/avatar', { token: a.token })
    const image = await fetch(url)
    assert.equal(image.status, 200)
    assert.equal(Buffer.from(await image.arrayBuffer()).toString('base64'), fixtures[index])
  }
  await avatar(0)
  const post = await request('/api/v1/posts', {method:'POST', token:b.token, body:{ content:'Tutor first API post ' + nonce }})
  const current = () => request('/api/v1/feed?itemType=SOCIAL_POST', { token:a.token })
  const entry = async () => (await current()).items.find(item => item.sourceId === post.id)
  await wait('first Feed card shows the Profile name and avatar path', async () => {
    const item = await entry()
    return item?.payload.authorName === name && item.payload.authorAvatarUrl === '/api/v1/profiles/' + b.userId + '/avatar'
  })
  await request('/api/v1/me/following/'+b.userId, {method:'PUT',token:a.token})
  await wait('Feed picks up follow', async () => (await entry())?.followedAuthor)
  await avatar(1)
  await request('/api/v1/me/following/'+b.userId, {method:'DELETE',token:a.token})
  await wait('Feed picks up unfollow', async () => (await entry())?.followedAuthor === false)
  console.log('PASS: Gateway API, Profile/MinIO avatar bytes, first social post, Feed enrichment, follow/unfollow.')
}

if (process.argv.includes('--api-only')) {
  await validateGatewayFlow()
  process.exit(0)
}

const work = await mkdtemp(join(tmpdir(), 'tutornet-edge-'))
const files = [join(work, 'avatar-first.png'), join(work, 'avatar-second.png')]
await Promise.all(files.map((path, i) => writeFile(path, Buffer.from(fixtures[i], 'base64'))))
const edge = spawn(process.env.EDGE_BIN || 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  ['--headless=new', '--disable-extensions', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
    '--remote-debugging-port=0', '--remote-debugging-address=127.0.0.1', '--window-size=1440,1050', '--user-data-dir=' + work,
    'about:blank'], { stdio: 'ignore', windowsHide: true })
let ws
try {
  const endpoint = await wait('Edge CDP', async () => {
    const [port] = (await readFile(join(work, 'DevToolsActivePort'), 'utf8')).trim().split(/\r?\n/)
    const response = await fetch('http://127.0.0.1:' + port + '/json/version')
    return (await response.json()).webSocketDebuggerUrl
  })
  ws = new WebSocket(endpoint)
  await new Promise((resolve, reject) => { ws.addEventListener('open', resolve, { once: true }); ws.addEventListener('error', reject, { once: true }) })
  let id = 0
  const pending = new Map()
  ws.addEventListener('message', event => {
    const answer = JSON.parse(event.data)
    const entry = pending.get(answer.id)
    if (!entry) return
    pending.delete(answer.id)
    answer.error ? entry.reject(new Error(answer.error.message)) : entry.resolve(answer.result)
  })
  const send = (method, params = {}, sessionId) => new Promise((resolve, reject) => {
    const call = ++id
    pending.set(call, { resolve, reject })
    ws.send(JSON.stringify({ id: call, method, params, sessionId }))
  })
  async function page() {
    const { browserContextId } = await send('Target.createBrowserContext')
    const { targetId } = await send('Target.createTarget', { url: 'about:blank', browserContextId })
    const { sessionId } = await send('Target.attachToTarget', { targetId, flatten: true })
    const cmd = (method, params) => send(method, params, sessionId)
    await cmd('Page.enable')
    const evaluate = async (fn, ...args) => {
      const rs = await cmd('Runtime.evaluate', {
        expression: '(' + fn.toString() + ')(...' + JSON.stringify(args) + ')', returnByValue: true, awaitPromise: true,
      })
      if (rs.exceptionDetails) throw new Error(rs.exceptionDetails.text)
      return rs.result.value
    }
    const navigate = path => cmd('Page.navigate', { url: web + path })
    const click = (label, filter = '') => wait('button ' + label, () => evaluate((text, scope) => {
      const root = scope ? [...document.querySelectorAll('article')].find(article => article.textContent.includes(scope)) : document
      const button = [...(root?.querySelectorAll('button') ?? [])].find(el => el.textContent.trim() === text && !el.disabled)
      if (!button) return false
      button.click()
      return true
    }, label, filter))
    const fill = (selector, value) => wait('input ' + selector, () => evaluate((s, v) => {
      const input = document.querySelector(s)
      if (!input) return false
      Object.getOwnPropertyDescriptor(Object.getPrototypeOf(input), 'value').set.call(input, v)
      input.dispatchEvent(new Event('input', { bubbles: true }))
      return true
    }, selector, value))
    const upload = async file => {
      const nodeId = await wait('avatar file picker', async () => {
        const { root } = await cmd('DOM.getDocument')
        return (await cmd('DOM.querySelector', { nodeId: root.nodeId, selector: 'input[type=file]' })).nodeId
      })
      await cmd('DOM.setFileInputFiles', { nodeId, files: [file] })
    }
    const signedAvatar = (name, filter) => evaluate((name, filter) => {
      const root = filter ? [...document.querySelectorAll('article')].find(article => article.textContent.includes(filter)) : document
      return [...(root?.querySelectorAll('img') ?? [])].find(img => img.alt === name + ' profile photo' && img.naturalWidth > 0)?.src
    }, name, filter)
    const noAvatarLocalStorage = () => evaluate(() => Object.keys(localStorage).every(k =>
      !/avatar|profile.photo/i.test(k) && !/X-Amz-Signature|19000|profile-social-main|data:image/i.test(localStorage.getItem(k))))
    return { cmd, navigate, fill, click, upload, evaluate, signedAvatar, noAvatarLocalStorage }
  }
  async function loginUi(browser, account) {
    await browser.navigate('/login')
    await browser.fill('#identifier', account.email)
    await browser.fill('#password', password)
    await wait('login form submits to real Identity', () => browser.evaluate(() => {
      const submit = document.querySelector('form button[type=submit]')
      if (!submit || submit.disabled) return false
      submit.click()
      return true
    }))
    await wait('browser session', () => browser.evaluate(() => Boolean(localStorage.getItem('access_token'))))
  }
  async function createPost(browser, text) {
    await browser.navigate('/')
    await browser.click("Share what you're thinking…")
    await browser.fill('#post-content', text)
    await browser.click('Post')
    await wait('published toast', () => browser.evaluate(() => document.body.innerText.includes('Post published.')))
  }
  const browserB = await page()
  const browserA = await page()
  await loginUi(browserB, b)
  await browserB.navigate('/me')
  await wait('Identity Tutor mode on My Profile', () => browserB.evaluate(() => Boolean(document.querySelector('.tutor-my-profile'))))
  await browserB.click('Edit Profile')
  const name = 'Tutor Browser ' + nonce
  await browserB.fill('#profile-name', name)
  await browserB.click('Save Profile')
  await wait('profile name saved', () => browserB.evaluate(n => document.body.innerText.includes(n), name))
  await browserB.upload(files[0])
  const avatarFirst = await wait('first real avatar in Tutor Profile', () => browserB.signedAvatar(name))
  assert.match(avatarFirst, /^http:\/\/127\.0\.0\.1:19000\//)
  assert(await browserB.noAvatarLocalStorage())
  const bText = 'Tutor first post ' + nonce
  const aText = 'Learner comparison post ' + nonce
  await createPost(browserB, bText)
  await loginUi(browserA, a)
  await createPost(browserA, aText)
  await wait('Tutor first card has name and avatar in Learner Feed', () => browserA.signedAvatar(name, bText))
  const ranked = content => browserA.evaluate(text => [...document.querySelectorAll('article')].find(el =>
    [...el.querySelectorAll('[data-post-header]')].length)?.innerText.includes(text), content)
  await wait('Learner comparison post sorts ahead before follow', () => ranked(aText))
  const postState = (browser, content, selector, expected) => browser.evaluate((text, selector, expected) => {
    const card = [...document.querySelectorAll('article')].find(item => item.innerText.includes(text))
    if (!card) return false
    return selector ? card.querySelector(selector)?.getAttribute('aria-pressed') === expected : card.innerText.includes(expected)
  }, content, selector, expected)
  const likeState = (browser, value) => postState(browser, bText, 'button[aria-label="Like"]', value)
  const count = (browser, text) => postState(browser, bText, null, text)
  await browserA.click('Like', bText)
  await wait('like true and feed count one', async () => await likeState(browserA, 'true') && await count(browserB, '1 like'))
  await browserA.navigate('/')
  await wait('like retained after reload', () => likeState(browserA, 'true'))
  assert(await likeState(browserB, 'false'))
  await browserA.click('Like', bText)
  await wait('unlike and feed count zero', async () => await likeState(browserA, 'false') && await count(browserB, '0 likes'))
  await browserA.navigate('/')
  await wait('unlike retained after reload', () => likeState(browserA, 'false'))
  console.log('PASS: Like and unlike persist per viewer after reload, with totals projected to another session.')

  await uploadAvatar(a, 0)
  const comment = 'Browser comment ' + nonce
  await browserA.click('Comment', bText)
  await browserA.fill('textarea[aria-label="Write a comment"]', comment)
  await browserA.click('Send comment', bText)
  await wait('new comment visible to authoring session', () => count(browserA, comment))
  await browserB.click('Comment', bText)
  await wait('other session sees comment and count', async () => await count(browserB, comment) && await count(browserB, '1 comment'))
  await browserA.navigate('/')
  await browserA.click('Comment', bText)
  await wait('comment survives reload', () => count(browserA, comment))

  const feedForComments = await request('/api/v1/feed?itemType=SOCIAL_POST', { token: b.token })
  const commentedPost = feedForComments.items.find(post => post.payload.contentPreview === bText)
  assert(commentedPost)
  await wait('Feed card shows original posting time', () => browserB.evaluate((content, expected) => {
    const card = [...document.querySelectorAll('article')].find(row => row.innerText.includes(content))
    const time = card?.querySelector('[data-post-header] time')
    const options = { timeZone: 'Asia/Ho_Chi_Minh' }
    const date = new Date(expected)
    const day = date.toLocaleDateString('en-GB', { ...options, day: 'numeric', month: 'short', year: 'numeric' })
    const hour = date.toLocaleTimeString('en-GB', { ...options, hour: '2-digit', minute: '2-digit' })
    return time?.dateTime === date.toISOString() && time.textContent.includes(day) && time.textContent.includes(hour)
  }, bText, commentedPost.publishedAt))
  const commentsPath = '/api/v1/posts/' + commentedPost.sourceId + '/comments'
  const savedComment = (await request(commentsPath, { token: b.token })).items.find(item => item.content === comment)
  assert.equal(savedComment.authorUserId, a.userId)
  assert(Number.isFinite(Date.parse(savedComment.createdAt)))

  const commentCardReady = () => browserB.evaluate((content, name, timestamp) => {
    const card = [...document.querySelectorAll('section[aria-label="Comments"] > ul > li')]
      .find(row => row.textContent.includes(content))
    const img = card?.querySelector('img')
    const time = card?.querySelector('time')
    return Boolean(card?.textContent.includes(name) && img?.alt === name + ' profile photo' &&
      img.naturalWidth > 0 && time?.dateTime === timestamp && time.textContent.trim())
  }, comment, learnerName, savedComment.createdAt)
  await wait('comment has real author, avatar and posting time', commentCardReady)
  for (const byAvatar of [false, true]) {
    await wait('click comment ' + (byAvatar ? 'avatar' : 'name'), () => browserB.evaluate((content, name, byAvatar) => {
      const card = [...document.querySelectorAll('section[aria-label="Comments"] > ul > li')]
        .find(row => row.textContent.includes(content))
      const link = [...(card?.querySelectorAll('a') ?? [])].find(item =>
        byAvatar ? item.getAttribute('aria-label') === name + ' profile' : item.textContent.trim() === name)
      if (!link) return false
      link.click()
      return true
    }, comment, learnerName, byAvatar))
    await wait('comment opens correct Learner profile', () => browserB.evaluate((id, name) =>
      location.pathname === '/profiles/' + id && document.querySelector('main h1')?.textContent === name,
    a.userId, learnerName))
    await browserB.navigate('/')
    await browserB.click('Comment', bText)
  }

  const commentAction = (browser, selector, label) => browser.evaluate((text, selector, label) => {
    const row = [...document.querySelectorAll('section[aria-label="Comments"] > ul > li')]
      .find(item => item.textContent.includes(text))
    const button = [...(row?.querySelectorAll(selector) ?? [])].find(item => !label || item.textContent.trim() === label)
    if (!button || button.disabled) return false
    button.click()
    return true
  }, comment, selector, label)
  const commentReaction = (browser, active, likes) => browser.evaluate((content, active, likes) => {
    const row = [...document.querySelectorAll('section[aria-label="Comments"] > ul > li')]
      .find(item => item.textContent.includes(content))
    return row?.querySelector('button[aria-label="Like comment"]')?.getAttribute('aria-pressed') === active &&
      [...row.querySelectorAll('span')].some(node => node.textContent.trim() === likes + ' likes')
  }, comment, active, likes)
  await wait('like someone else’s comment', () => commentAction(browserB, 'button[aria-label="Like comment"]'))
  await wait('comment like syncs across sessions', async () => await commentReaction(browserB, 'true', 1) &&
    await commentReaction(browserA, 'false', 1))
  await browserB.navigate('/')
  await browserB.click('Comment', bText)
  await wait('comment like survives reload', () => commentReaction(browserB, 'true', 1))
  const nonOwnerDeleteButton = await browserB.evaluate(content => {
    const row = [...document.querySelectorAll('section[aria-label="Comments"] > ul > li')]
      .find(item => item.textContent.includes(content))
    return Boolean(row?.querySelector('button[aria-label="Delete comment"]'))
  }, comment)
  assert.equal(nonOwnerDeleteButton, false)
  await assert.rejects(request('/api/v1/comments/' + savedComment.id, { method: 'DELETE', token: b.token }), /returned 403/)
  await wait('unlike comment', () => commentAction(browserB, 'button[aria-label="Like comment"]'))
  await wait('comment unlike syncs across sessions', async () => await commentReaction(browserB, 'false', 0) &&
    await commentReaction(browserA, 'false', 0))

  await wait('owner can open delete confirmation', () => commentAction(browserA, 'button[aria-label="Delete comment"]'))
  await wait('owner can confirm deletion', () => commentAction(browserA, 'button', 'Delete comment'))
  await wait('other session sees deletion and updated Feed count', async () =>
    await count(browserB, 'No comments yet.') && await count(browserB, '0 comments'))
  await browserA.navigate('/')
  await browserA.click('Comment', bText)
  await wait('comment remains deleted after reload', () => count(browserA, 'No comments yet.'))
  console.log('PASS: Comment likes and unlikes synchronize, only the author can delete, and the Feed shows the post date and time.')

  const hiddenComment = 'Comment from hidden author ' + nonce
  await request(commentsPath, { method: 'POST', token: c.token, body: { content: hiddenComment } })
  await wait('hidden author comment displays without a profile link', () => browserB.evaluate(content => {
    const card = [...document.querySelectorAll('section[aria-label="Comments"] > ul > li')]
      .find(row => row.textContent.includes(content))
    return Boolean(card?.textContent.includes('TutorNET member') && card.querySelector('time') &&
      !card.querySelector('a') && !card.querySelector('img'))
  }, hiddenComment))
  assert(await browserB.noAvatarLocalStorage())
  for (let index = 0; index < 5; index++) {
    await request(commentsPath, { method: 'POST', token: a.token, body: { content: 'Paginated comment ' + nonce + ' ' + index } })
  }
  const visibleComments = browser => browser.evaluate(() =>
    [...document.querySelectorAll('section[aria-label="Comments"] > ul > li > div > p')].map(item => item.textContent))
  const firstCommentPage = await wait('first comment page contains five rows', async () => {
    const rows = await visibleComments(browserB)
    return rows.length === 5 && await count(browserB, 'Page 2 of 2') ? rows : false
  })
  assert.deepEqual(firstCommentPage, Array.from({ length: 5 }, (_, index) => 'Paginated comment ' + nonce + ' ' + index))
  await browserB.click('Older comments', bText)
  const secondCommentPage = await wait('older comments appear on a separate page', async () => {
    const rows = await visibleComments(browserB)
    return rows.length === 1 && await count(browserB, 'Page 1 of 2') ? rows : false
  })
  assert.equal(new Set([...firstCommentPage, ...secondCommentPage]).size, 6)
  await browserB.click('Newer comments', bText)
  await wait('previous comment page returns to its original rows', async () =>
    (await visibleComments(browserB)).join('|') === firstCommentPage.join('|'))
  await browserB.click('Older comments', bText)
  await wait('oldest page reopens', () => count(browserB, 'Page 1 of 2'))
  const newestComment = 'Latest comment ' + nonce
  await browserB.fill('textarea[aria-label="Write a comment"]', newestComment)
  await browserB.click('Send comment', bText)
  await wait('new comment is at the bottom of the newest page', async () =>
    (await visibleComments(browserB)).at(-1) === newestComment && await count(browserB, 'Page 2 of 2'))
  await browserB.navigate('/')
  await browserB.click('Comment', bText)
  await wait('newest comment remains last after reload', async () =>
    (await visibleComments(browserB)).at(-1) === newestComment)
  console.log('PASS: Comments paginate chronologically and the newest comment stays at the bottom after reload.')
  console.log('PASS: Comments persist and show the author name, signed avatar and timestamp. Both links open the correct profile. Hidden authors are not linked.')

  async function openAuthor(browser, post, byAvatar, author, userId) {
    await wait('author link for ' + author, () => browser.evaluate((post, byAvatar, author) => {
      const card = [...document.querySelectorAll('article')].find(item => item.innerText.includes(post))
      const link = [...(card?.querySelectorAll('[data-post-header] a') ?? [])].find(item =>
        byAvatar ? item.getAttribute('aria-label') === author + ' profile' : item.textContent.trim() === author)
      if (!link) return false
      link.click()
      return true
    }, post, byAvatar, author))
    await wait('visible author profile ' + author, () => browser.evaluate((id, name) =>
      location.pathname === '/profiles/' + id && document.querySelector('main h1')?.textContent === name, userId, author))
  }
  await openAuthor(browserA, bText, false, name, b.userId)
  await wait('Tutor avatar in public profile', () => browserA.signedAvatar(name))
  await wait('Tutor full public profile includes teaching details, bio and education', () => browserA.evaluate(nonce => {
    const main = document.querySelector('main')
    return main?.innerText.includes('Tutor public bio ' + nonce) &&
      main.innerText.includes('Tutor Education ' + nonce) &&
      main.innerText.includes('Teaching experience') && main.innerText.includes('3 years')
  }, nonce))
  await browserA.navigate('/')
  await openAuthor(browserA, bText, true, name, b.userId)
  await browserA.navigate('/')
  await openAuthor(browserB, aText, false, learnerName, a.userId)
  assert(await browserB.evaluate(marker => document.querySelector('main').innerText.includes('Learner') &&
    !document.querySelector('main').innerText.includes(marker), 'Private details check ' + nonce))
  const summary = await request('/api/v1/profiles/' + a.userId + '/summary', { token: b.token })
  assert.deepEqual(Object.keys(summary).sort(), ['avatarUrl', 'fullName', 'role', 'userId'])
  await browserB.navigate('/')
  await openAuthor(browserB, aText, true, learnerName, a.userId)
  await browserB.navigate('/profiles/' + c.userId)
  await wait('hidden Learner profile is unavailable', () => browserB.evaluate(() =>
    document.querySelector('main [role="alert"]')?.textContent === 'This profile is unavailable.'))
  await browserB.navigate('/')
  console.log('PASS: Opening profiles by name and avatar works for Tutor and Learner, and hidden profiles are rejected.')

  const suggestion = () => browserA.evaluate(id => Boolean(document.querySelector('[data-suggested-user="' + id + '"]')), c.userId)
  const suggestionsApi = () => request('/api/v1/me/suggestions', { token: a.token })
  await request('/api/v1/me/following/' + c.userId, { method: 'PUT', token: b.token })
  assert(!(await suggestionsApi()).some(person => person.userId === c.userId))
  await browserA.click('+ Follow', bText)
  await wait('two-hop first edge projected', async () => await graphCounts() === 'true,false,false')
  assert(!(await suggestionsApi()).some(person => person.userId === c.userId))
  await completeLearner(c, candidateName)
  await wait('two-hop candidate in Web', suggestion)
  await wait('click suggested person follow', () => browserA.evaluate(id => {
    const button = document.querySelector('[data-suggested-user="' + id + '"] button')
    if (!button || button.disabled) return false
    button.click()
    return true
  }, c.userId))
  await wait('directly followed person removed from suggestions', async () => !(await suggestion()) &&
    !(await suggestionsApi()).some(person => person.userId === c.userId))
  await request('/api/v1/me/following/' + c.userId, { method: 'DELETE', token: a.token })
  await wait('candidate returns when direct follow is removed', suggestion)
  await browserA.click('Following', bText)
  await wait('candidate removed when sole intermediary is unfollowed', async () => !(await suggestion()) &&
    !(await suggestionsApi()).some(person => person.userId === c.userId))
  await wait('Tutor card has returned to unfollowed state', () => browserA.evaluate(text =>
    [...document.querySelectorAll('article')].find(el => el.innerText.includes(text))?.innerText.includes('+ Follow'), bText))
  console.log('PASS: Two-hop suggestions update after follow and unfollow, and hide incomplete profiles.')

  assert(await ranked(aText))
  await browserA.click('+ Follow', bText)
  const buttonShowsFollow = (text, label) => browserA.evaluate((text, label) =>
    [...document.querySelectorAll('article')].find(el => el.innerText.includes(text))?.innerText.includes(label), text, label)
  await wait('following badge updates without moving existing cards', async () =>
    await buttonShowsFollow(bText, 'Following') && await ranked(aText))

  const newFollowedText = 'New post from followed Tutor ' + nonce
  const newFollowedPost = await request('/api/v1/posts', { method: 'POST', token: b.token, body: { content: newFollowedText } })
  await wait('new post from followed Tutor appears at the top', () => ranked(newFollowedText))
  assert(await ranked(newFollowedText))
  await request('/api/v1/posts/' + newFollowedPost.id, { method: 'DELETE', token: b.token })
  await wait('existing cards keep their original order after new post is removed', () => ranked(aText))
  await browserA.navigate('/')
  await wait('reload applies server ordering', () => ranked(bText))
  console.log('PASS: Following leaves visible cards in place, a new post appears at the top, and reload applies priority.')
  async function graphCounts() {
    const response = await fetch('http://127.0.0.1:17474/db/neo4j/query/v2', {
      method: 'POST', headers: { 'Content-Type': 'application/json', Authorization: 'Basic ' + Buffer.from('neo4j:social_graph_e2e').toString('base64') },
      body: JSON.stringify({ statement: 'MATCH (a:User {userId:$a}), (b:User {userId:$b}) RETURN EXISTS { (a)-[:FOLLOWS]->(b) }, EXISTS { (b)-[:FOLLOWS]->(a) }, EXISTS { (a)-[:CONNECTED]-(b) }',
        parameters: { a: a.userId, b: b.userId } }),
    })
    return (await response.json()).data?.values?.[0]?.join(',')
  }
  await wait('Neo4j projects one directional follow', async () => await graphCounts() === 'true,false,false')
  await request('/api/v1/me/following/' + a.userId, { method: 'PUT', token: b.token })
  await wait('Neo4j projects the mutual connection', async () => await graphCounts() === 'true,true,true')
  await browserB.navigate('/me')
  await browserB.upload(files[1])
  const pathOnly = value => new URL(value).pathname
  const avatarSecond = await wait('updated avatar in Tutor Profile', async () => {
    const link = await browserB.signedAvatar(name)
    return link && pathOnly(link) !== pathOnly(avatarFirst) ? link : null
  })
  assert(await browserB.noAvatarLocalStorage())
  await wait('updated avatar on existing Feed card in another browser', async () => {
    const link = await browserA.signedAvatar(name, bText)
    return link && pathOnly(link) === pathOnly(avatarSecond)
  })
  await browserA.click('Following', bText)
  await wait('Neo4j removes connection but preserves reverse follow', async () => await graphCounts() === 'false,true,false')
  await wait('unfollowing also keeps the current order', async () =>
    await buttonShowsFollow(bText, '+ Follow') && await ranked(bText))
  await browserA.navigate('/')
  await wait('reload removes follow priority', () => ranked(aText))
  await wait('avatar survives a full page reload', async () => {
    const link = await browserA.signedAvatar(name, bText)
    return link && pathOnly(link) === pathOnly(avatarSecond)
  })
  assert(await browserA.noAvatarLocalStorage())
  console.log('PASS: two browser sessions, rename, first avatar, first post, follow ranking, Neo4j, avatar replacement and reload, unfollow, no avatar in localStorage.')
  if (!process.argv.includes('--core-only')) for (const [name, port, path] of [['Messaging', 18087, '/api/v1/conversations'], ['Notification', 18088, '/api/v1/notifications']]) {
    await request(path, { origin: 'http://127.0.0.1:' + port, token: a.token })
    console.log(name + ' authenticated API passed.')
  }
} finally {
  ws?.close()
  edge.kill()
}
