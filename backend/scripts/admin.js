// Creates the admin login, or changes its password. Run it yourself: npm run admin
import { createInterface } from 'node:readline'
import { hashPassword } from '../src/auth.js'
import { connect } from '../src/db.js'

const rl = createInterface({ input: process.stdin, output: process.stdout, terminal: true })
let hidden = false
const write = rl._writeToOutput.bind(rl)
rl._writeToOutput = text => { if (!hidden || /[\r\n]/.test(text)) write(text) }
const ask = (question, secret = false) => new Promise(done => {
  rl.question(question, answer => { hidden = false; done(answer) })
  hidden = secret
})

const email = (await ask('Admin email: ')).trim().toLowerCase()
const password = await ask('Admin password, at least 10 characters (it stays hidden): ', true)
const again = await ask('The same password again: ', true)
rl.close()
if (!/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(email)) { console.log('That is not a valid email address.'); process.exit(1) }
if (password.length < 10) { console.log('Use at least 10 characters.'); process.exit(1) }
if (password !== again) { console.log('The two passwords are different.'); process.exit(1) }
const { client, db } = await connect()
const saved = await db.collection('admins').findOneAndUpdate({ email }, { $set: { pass: await hashPassword(password) }, $setOnInsert: { createdAt: new Date() } }, { upsert: true, returnDocument: 'after' })
await db.collection('sessions').deleteMany({ owner: saved._id })
console.log('Saved. You can log in to the admin site now.')
await client.close()
