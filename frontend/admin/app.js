import { looks } from './looks.js'

const $ = id => document.getElementById(id)
const n = new Intl.NumberFormat('en')
const date = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
const time = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit', hour12: true })
const ago = new Intl.RelativeTimeFormat('en', { numeric: 'auto' })

/** Everything users typed goes in as text, never as HTML. */
function el(tag, props = {}, ...children) {
  const e = document.createElement(tag)
  for (const [k, v] of Object.entries(props)) k in e ? e[k] = v : e.setAttribute(k, v)
  e.append(...children)
  return e
}

async function api(path, body) {
  let r
  try {
    r = await fetch(`/api/admin/${path}`, body ? { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify(body) } : {})
  } catch { throw new Error('The server cannot be reached. Check the connection and try again.') }
  const data = await r.json().catch(() => ({}))
  if (r.status === 401 && path !== 'login') show(false)
  if (!r.ok) throw Object.assign(new Error(data.error || 'Something went wrong. Please try again.'), { status: r.status })
  return data
}

function show(inside) {
  $('login').hidden = inside
  $('site').hidden = !inside
  if (!inside) { $('person').close(); $('login').querySelector('input').focus() }
}

function since(value) {
  if (!value) return '–'
  const s = (new Date(value) - Date.now()) / 1000
  if (s > -60) return 'just now'
  if (s > -3600) return ago.format(Math.round(s / 60), 'minute')
  if (s > -86400) return ago.format(Math.round(s / 3600), 'hour')
  return s > -86400 * 30 ? ago.format(Math.round(s / 86400), 'day') : date.format(new Date(value))
}

// region numbers and chart
async function summary() {
  const s = await api('summary')
  $('total').textContent = n.format(s.total)
  $('totalword').textContent = s.total === 1 ? 'person has a Lafz account' : 'people have a Lafz account'
  $('facts').replaceChildren(...[[s.newWeek, 'new this week'], [s.downloads, s.downloads === 1 ? 'download from the website' : 'downloads from the website'], [s.activeDay, 'active in the last 24 hours'], [s.activeWeek, 'active this week'], [s.logins, s.logins === 1 ? 'login in total' : 'logins in total'], [s.ai, s.ai === 1 ? 'AI answer' : 'AI answers']]
    .map(([v, label]) => el('div', {}, el('dt', { textContent: label }), el('dd', { textContent: n.format(v) }))))
  $('days').replaceChildren(...s.days.map(d => el('tr', {}, el('td', { textContent: day(d.date) }), el('td', { className: 'num', textContent: n.format(d.count) }))))
  $('looks').replaceChildren(...(s.looks.length ? s.looks.map(l => {
    const [name, bg, accent] = looks[l.look] || [l.look, '#888888', '#444444']
    const key = el('i'); key.style.background = accent
    const swatch = el('span', { className: 'swatch' }, key); swatch.style.background = bg
    return el('li', {}, swatch, el('span', { textContent: name }), el('strong', { textContent: n.format(l.count) }))
  }) : [el('li', { textContent: 'No one yet' })]))
  days = s.days
  chart()
}

let days = []
const day = iso => new Date(`${iso}T12:00:00`).toLocaleDateString('en-GB', { day: 'numeric', month: 'short' })

function chart() {
  const box = $('chart')
  const w = box.clientWidth, h = 220, foot = 26, head = 24
  if (!w || !days.length) return
  const max = Math.max(1, ...days.map(d => d.count))
  const slot = w / days.length, wide = Math.min(34, slot * .62), floor = h - foot
  const s = (tag, props, text = '') => { const e = document.createElementNS('http://www.w3.org/2000/svg', tag); for (const [k, v] of Object.entries(props)) e.setAttribute(k, v); e.textContent = text; return e }
  const svg = s('svg', { viewBox: `0 0 ${w} ${h}`, role: 'group', 'aria-label': `New accounts per day. ${days.reduce((a, d) => a + d.count, 0)} in 14 days.` })
  svg.append(s('line', { x1: 0, x2: w, y1: floor + .5, y2: floor + .5 }))
  const best = days.findLastIndex(d => d.count === max)
  days.forEach((d, i) => {
    const x = i * slot + (slot - wide) / 2, tall = (floor - head) * d.count / max, y = floor - tall, r = Math.min(4, tall)
    const hit = s('rect', { class: 'hit', x: i * slot, y: 0, width: slot, height: floor, tabindex: 0, role: 'img', 'aria-label': `${day(d.date)}: ${d.count}` })
    const tell = () => tip(`${day(d.date)}: ${n.format(d.count)} new`, Math.min(w - 60, Math.max(60, i * slot + slot / 2)), y - 6)
    hit.addEventListener('pointerenter', tell); hit.addEventListener('focus', tell)
    hit.addEventListener('pointerleave', () => tip()); hit.addEventListener('blur', () => tip())
    svg.append(hit)
    if (d.count) svg.append(s('path', { class: 'bar-mark', 'pointer-events': 'none', d: `M${x} ${floor}V${y + r}q0-${r} ${r}-${r}H${x + wide - r}q${r} 0 ${r} ${r}V${floor}z` }))
    if (d.count && i === best) svg.append(s('text', { class: 'top', x: x + wide / 2, y: y - 7, 'text-anchor': 'middle' }, n.format(d.count)))
    // Every second or third day has a date, counted back from today.
    if ((days.length - 1 - i) % (slot < 34 ? 4 : 2) === 0) svg.append(s('text', { x: i * slot + slot / 2, y: h - 6, 'text-anchor': 'middle' }, day(d.date)))
  })
  box.replaceChildren(svg, el('div', { id: 'tip', hidden: true }))
}

function tip(text, x, y) {
  const t = $('tip')
  t.hidden = !text
  if (text) { t.textContent = text; t.style.left = `${x}px`; t.style.top = `${Math.max(30, y)}px` }
}
new ResizeObserver(chart).observe($('chart'))
// endregion

// region users
let page = 0, request = 0
async function users() {
  const mine = ++request
  const q = $('q').value.trim()
  const r = await api(`users?${new URLSearchParams({ q, sort: $('sort').value, page })}`)
  if (mine !== request) return // A newer search is already on its way.
  if (page && page >= r.pages) { page = Math.max(0, r.pages - 1); return users() }
  $('users').tBodies[0].replaceChildren(...r.users.map(u => {
    const open = el('button', { textContent: u.name, onclick: e => { e.stopPropagation(); person(u) } })
    return el('tr', { onclick: () => { if (!getSelection().toString()) person(u) } },
      el('td', {}, open), el('td', { textContent: u.email, title: u.email }), el('td', { textContent: date.format(new Date(u.createdAt)) }),
      el('td', { textContent: since(u.lastSeen) }), el('td', { className: 'num', textContent: n.format(u.ai) }))
  }))
  document.querySelector('.scroll').hidden = !r.total
  $('empty').hidden = Boolean(r.total)
  $('empty').textContent = q ? `Nobody matches “${q}”.` : 'Nobody has signed up yet. Share the app, and people appear here as soon as they make an account.'
  $('pages').hidden = r.pages < 2
  $('where').textContent = `Page ${page + 1} of ${r.pages}`
  $('prev').disabled = page === 0
  $('next').disabled = page + 1 >= r.pages
}

function person(u) {
  $('person-name').textContent = u.name
  $('person-email').textContent = u.email
  $('person-facts').replaceChildren(...[
    ['Joined', time.format(new Date(u.createdAt))], ['Last active', time.format(new Date(u.lastSeen))], ['Last login', time.format(new Date(u.lastLogin))],
    ['Logins', n.format(u.logins)], ['App opened', n.format(u.opens)], ['AI uses', n.format(u.ai)],
    ['Look', looks[u.look]?.[0] || u.look || '–'], ['Phone', u.device || '–'], ['Android', u.android || '–'], ['App version', u.app || '–'],
  ].map(([k, v]) => el('div', {}, el('dt', { textContent: k }), el('dd', { textContent: v }))))
  $('reset-sure').hidden = true
  $('reset-ask').hidden = false
  $('reset-done').replaceChildren()
  $('reset-yes').onclick = async () => {
    $('reset-yes').disabled = true
    try {
      const { password } = await api(`users/${u.id}/password`, {})
      $('reset-done').replaceChildren(`New password for ${u.name}. It is shown only now:`, el('code', { textContent: password }), 'They can change it in the app under You, Account.')
      $('reset-sure').hidden = true
    } catch (e) { $('reset-done').textContent = e.message }
    $('reset-yes').disabled = false
  }
  $('person').showModal()
}
// endregion

async function load() {
  $('trouble').textContent = ''
  try { await Promise.all([summary(), users()]); return true } catch (e) {
    if (e.status !== 401) { show(true); $('trouble').textContent = e.message }
    return false
  }
}
const quietly = f => f().catch(e => { if (e.status !== 401) $('trouble').textContent = e.message })

$('login').querySelector('form').addEventListener('submit', async e => {
  e.preventDefault()
  const form = e.target, button = form.querySelector('button'), error = form.querySelector('.error')
  error.textContent = ''; button.disabled = true
  try {
    await api('login', Object.fromEntries(new FormData(form)))
    form.reset(); show(true); await load()
  } catch (x) { error.textContent = x.message }
  button.disabled = false
})
$('logout').onclick = async () => { await api('logout', {}).catch(() => {}); show(false) }
$('refresh').onclick = load
$('sort').onchange = () => { page = 0; quietly(users) }
let typing
$('q').oninput = () => { clearTimeout(typing); typing = setTimeout(() => { page = 0; quietly(users) }, 250) }
$('prev').onclick = () => { page--; quietly(users) }
$('next').onclick = () => { page++; quietly(users) }
$('reset-ask').onclick = () => { $('reset-ask').hidden = true; $('reset-sure').hidden = false }
$('reset-no').onclick = () => { $('reset-ask').hidden = false; $('reset-sure').hidden = true }
$('person-close').onclick = () => $('person').close()
$('person').addEventListener('click', e => { if (e.target === $('person')) $('person').close() })

if (await load()) show(true)
