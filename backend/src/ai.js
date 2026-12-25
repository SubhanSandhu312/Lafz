/**
 * The AI keys live here and never in the app. Gemini answers first, OpenRouter is the backup.
 * Text passes through and is neither stored nor logged.
 */
const MODELS = ['gemini-flash-lite-latest', 'gemini-3.1-flash-lite']
const HEAD_START = 2500
/** Code is worth a stronger model and a longer wait. */
const DEEP = ['gemini-flash-latest', 'gemini-flash-lite-latest']

export function createAi({ keys, backupKey, backupModel = 'openrouter/free', backupUrl = 'https://openrouter.ai/api/v1', send = fetch }) {
  const rest = keys.map(() => 0)
  let turn = 0

  async function post(url, headers, body, ms) {
    try {
      const r = await send(url, { method: 'POST', headers: { 'content-type': 'application/json', ...headers }, body: JSON.stringify(body), signal: AbortSignal.timeout(ms) })
      return { code: r.status, text: await r.text() }
    } catch { return { code: 0, text: '' } }
  }

  async function gemini(model, body, ms) {
    const first = turn++
    for (let step = 0; step < keys.length; step++) {
      const slot = (first + step) % keys.length
      if (Date.now() < rest[slot]) continue
      const { code, text } = await post(`https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`, { 'x-goog-api-key': keys[slot] }, body, ms)
      if (code === 200) return geminiText(text)
      if (code === 429) rest[slot] = Date.now() + 60_000
      else if (code === 401 || code === 403 || (code === 400 && /API.KEY/i.test(text))) rest[slot] = Date.now() + 600_000
      else return null // The model is overloaded: another key will not help.
    }
    return null
  }

  async function backup({ system, user, image, deep }) {
    if (!backupKey) return null
    const content = image ? [{ type: 'text', text: user }, { type: 'image_url', image_url: { url: `data:${image.mime};base64,${image.data}` } }] : user
    const body = { model: backupModel, messages: [{ role: 'system', content: system }, { role: 'user', content }] }
    const { code, text } = await post(`${backupUrl}/chat/completions`, { authorization: `Bearer ${backupKey}` }, body, deep ? 15_000 : 30_000)
    if (code !== 200) return null
    try { return JSON.parse(text).choices[0].message.content?.trim() || null } catch { return null }
  }

  /** Returns { text, engine }, or null when everything is busy. */
  return async function ask(request) {
    if (keys.length) {
      const { system, user, json, image, deep } = request
      const models = deep ? DEEP : MODELS
      const parts = [...(image ? [{ inline_data: { mime_type: image.mime, data: image.data } }] : []), { text: user }]
      const body = {
        systemInstruction: { parts: [{ text: system }] }, contents: [{ role: 'user', parts }],
        generationConfig: { temperature: deep ? 0.2 : 0.7, ...(json ? { responseMimeType: 'application/json' } : {}) },
      }
      const ms = deep ? 30_000 : image ? 20_000 : 9_000
      // The first model gets a head start. If it is slow, the second runs beside it and the quicker answer wins.
      const one = gemini(models[0], body, ms)
      let timer
      const early = await Promise.race([one, new Promise(r => { timer = setTimeout(r, deep ? HEAD_START * 5 : image ? HEAD_START * 3 : HEAD_START, 'slow') })])
      clearTimeout(timer)
      const text = early === 'slow' ? await firstAnswer([one, gemini(models[1], body, ms)]) : early ?? await gemini(models[1], body, ms)
      if (text) return { text, engine: 'Gemini' }
    }
    const text = await backup(request)
    return text && { text, engine: 'OpenRouter backup' }
  }
}

const firstAnswer = lanes => Promise.any(lanes.map(async l => await l ?? Promise.reject())).catch(() => null)

function geminiText(raw) {
  try { return JSON.parse(raw).candidates[0].content.parts.filter(p => !p.thought).map(p => p.text ?? '').join('').trim() || null } catch { return null }
}
