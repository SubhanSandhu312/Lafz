import { randomBytes } from 'node:crypto'
import { existsSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import express from 'express'
import helmet from 'helmet'
import { ObjectId } from 'mongodb'
import { createLatest } from './latest.js'
import { allowed, checkPassword, findSession, hashPassword, sha, startSession } from './auth.js'

const DAY = 86_400_000
const ZONE = 'Asia/Karachi'
const COOKIE = 'lafz_admin'
/** AI requests one account may make in a day, so one person cannot use up everybody's keys. */
const AI_PER_DAY = Number(process.env.AI_PER_DAY) || 300

class Fail extends Error { constructor(status, message) { super(message); this.status = status } }

const clean = (v, max) => typeof v === 'string' ? v.replace(/[\u0000-\u001f\u007f]/g, ' ').trim().slice(0, max) : ''
const email = v => {
  const e = clean(v, 254).toLowerCase()
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(e)) throw new Fail(400, 'Enter a valid email address.')
  return e
}
const password = v => {
  if (typeof v !== 'string' || v.length < 8) throw new Fail(400, 'Use at least 8 characters for the password.')
  if (v.length > 200) throw new Fail(400, 'That password is too long.')
  return v
}
/** What the app may tell us about itself. Nothing a person types is ever sent here. */
const phone = b => Object.fromEntries(Object.entries({ device: clean(b.device, 60), android: clean(b.android, 20), app: clean(b.app, 20), look: clean(b.look, 30) }).filter(([, v]) => v))
const forApp = u => ({ name: u.name, email: u.email, look: u.look || '', boardAt: u.boardAt || 0 })
const withBoard = u => ({ ...forApp(u), ...(u.board ? { board: u.board } : {}) })
/** The keyboard a person arranged: sizes, places and switches. It is kept as text and only has to be sound JSON. */
const board = v => {
  try { if (typeof v === 'string' && v.length <= 60_000 && typeof JSON.parse(v).board === 'object') return v } catch { /* falls through */ }
  throw new Fail(400, 'That keyboard cannot be saved.')
}
const time = v => Number.isSafeInteger(v) && v > 0 && v < 1e14 ? v : 0
const forAdmin = u => ({
  id: u._id, name: u.name, email: u.email, createdAt: u.createdAt, lastSeen: u.lastSeen, lastLogin: u.lastLogin,
  logins: u.logins || 0, opens: u.opens || 0, ai: u.ai || 0, look: u.look || '', device: u.device || '', android: u.android || '', app: u.app || '',
})

/** [store] gives the database, [ask] answers AI requests. Both are passed in, so tests need neither the internet nor real data. */
export function createApp({ store, ask, latest = createLatest() }) {
  const app = express()
  app.set('trust proxy', 1)
  app.disable('x-powered-by')
  app.use(helmet({ contentSecurityPolicy: { directives: { defaultSrc: ["'self'"], styleSrc: ["'self'"], imgSrc: ["'self'", 'data:'], fontSrc: ["'self'"], upgradeInsecureRequests: null } } }))

  const api = express.Router()
  const small = express.json({ limit: '20kb' })
  api.use((req, res, next) => { res.set('Cache-Control', 'no-store'); next() })
  api.get('/health', async (req, res) => { await (await store()).command({ ping: 1 }); res.json({ ok: true }) })

  // Both work without the database, so the website and updates never depend on it.
  api.get('/version', async (req, res) => {
    const v = await latest()
    if (!v) throw new Fail(503, 'The newest version is not known right now.')
    res.set('Cache-Control', 'public, max-age=60, s-maxage=300, stale-while-revalidate=86400').json(v)
  })
  api.get('/download', async (req, res) => {
    const v = await latest()
    if (!v) throw new Fail(503, 'The download is not ready yet. Please try again in a few minutes.')
    try { await (await store()).collection('counters').updateOne({ _id: 'downloads' }, { $inc: { n: 1 } }, { upsert: true }) } catch { /* counting is not worth a failed download */ }
    res.redirect(302, v.apk)
  })

  const guard = async (req, what, max, seconds, message = 'Too many tries. Please wait a few minutes.') => {
    if (!await allowed(req.db, what, max, seconds)) throw new Fail(429, message)
  }
  api.use(async (req, res, next) => { req.db = await store(); next() })

  // region app accounts
  api.post('/signup', small, async (req, res) => {
    const b = req.body || {}
    const name = clean(b.name, 60)
    if (!name) throw new Fail(400, 'Enter your name.')
    const mail = email(b.email)
    const pass = password(b.password)
    await guard(req, `signup|${req.ip}`, 20, 3600)
    const now = new Date()
    const user = { name, email: mail, pass: await hashPassword(pass), createdAt: now, lastSeen: now, lastLogin: now, logins: 1, opens: 1, ai: 0, ...phone(b) }
    try { user._id = (await req.db.collection('users').insertOne(user)).insertedId } catch (e) {
      if (e.code === 11000) throw new Fail(409, 'This email already has an account. Log in instead.')
      throw e
    }
    res.status(201).json({ token: await startSession(req.db, 'user', user._id, 365), user: forApp(user) })
  })

  api.post('/login', small, async (req, res) => {
    const b = req.body || {}
    const mail = email(b.email)
    await guard(req, `login|${mail}|${req.ip}`, 10, 600)
    await guard(req, `login|${req.ip}`, 60, 600)
    const user = await req.db.collection('users').findOne({ email: mail })
    if (!await checkPassword(String(b.password ?? '').slice(0, 200), user?.pass)) throw new Fail(401, 'Wrong email or password.')
    const now = new Date()
    const { look, ...seen } = phone(b) // The look saved with the account wins over a new phone's default.
    await req.db.collection('users').updateOne({ _id: user._id }, { $set: { lastSeen: now, lastLogin: now, ...seen }, $inc: { logins: 1 } })
    res.json({ token: await startSession(req.db, 'user', user._id, 365), user: withBoard(user) })
  })

  const signedIn = async (req, res, next) => {
    req.token = (req.get('authorization') || '').replace(/^Bearer /, '')
    req.session = await findSession(req.db, 'user', req.token)
    if (!req.session) throw new Fail(401, 'Please log in again.')
    next()
  }

  /** The app reports in when it is opened and when the name or the look changes. */
  api.post('/me', small, signedIn, async (req, res) => {
    const b = req.body || {}
    const name = clean(b.name, 60)
    const user = await req.db.collection('users').findOneAndUpdate(
      { _id: req.session.owner },
      { $set: { lastSeen: new Date(), ...phone(b), ...(name ? { name } : {}) }, $inc: { opens: b.opened === true ? 1 : 0 } },
      { returnDocument: 'after' },
    )
    if (!user) throw new Fail(401, 'Please log in again.')
    // The arranged keyboard is only sent when another phone changed it later.
    res.json({ user: (user.boardAt || 0) > time(b.boardAt) ? withBoard(user) : forApp(user) })
  })

  /** Saves the arranged keyboard. The later change wins, whichever phone it came from. */
  api.post('/board', express.json({ limit: '80kb' }), signedIn, async (req, res) => {
    const text = board(req.body?.board), at = time(req.body?.at)
    if (!at) throw new Fail(400, 'That keyboard cannot be saved.')
    await guard(req, `board|${req.session.owner}`, 120, 3600)
    const users = req.db.collection('users')
    const done = await users.updateOne({ _id: req.session.owner, $or: [{ boardAt: { $lt: at } }, { boardAt: { $exists: false } }] }, { $set: { board: text, boardAt: at } })
    if (done.matchedCount) return res.json({ ok: true })
    const user = await users.findOne({ _id: req.session.owner }, { projection: { board: 1, boardAt: 1 } })
    res.json(user?.boardAt > at ? { board: user.board, boardAt: user.boardAt } : { ok: true })
  })

  api.post('/logout', small, signedIn, async (req, res) => {
    await req.db.collection('sessions').deleteOne({ _id: sha(req.token) })
    res.json({ ok: true })
  })

  api.post('/password', small, signedIn, async (req, res) => {
    const next = password(req.body?.next)
    await guard(req, `password|${req.session.owner}`, 10, 600)
    const user = await req.db.collection('users').findOne({ _id: req.session.owner })
    if (!await checkPassword(String(req.body?.current ?? '').slice(0, 200), user?.pass)) throw new Fail(403, 'The current password is wrong.')
    await req.db.collection('users').updateOne({ _id: user._id }, { $set: { pass: await hashPassword(next) } })
    // Other phones have to log in again, this one stays.
    await req.db.collection('sessions').deleteMany({ owner: user._id, _id: { $ne: sha(req.token) } })
    res.json({ ok: true })
  })

  api.post('/me/delete', small, signedIn, async (req, res) => {
    await req.db.collection('users').deleteOne({ _id: req.session.owner })
    await req.db.collection('sessions').deleteMany({ owner: req.session.owner })
    res.json({ ok: true })
  })

  api.post('/ai', express.json({ limit: '4mb' }), signedIn, async (req, res) => {
    const { system, user, json, image, deep } = req.body || {}
    if (typeof system !== 'string' || typeof user !== 'string' || !user || system.length > 12_000 || user.length > 12_000) throw new Fail(400, 'That request is not valid.')
    if (image && (!/^image\/[\w.+-]+$/.test(image.mime) || typeof image.data !== 'string')) throw new Fail(400, 'That picture cannot be read.')
    await guard(req, `ai|${req.session.owner}`, AI_PER_DAY, 86_400, 'You have used today\'s AI help. It starts again tomorrow.')
    const answer = await ask({ system, user, json: json === true, image, deep: deep === true })
    if (!answer) throw new Fail(503, 'The AI is busy right now. Please try again in a moment.')
    await req.db.collection('users').updateOne({ _id: req.session.owner }, { $inc: { ai: 1 }, $set: { lastSeen: new Date() } })
    res.json(answer)
  })
  // endregion

  // region admin
  const cookie = req => (req.get('cookie') || '').split(/;\s*/).find(c => c.startsWith(COOKIE + '='))?.slice(COOKIE.length + 1)
  const admin = async (req, res, next) => {
    req.session = await findSession(req.db, 'admin', cookie(req))
    if (!req.session) throw new Fail(401, 'Please log in.')
    next()
  }

  api.post('/admin/login', small, async (req, res) => {
    const mail = email(req.body?.email)
    await guard(req, `admin|${req.ip}`, 10, 900)
    const found = await req.db.collection('admins').findOne({ email: mail })
    if (!await checkPassword(String(req.body?.password ?? '').slice(0, 200), found?.pass)) throw new Fail(401, 'Wrong email or password.')
    res.cookie(COOKIE, await startSession(req.db, 'admin', found._id, 0.5), { httpOnly: true, sameSite: 'strict', secure: req.secure, maxAge: DAY / 2, path: '/api/admin' })
    res.json({ email: found.email })
  })

  api.post('/admin/logout', small, admin, async (req, res) => {
    await req.db.collection('sessions').deleteOne({ _id: req.session._id })
    res.clearCookie(COOKIE, { path: '/api/admin' }).json({ ok: true })
  })

  api.get('/admin/summary', admin, async (req, res) => {
    const users = req.db.collection('users')
    const ago = days => new Date(Date.now() - days * DAY)
    const [total, newWeek, activeDay, activeWeek, sums, days, looks, downloads] = await Promise.all([
      users.countDocuments(), users.countDocuments({ createdAt: { $gte: ago(7) } }),
      users.countDocuments({ lastSeen: { $gte: ago(1) } }), users.countDocuments({ lastSeen: { $gte: ago(7) } }),
      users.aggregate([{ $group: { _id: null, logins: { $sum: '$logins' }, ai: { $sum: '$ai' } } }]).toArray(),
      users.aggregate([{ $match: { createdAt: { $gte: ago(14) } } }, { $group: { _id: { $dateToString: { format: '%Y-%m-%d', date: '$createdAt', timezone: ZONE } }, n: { $sum: 1 } } }]).toArray(),
      users.aggregate([{ $match: { look: { $gt: '' } } }, { $group: { _id: '$look', n: { $sum: 1 } } }, { $sort: { n: -1, _id: 1 } }, { $limit: 6 }]).toArray(),
      req.db.collection('counters').findOne({ _id: 'downloads' }),
    ])
    const byDay = new Map(days.map(d => [d._id, d.n]))
    const day = new Intl.DateTimeFormat('en-CA', { timeZone: ZONE })
    res.json({
      total, newWeek, activeDay, activeWeek, logins: sums[0]?.logins || 0, ai: sums[0]?.ai || 0, downloads: downloads?.n || 0,
      days: Array.from({ length: 14 }, (_, i) => day.format(ago(13 - i))).map(date => ({ date, count: byDay.get(date) || 0 })),
      looks: looks.map(l => ({ look: l._id, count: l.n })),
    })
  })

  const SORTS = { newest: { createdAt: -1 }, active: { lastSeen: -1 }, name: { name: 1 }, ai: { ai: -1 } }
  api.get('/admin/users', admin, async (req, res) => {
    const q = clean(req.query.q, 100).replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
    const where = q ? { $or: [{ name: { $regex: q, $options: 'i' } }, { email: { $regex: q, $options: 'i' } }] } : {}
    const page = Math.max(0, Math.min(10_000, parseInt(req.query.page, 10) || 0))
    const users = req.db.collection('users')
    const [total, rows] = await Promise.all([
      users.countDocuments(where),
      users.find(where, { projection: { pass: 0, board: 0 } }).sort({ ...(SORTS[req.query.sort] || SORTS.newest), _id: -1 }).skip(page * 25).limit(25).toArray(),
    ])
    res.json({ total, page, pages: Math.ceil(total / 25), users: rows.map(forAdmin) })
  })

  /** There is no email service, so the admin hands a forgetful user a new password. It is shown once. */
  api.post('/admin/users/:id/password', small, admin, async (req, res) => {
    if (!ObjectId.isValid(req.params.id)) throw new Fail(404, 'That user no longer exists.')
    const _id = new ObjectId(req.params.id)
    const fresh = randomBytes(8).toString('base64url')
    const done = await req.db.collection('users').updateOne({ _id }, { $set: { pass: await hashPassword(fresh) } })
    if (!done.matchedCount) throw new Fail(404, 'That user no longer exists.')
    await req.db.collection('sessions').deleteMany({ owner: _id })
    res.json({ password: fresh })
  })
  // endregion

  api.use((req, res) => res.status(404).json({ error: 'Not found.' }))
  app.use('/api', api)

  // The website and the admin site: beside this folder while developing, copied to public/ for hosting.
  const site = ['../../frontend', '../public'].map(p => fileURLToPath(new URL(p, import.meta.url))).find(existsSync)
  if (site) app.use(express.static(site, { index: 'index.html' }))

  app.use((err, req, res, next) => {
    if (res.headersSent) return next(err)
    const status = err.status || err.statusCode || 500
    // Only the kind of error is logged: requests can hold private text.
    if (status >= 500 && !(err instanceof Fail)) console.error(req.method, req.path, err.name, err.code ?? '')
    res.status(status).json({ error: err instanceof Fail ? err.message : status === 413 ? 'That is too large to send.' : status < 500 ? 'That request is not valid.' : 'Something went wrong on the server. Please try again.' })
  })
  return app
}
