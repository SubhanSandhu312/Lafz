/**
 * The newest version of the app, read from the newest release on GitHub. Publishing a release is all it takes:
 * the website and every phone see it a few minutes later, without a new deployment.
 */
const FRESH = 5 * 60_000

export function createLatest({ from = 'https://github.com/SubhanSandhu312/Lafz/releases', send = fetch, clock = Date.now } = {}) {
  let known = null, at = -Infinity, asking = null

  /** Only a complete description whose file really belongs to these releases is passed on. */
  function read(v) {
    const text = (x, max) => typeof x === 'string' ? x.slice(0, max) : ''
    if (!Number.isInteger(v?.code) || !text(v.name, 20) || !/^[0-9a-f]{64}$/.test(v.sha256) || !String(v.apk).startsWith(`${from}/download/`)) return null
    const notes = list => (Array.isArray(list) ? list : []).slice(0, 12).map(n => text(n, 200)).filter(Boolean)
    return {
      code: v.code, name: text(v.name, 20), date: text(v.date, 20), notes: notes(v.notes), apk: v.apk, sha256: v.sha256, size: Number(v.size) || 0,
      history: (Array.isArray(v.history) ? v.history : []).slice(0, 30).map(h => ({ name: text(h.name, 20), date: text(h.date, 20), notes: notes(h.notes) })),
    }
  }

  async function ask() {
    try {
      const r = await send(`${from}/latest/download/version.json`, { signal: AbortSignal.timeout(6000) })
      const next = r.ok ? read(await r.json()) : null
      if (next) known = next
    } catch { /* GitHub is away: the last known version stays. */ }
    at = clock()
    asking = null
    return known
  }

  return async function latest() {
    if (clock() - at < FRESH) return known
    asking ??= ask()
    return known ?? asking
  }
}
