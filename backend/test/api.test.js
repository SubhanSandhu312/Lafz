// Runs on a separate test database that is dropped afterwards. The AI is faked, so no key is used.
import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { createAi } from '../src/ai.js'
import { createApp } from '../src/app.js'
import { hashPassword } from '../src/auth.js'
import { connect } from '../src/db.js'
import { createLatest } from '../src/latest.js'

const name = `lafz_test_${Date.now()}`
const version = { code: 9, name: '9.0', date: '2026-01-01', notes: ['New'], apk: 'https://github.com/x/releases/download/v9/Lafz.apk', sha256: 'a'.repeat(64), size: 5, history: [] }
let client, db, server, base, answer = async () => ({ text: 'ok', engine: 'Gemini' })
const call = async (method, path, body, headers = {}) => {
  const r = await fetch(base + path, { method, headers: { 'content-type': 'application/json', ...headers }, body: body && JSON.stringify(body) })
  return { status: r.status, body: await r.json(), cookie: r.headers.get('set-cookie') }
}
const bearer = t => ({ authorization: `Bearer ${t}` })
const person = (n, more = {}) => ({ name: `Person ${n}`, email: `p${n}@example.com`, password: 'correct horse', ...more })

before(async () => {
  ({ client, db } = await connect(process.env.MONGODB_URI, name))
  await db.collection('admins').insertOne({ email: 'boss@example.com', pass: await hashPassword('admin password') })
  server = createApp({ store: async () => db, ask: r => answer(r), latest: async () => version }).listen(0)
  base = `http://127.0.0.1:${server.address().port}/api`
})
after(async () => { server?.close(); if (db?.databaseName.startsWith('lafz_test_')) await db.dropDatabase(); await client?.close() })

test('sign up, log in, change the look and get it back on another phone', async () => {
  const up = await call('POST', '/signup', person(1, { email: ' P1@Example.com ', device: 'vivo V40', look: 'midnight' }))
  assert.equal(up.status, 201)
  assert.deepEqual(up.body.user, { name: 'Person 1', email: 'p1@example.com', look: 'midnight', boardAt: 0 })
  assert.equal((await call('POST', '/signup', person(1))).status, 409)
  assert.equal((await call('POST', '/me', { look: 'stars', name: 'New Name' }, bearer(up.body.token))).body.user.look, 'stars')
  const inn = await call('POST', '/login', person(1, { look: 'midnight' }))
  assert.equal(inn.body.user.look, 'stars')
  assert.equal(inn.body.user.name, 'New Name')
  const kept = await db.collection('users').findOne({ email: 'p1@example.com' })
  assert.ok(!JSON.stringify(kept).includes('correct horse'))
  assert.ok(!JSON.stringify(await db.collection('sessions').find().toArray()).includes(up.body.token))
})

test('bad details are refused with a clear reason', async () => {
  for (const [body, status] of [[person(2, { email: 'nope' }), 400], [person(2, { password: 'short' }), 400], [person(2, { name: '  ' }), 400], [{ ...person(2), email: { $gt: '' } }, 400]]) {
    const r = await call('POST', '/signup', body)
    assert.equal(r.status, status); assert.ok(r.body.error)
  }
  assert.equal((await call('POST', '/login', { email: 'p1@example.com', password: { $ne: '' } })).status, 401)
  assert.equal((await call('POST', '/login', { email: 'nobody@example.com', password: 'whatever1' })).status, 401)
  assert.equal((await call('POST', '/me', {}, bearer('made-up'))).status, 401)
})

test('guessing passwords is stopped', async () => {
  await call('POST', '/signup', person(3))
  const got = []
  for (let i = 0; i < 12; i++) got.push((await call('POST', '/login', { email: 'p3@example.com', password: `wrong ${i}` })).status)
  assert.equal(got[0], 401); assert.equal(got.at(-1), 429)
})

test('AI needs an account, counts uses and keeps no text', async () => {
  assert.equal((await call('POST', '/ai', { system: 's', user: 'u' })).status, 401)
  const { body: { token } } = await call('POST', '/signup', person(4))
  let seen; answer = async r => { seen = r; return { text: 'done', engine: 'Gemini' } }
  assert.equal((await call('POST', '/ai', { system: 'sys', user: 'my private words', json: true }, bearer(token))).body.text, 'done')
  assert.equal(seen.json, true)
  const user = await db.collection('users').findOne({ email: 'p4@example.com' })
  assert.equal(user.ai, 1)
  for (const c of await db.collections()) assert.ok(!JSON.stringify(await c.find().toArray()).includes('private words'))
  answer = async () => null
  assert.equal((await call('POST', '/ai', { system: 's', user: 'u' }, bearer(token))).status, 503)
})

test('changing the password, logging out and deleting the account', async () => {
  const { body: { token } } = await call('POST', '/signup', person(5))
  const other = (await call('POST', '/login', person(5))).body.token
  assert.equal((await call('POST', '/password', { current: 'wrong', next: 'another pass' }, bearer(token))).status, 403)
  assert.equal((await call('POST', '/password', { current: 'correct horse', next: 'another pass' }, bearer(token))).status, 200)
  assert.equal((await call('POST', '/me', {}, bearer(other))).status, 401)
  assert.equal((await call('POST', '/me', {}, bearer(token))).status, 200)
  assert.equal((await call('POST', '/me/delete', {}, bearer(token))).status, 200)
  assert.equal((await call('POST', '/me', {}, bearer(token))).status, 401)
  assert.equal(await db.collection('users').countDocuments({ email: 'p5@example.com' }), 0)
})

test('only the admin sees users, and never a password', async () => {
  const { body: { token } } = await call('POST', '/signup', person(6))
  for (const p of ['/admin/summary', '/admin/users']) {
    assert.equal((await call('GET', p)).status, 401)
    assert.equal((await call('GET', p, null, { ...bearer(token), cookie: `lafz_admin=${token}` })).status, 401)
  }
  assert.equal((await call('POST', '/admin/login', { email: 'boss@example.com', password: 'nope nope nope' })).status, 401)
  const inn = await call('POST', '/admin/login', { email: 'boss@example.com', password: 'admin password' })
  assert.match(inn.cookie, /HttpOnly/); assert.match(inn.cookie, /SameSite=Strict/)
  const me = { cookie: inn.cookie.split(';')[0] }
  const sum = (await call('GET', '/admin/summary', null, me)).body
  const total = await db.collection('users').countDocuments()
  assert.equal(sum.total, total); assert.equal(sum.days.length, 14); assert.equal(sum.days.at(-1).count, total)
  const found = (await call('GET', '/admin/users?q=P6%40', null, me)).body
  assert.equal(found.total, 1)
  assert.ok(!('pass' in found.users[0]))
  assert.equal((await call('GET', '/admin/users?q=.*', null, me)).body.total, 0)
  const fresh = (await call('POST', `/admin/users/${found.users[0].id}/password`, {}, me)).body.password
  assert.equal((await call('POST', '/me', {}, bearer(token))).status, 401)
  assert.equal((await call('POST', '/login', { email: 'p6@example.com', password: fresh })).status, 200)
  await call('POST', '/admin/logout', {}, me)
  assert.equal((await call('GET', '/admin/summary', null, me)).status, 401)
})

test('a busy key is skipped and OpenRouter is the backup', async () => {
  const urls = []
  const reply = (status, body) => ({ status, text: async () => JSON.stringify(body) })
  const good = { candidates: [{ content: { parts: [{ text: 'thinking', thought: true }, { text: 'hi' }] } }] }
  const one = createAi({ keys: ['a', 'b'], send: async (u, o) => { urls.push(o.headers['x-goog-api-key']); return o.headers['x-goog-api-key'] === 'a' ? reply(429, {}) : reply(200, good) } })
  assert.deepEqual(await one({ system: 's', user: 'u' }), { text: 'hi', engine: 'Gemini' })
  await one({ system: 's', user: 'u' })
  assert.deepEqual(urls, ['a', 'b', 'b'])
  const two = createAi({ keys: ['a'], backupKey: 'k', send: async u => u.includes('openrouter') ? reply(200, { choices: [{ message: { content: 'saved' } }] }) : reply(503, {}) })
  assert.deepEqual(await two({ system: 's', user: 'u' }), { text: 'saved', engine: 'OpenRouter backup' })
  const none = createAi({ keys: ['a'], backupKey: 'k', send: async () => { throw new Error('offline') } })
  assert.equal(await none({ system: 's', user: 'u' }), null)
})

test('the arranged keyboard follows the account and the later change wins', async () => {
  const { body: { token } } = await call('POST', '/signup', person(7))
  const save = (n, at, t = token) => call('POST', '/board', { board: JSON.stringify({ board: { scale: n } }), at }, bearer(t))
  assert.deepEqual((await save(1.1, 100)).body, { ok: true })
  const inn = (await call('POST', '/login', person(7))).body
  assert.equal(JSON.parse(inn.user.board).board.scale, 1.1); assert.equal(inn.user.boardAt, 100)
  assert.deepEqual((await save(1.2, 200, inn.token)).body, { ok: true })
  const late = (await save(0.9, 150)).body
  assert.equal(late.boardAt, 200); assert.equal(JSON.parse(late.board).board.scale, 1.2)
  assert.ok(!('board' in (await call('POST', '/me', { boardAt: 200 }, bearer(token))).body.user))
  assert.equal((await call('POST', '/me', { boardAt: 100 }, bearer(token))).body.user.boardAt, 200)
  for (const bad of [{ board: 'no json', at: 300 }, { board: { $gt: '' }, at: 300 }, { board: '{"board":{}}', at: { $gt: 0 } }, { board: `{"board":{},"x":"${'y'.repeat(61_000)}"}`, at: 300 }]) assert.equal((await call('POST', '/board', bad, bearer(token))).status, 400)
  assert.equal((await save(1, 300, 'made-up')).status, 401)
})

test('the newest version comes from the releases, and only a sound one', async () => {
  let body = { ...version, apk: 'https://github.com/o/r/releases/download/v9/Lafz.apk' }, now = 0, asked = 0, up = true
  const latest = createLatest({ from: 'https://github.com/o/r/releases', clock: () => now, send: async () => { asked++; if (!up) throw new Error('away'); return { ok: true, json: async () => body } } })
  assert.equal((await latest()).name, '9.0'); await latest(); assert.equal(asked, 1)
  now = 400_000; up = false
  await latest(); assert.equal((await latest()).name, '9.0')
  now = 800_000; up = true; body = { ...body, name: '10.0', apk: 'https://evil.example/Lafz.apk' }
  await latest(); await new Promise(r => setTimeout(r, 5)); assert.equal((await latest()).name, '9.0')
  assert.equal((await call('GET', '/version')).body.name, '9.0')
  const got = await fetch(`${base}/download`, { redirect: 'manual' })
  assert.equal(got.status, 302); assert.equal(got.headers.get('location'), version.apk)
  assert.equal((await db.collection('counters').findOne({ _id: 'downloads' })).n, 1)
})
