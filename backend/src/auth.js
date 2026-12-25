import { randomBytes, scrypt, timingSafeEqual, createHash } from 'node:crypto'
import { promisify } from 'node:util'

const derive = promisify(scrypt)
const DAY = 86_400_000
export const sha = text => createHash('sha256').update(text).digest('hex')

/** Passwords are stored only as salted scrypt hashes. */
export async function hashPassword(password) {
  const salt = randomBytes(16)
  return `${salt.toString('base64')}:${(await derive(password, salt, 32)).toString('base64')}`
}

export async function checkPassword(password, stored) {
  // Unknown accounts do the same work, so the answer time does not reveal which emails exist.
  const [salt, hash] = (stored || `${'A'.repeat(22)}==:${'A'.repeat(43)}=`).split(':').map(s => Buffer.from(s, 'base64'))
  return timingSafeEqual(await derive(password, salt, 32), hash) && Boolean(stored)
}

/** Tokens are random, and only their hash is kept: a leaked database cannot be used to log in. */
export async function startSession(db, kind, owner, days) {
  const token = randomBytes(32).toString('base64url')
  await db.collection('sessions').insertOne({ _id: sha(token), kind, owner, expires: new Date(Date.now() + days * DAY) })
  return token
}

export async function findSession(db, kind, token) {
  if (typeof token !== 'string' || !token) return null
  const s = await db.collection('sessions').findOne({ _id: sha(token), kind })
  return s && s.expires > new Date() ? s : null
}

/** Counts attempts in a time window. Kept in the database, so it holds across several servers. */
export async function allowed(db, key, max, seconds) {
  const window = Math.floor(Date.now() / (seconds * 1000))
  const row = await db.collection('limits').findOneAndUpdate(
    { _id: sha(`${key}|${window}`) },
    { $inc: { count: 1 }, $setOnInsert: { expires: new Date((window + 1) * seconds * 1000 + 60_000) } },
    { upsert: true, returnDocument: 'after' },
  )
  return row.count <= max
}
