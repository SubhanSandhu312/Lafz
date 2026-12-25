import { looks } from '/looks.js'

const $ = (q, at = document) => at.querySelector(q)
const all = (q, at = document) => [...at.querySelectorAll(q)]
const make = (tag, more = {}, ...inside) => { const e = Object.assign(document.createElement(tag), more); e.append(...inside); return e }
const calm = matchMedia('(prefers-reduced-motion: reduce)').matches

// region looks
const root = document.documentElement
function wear(id) {
  const look = looks.find(l => l.id === id) || looks.find(l => l.id === 'truckart')
  root.dataset.look = look.id
  $('meta[name=theme-color]').content = look.bg
  all('[data-name]').forEach(e => { e.textContent = look.name })
  all('.rack button').forEach(b => b.setAttribute('aria-pressed', b.dataset.id === look.id))
  try { localStorage.look = look.id } catch { /* private window */ }
}
$('.rack')?.append(...looks.map(l => {
  const b = make('button', { type: 'button' },
    make('img', { src: `/img/looks/${l.id}.webp`, width: 822, height: 540, alt: '', loading: 'lazy', decoding: 'async' }), make('span', { textContent: l.name }))
  b.dataset.id = l.id
  b.onclick = () => wear(l.id)
  return b
}))
let kept; try { kept = localStorage.look } catch { /* private window */ }
wear(kept)
// endregion

// region the newest version
fetch('/api/version').then(r => r.ok ? r.json() : null).then(v => {
  if (!v?.name) return
  all('[data-version]').forEach(e => { e.textContent = `Version ${v.name}, ${(v.size / 1048576).toFixed(1)} MB, for Android 8 and newer` })
  const list = $('.releases')
  if (!list) return
  const day = d => new Date(d).toLocaleDateString('en-GB', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'UTC' })
  list.replaceChildren(...[v, ...(v.history || [])].map(r => make('li', {},
    make('div', {}, make('h2', { textContent: r.name }), make('time', { dateTime: r.date, textContent: day(r.date) })),
    make('ul', {}, ...r.notes.map(n => make('li', { textContent: n }))))))
}).catch(() => { /* The page also reads well without it. */ })
// endregion

// region keys
const draw = {
  Shift: 'M12 4l-8 8h5v7h6v-7h5z', Delete: 'M9 5h11v14H9l-6-7zM12 9.5l5 5M17 9.5l-5 5', Language: 'M12 3a9 9 0 100 18 9 9 0 000-18M3 12h18M12 3c5 5 5 13 0 18M12 3c-5 5-5 13 0 18',
  Emoji: 'M12 3a9 9 0 100 18 9 9 0 000-18M8.5 14.5c2 2.4 5 2.4 7 0M9 9.5v.01M15 9.5v.01', Enter: 'M19 6v6a2 2 0 01-2 2H5M9 10l-4 4 4 4',
}
const names = { Shift: 'Shift', Delete: 'Delete', Language: 'Change language', Emoji: 'Emoji', Enter: 'Enter', Symbols: 'Symbols', Space: 'Space' }
const letters = row => [...row].map(t => ({ id: t, t, w: 1 }))
const act = (a, w) => ({ id: '@' + a, act: a, w })
const last = (urdu, space) => [act('Symbols', 1.4), { id: ',', t: urdu ? '،' : ',', w: 1 }, act('Language', 1.05), { ...act('Space', 3.7), t: space }, { id: '.', t: urdu ? '۔' : '.', w: 1 }, act('Emoji', 1.05), act('Enter', 1.6)]
const pages = {
  en: () => [letters('qwertyuiop'), letters('asdfghjkl'), [act('Shift', 1.5), ...letters('zxcvbnm'), act('Delete', 1.5)], last(false, 'English, Roman Urdu')],
  ur: () => [letters('قوعرتےءیہپ'), letters('اسدفگحجکلھ'), [...letters('زشچطخبنمں'), act('Delete', 1.3)], last(true, 'اردو')],
  no: () => [letters('1234567890'), ['@', '#', 'Rs', '&', '_', '-', '+', '(', ')', '/'].map(t => ({ id: t, t, w: 1 })), [act('Shift', 1.5), ...letters(`*"':;!?`), act('Delete', 1.5)], last(false, 'English, Roman Urdu')],
}

function lay(box, rows, { upper = false, urdu = false, tab = -1 } = {}) {
  box.replaceChildren(...rows.map((row, r) => {
    const units = row.reduce((n, k) => n + k.w, 0), pad = r < 3 && units < 10 ? (10 - units) / 2 : 0
    const line = make('div', { className: 'row' })
    const spacer = () => { const i = make('i'); i.style.flexGrow = pad; return i }
    if (urdu) line.dir = 'rtl'
    if (pad) line.append(spacer())
    row.forEach((k, i) => {
      const shown = k.act === 'Symbols' ? '?123' : k.act === 'Space' ? k.t : k.t && upper ? k.t.toUpperCase() : k.t
      const b = make('button', { type: 'button', tabIndex: tab, className: 'key' + (k.act === 'Enter' ? ' enter' : k.act === 'Space' ? ' wideKey small' : k.act ? ' side' : '') + (k.act === 'Symbols' ? ' small' : '') })
      b.dataset.id = k.id
      b.dataset.pop = shown || ''
      b.style.flexGrow = k.w
      b.setAttribute('aria-label', names[k.act] || shown)
      const face = make('span')
      if (draw[k.act]) face.innerHTML = `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="${draw[k.act]}"/></svg>`
      else face.textContent = shown
      if (urdu && k.t) b.lang = 'ur'
      b.append(face)
      if (r === 0 && !urdu && /[a-z]/.test(k.id)) b.append(make('small', { textContent: (i + 1) % 10, ariaHidden: 'true' }))
      line.append(b)
    })
    if (pad) line.append(spacer())
    return line
  }))
}
// endregion

// region the keyboard you can type on
const text = $('#text')
if (text) {
  const box = $('#keys'), say = $('.say'), strip = $('.strip')
  const start = 'sir i am not come today because i am ill'
  const ready = {
    Polite: 'Dear Sir, I will not be able to come today because I am unwell.',
    'Fix mistakes': 'Sir, I am not coming today because I am ill.',
    Shorter: 'Sir, I am unwell and cannot come today.',
    'Roman Urdu': 'Sir, aaj meri tabiyat theek nahin, is liye aana mumkin nahin.',
    Urdu: 'سر، آج میری طبیعت ٹھیک نہیں، اس لیے آنا ممکن نہیں۔',
  }
  let page = 'en', upper = false, before = null, busy = true
  const redraw = () => lay(box, pages[page](), { upper, urdu: page === 'ur' })
  const fit = () => { text.dir = /[\u0600-\u06ff]/.test(text.value) ? 'rtl' : 'ltr' }
  const tell = (words, label, then) => { say.replaceChildren(words); if (label) { const b = make('button', { type: 'button', textContent: label }); b.onclick = then; say.append(' ', b) } }
  const put = (value, words, label, then) => {
    text.value = value; fit()
    text.classList.remove('fresh'); void text.offsetWidth; text.classList.add('fresh')
    tell(words, label, then)
  }
  const flash = (id, ms = 110) => { const k = all('.key', box).find(b => b.dataset.id === id); if (k) { k.classList.add('down'); setTimeout(() => k.classList.remove('down'), ms) } }

  function insert(t) {
    const { selectionStart: a, selectionEnd: b, value: v } = text
    if (v.length - (b - a) + t.length > text.maxLength) return
    text.setRangeText(t, a, b, 'end'); fit(); say.textContent = ''
  }
  function press(id) {
    if (id === '@Delete') { const a = text.selectionStart, b = text.selectionEnd; if (a !== b || a) text.setRangeText('', a === b ? a - 1 : a, b, 'end'); fit() }
    else if (id === '@Space') insert(' ')
    else if (id === '@Shift') { if (page === 'no') return; upper = !upper; return redraw() }
    else if (id === '@Symbols') { page = page === 'no' ? 'en' : 'no'; return redraw() }
    else if (id === '@Language') { page = page === 'ur' ? 'en' : 'ur'; upper = false; return redraw() }
    else if (id === '@Emoji') insert('🙂')
    else if (id === '@Enter') { if (text.value.trim()) put('', 'Sent. Type another one, or', 'use the example', example) }
    else { insert(page === 'ur' && id === ',' ? '،' : page === 'ur' && id === '.' ? '۔' : upper ? id.toUpperCase() : id); if (upper) { upper = false; redraw() } }
  }
  function example() { before = null; put(start, 'Tap a tool above the keys.') }
  function use(tool) {
    const known = text.value.trim() === start || Object.values(ready).includes(text.value.trim())
    all('button', strip).forEach(b => b.toggleAttribute('data-hot', b.textContent === tool))
    if (!known) return tell('Here the tools know one example only. In the app they work on anything you type.', 'Use the example', example)
    before = start
    put(ready[tool], `${tool}, in the box you were typing in.`, 'Undo', () => { put(before, 'Tap a tool above the keys.'); all('button', strip).forEach(b => b.removeAttribute('data-hot')) })
  }

  box.addEventListener('pointerdown', e => {
    const k = e.target.closest('.key')
    if (!k) return
    e.preventDefault() // The text box keeps its cursor.
    mine(); flash(k.dataset.id); press(k.dataset.id)
  })
  // Screen readers press buttons without a pointer.
  box.addEventListener('click', e => { const k = e.target.closest('.key'); if (k && e.detail === 0) { mine(); press(k.dataset.id) } })
  text.addEventListener('keydown', e => { mine(); flash({ Backspace: '@Delete', Enter: '@Enter', ' ': '@Space', Shift: '@Shift' }[e.key] || e.key.toLowerCase()); if (e.key === 'Enter') { e.preventDefault(); press('@Enter') } })
  text.addEventListener('input', () => { fit(); say.textContent = '' })
  text.addEventListener('pointerdown', mine)
  $('.chat').addEventListener('submit', e => e.preventDefault())

  strip.append(...Object.keys(ready).map(t => { const b = make('button', { type: 'button', textContent: t }); b.onclick = () => { mine(); use(t) }; return b }))
  const next = make('button', { type: 'button', className: 'look', textContent: 'Next look' })
  next.onclick = () => { mine(); wear(looks[(looks.findIndex(l => l.id === root.dataset.look) + 1) % looks.length].id) }
  strip.append(next)

  // It shows itself once. The first touch hands it over.
  function mine() { busy = false }
  const wait = ms => new Promise(go => setTimeout(go, ms))
  async function show() {
    if (calm) return tell('Tap a tool above the keys.')
    text.value = ''
    for (const c of start) { if (!busy) break; text.value += c; flash(c === ' ' ? '@Space' : c, 90); await wait(c === ' ' ? 70 : 48) }
    if (!busy) { if (start.startsWith(text.value)) text.value = start; return }
    await wait(700)
    if (busy) use('Polite')
  }
  redraw(); show()
}
// endregion

// region the keyboard you can rearrange
const bench = $('#bench')
if (bench) {
  const knobs = $('.knobs'), note = $('.note'), pick = $('.pick')
  let swaps = [], widths = {}, held = null
  const label = id => ({ '@Space': 'Space', '@Shift': 'Shift', '@Delete': 'Delete', '@Language': 'The globe', '@Emoji': 'Emoji', '@Enter': 'Enter', '@Symbols': '?123', ',': 'The comma', '.': 'The full stop' })[id] || id.toUpperCase()
  function redraw(focus) {
    const rows = pages.en()
    const at = id => { for (const row of rows) { const i = row.findIndex(k => k.id === id); if (i >= 0) return [row, i] } }
    for (const [a, b] of swaps) { const [ra, i] = at(a), [rb, j] = at(b); const ka = ra[i], kb = rb[j]; ra[i] = { ...kb, w: ka.act === 'Space' ? kb.w : ka.w }; rb[j] = { ...ka, w: kb.act === 'Space' ? ka.w : kb.w }; if (ka.act === 'Space' || kb.act === 'Space') { ra[i].w = kb.w; rb[j].w = ka.w } }
    rows.flat().forEach(k => { k.w *= widths[k.id] || 1 })
    lay(bench, rows, { tab: -1 })
    const keys = all('.key', bench)
    keys.forEach(k => { k.classList.toggle('on', k.dataset.id === held); k.setAttribute('aria-pressed', k.dataset.id === held) })
    const first = keys.find(k => k.dataset.id === (focus || held)) || keys[0]
    first.tabIndex = 0
    if (focus) first.focus({ preventScroll: true })
    pick.hidden = !held
  }
  bench.addEventListener('click', e => {
    const id = e.target.closest('.key')?.dataset.id
    if (!id) return
    if (!held) { held = id; note.textContent = `${label(id)} is picked up. Tap another key to swap them.` }
    else if (held === id) { held = null; note.textContent = 'Tap a key to begin.' }
    else { swaps.push([held, id]); note.textContent = `${label(held)} and ${label(id)} traded places.`; held = null }
    redraw(id)
  })
  bench.addEventListener('keydown', e => {
    const keys = all('.key', bench), i = keys.indexOf(document.activeElement), step = { ArrowRight: 1, ArrowLeft: -1, ArrowDown: 10, ArrowUp: -10 }[e.key]
    if (!step || i < 0) return
    e.preventDefault()
    const to = keys[Math.min(keys.length - 1, Math.max(0, i + step))]
    keys[i].tabIndex = -1; to.tabIndex = 0; to.focus()
  })
  knobs.addEventListener('click', e => {
    const what = e.target.dataset.do
    if (what === 'normal') { swaps = []; widths = {}; held = null; $('#tall').value = 100; $('#round').value = 9; size(); note.textContent = 'Back to normal.' }
    else if (what && held) { widths[held] = Math.min(2.2, Math.max(.6, (widths[held] || 1) + (what === 'wide' ? .2 : -.2))); note.textContent = `${label(held)} is ${Math.round(widths[held] * 100)}% wide.` }
    if (what) redraw()
  })
  const size = () => { bench.style.setProperty('--tall', $('#tall').value / 100); bench.style.setProperty('--round', $('#round').value + 'px') }
  $('#tall').oninput = $('#round').oninput = size
  redraw()
}
// endregion
