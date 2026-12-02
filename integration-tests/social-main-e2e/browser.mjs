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
assert.match(b.userId, /^[0-9a-f-]{36}$/i)
execFileSync('docker', ['exec', 'tutornet-social-main-identity-postgres-1', 'psql', '-v', 'ON_ERROR_STOP=1',
  '-U', 'identity_e2e', '-d', 'identity_e2e', '-c', "INSERT INTO user_roles (user_id,role_id,granted_at) SELECT '" +
  b.userId + "',id,now() FROM roles WHERE code='TUTOR' ON CONFLICT DO NOTHING"], { stdio: 'pipe' })
a.token = await loginApi(a)
b.token = await loginApi(b)
for (const account of [a, b]) {
  await wait('Identity Kafka creates the Profile', () => request('/api/v1/profiles/me', { token: account.token }))
}
await request('/api/v1/profiles/me', { method: 'PATCH', type: 'application/merge-patch+json', token: b.token,
  body: { fullName: 'Tutor Before ' + nonce, tutor: { experienceYears: 3, teachingMode: 'ONLINE' } } })
console.log('Identity registration, Mailpit verification, login and Kafka Profile provisioning passed.')

const fixtures = ['iVBORw0KGgoAAAANSUhEUgAAAFAAAABQCAIAAAABc2X6AAAAk0lEQVR4nOXOMQEAMAyAMIZ/z52L9iAK8oYWiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYiZEYrwPbPt2/AZ+/FzLwAAAAAElFTkSuQmCC', 'iVBORw0KGgoAAAANSUhEUgAAAFAAAABQCAIAAAABc2X6AAAAlElEQVR4nOXOMQEAMAyAMIZ/z52L9iAK8mAokRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJkRiJ8Tqw7QPbwQGfud1FmgAAAABJRU5ErkJggg==']

async function validateGatewayFlow() {
  const name = 'Tutor API ' + nonce
  await request('/api/v1/profiles/me', { method: 'PATCH', type: 'application/merge-patch+json', token: b.token,
    body: { fullName: name } })
  async function avatar(index) {
    const data = new FormData()
    data.append('file', new Blob([Buffer.from(fixtures[index], 'base64')], { type: 'image/png' }), 'avatar.png')
    const response = await fetch(gateway + '/api/v1/profiles/me/avatar',
      { method: 'PUT', headers: { Authorization: 'Bearer ' + b.token }, body: data })
    assert.equal(response.status, 200)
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
  await browserA.click('+ Follow', bText)
  await wait('Tutor card is boosted in actual Web Feed', () => ranked(bText))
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
  await wait('Learner comparison post comes first after unfollow', () => ranked(aText))
  await browserA.navigate('/')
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
