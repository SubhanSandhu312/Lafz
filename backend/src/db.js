import dns from 'node:dns'
import { MongoClient } from 'mongodb'

// Some home and campus networks cannot look up Atlas addresses. DNS_SERVERS names servers that can.
if (process.env.DNS_SERVERS) dns.setServers(process.env.DNS_SERVERS.split(',').map(s => s.trim()))

let ready

/** One shared connection. A failed attempt is forgotten, so the next request tries again. */
export function connect(uri = process.env.MONGODB_URI, name = process.env.MONGODB_DB || 'lafz') {
  if (!uri) throw new Error('MONGODB_URI is missing. Copy .env.example to .env and fill it in.')
  ready ??= open(uri, name).catch(e => { ready = undefined; throw e })
  return ready
}

async function open(uri, name) {
  const client = new MongoClient(uri, { serverSelectionTimeoutMS: 8000, maxPoolSize: 10 })
  await client.connect()
  const db = client.db(name)
  await Promise.all([
    db.collection('users').createIndex({ email: 1 }, { unique: true }),
    db.collection('users').createIndex({ createdAt: -1 }),
    db.collection('admins').createIndex({ email: 1 }, { unique: true }),
    db.collection('sessions').createIndex({ expires: 1 }, { expireAfterSeconds: 0 }),
    db.collection('sessions').createIndex({ owner: 1 }),
    db.collection('limits').createIndex({ expires: 1 }, { expireAfterSeconds: 0 }),
  ])
  return { client, db }
}
