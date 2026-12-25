import { createAi } from './ai.js'
import { createApp } from './app.js'
import { connect } from './db.js'

const env = process.env
export default createApp({
  store: async () => (await connect()).db,
  ask: createAi({
    keys: (env.GEMINI_KEYS || '').split(',').map(k => k.trim()).filter(Boolean),
    backupKey: env.OPENROUTER_API_KEY, backupModel: env.OPENROUTER_MODEL || undefined, backupUrl: env.OPENROUTER_BASE_URL?.replace(/\/+$/, '') || undefined,
  }),
})
