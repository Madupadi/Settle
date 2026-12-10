import { PIP_LINES, PIP_POKES, pick } from './sayings.js'

export const EXPRESSIONS = ['happy', 'smug', 'sleepy', 'surprised']
const EDGES = ['top', 'bottom', 'left', 'right']
const POKE_AFTER_MS = 10000

function eyes(expr) {
  const open = (cx, r, pr) => `
    <circle cx="${cx}" cy="56" r="${r}" fill="#fff"/>
    <circle class="pupil" cx="${cx + 1}" cy="58" r="${pr}" fill="#2b2238"/>
    <circle cx="${cx + 4}" cy="53" r="${pr / 2.6}" fill="#fff"/>`
  if (expr === 'sleepy') {
    return `
      <path d="M33 58 q9 7 18 0" stroke="#2b2238" stroke-width="4" fill="none" stroke-linecap="round"/>
      <path d="M69 58 q9 7 18 0" stroke="#2b2238" stroke-width="4" fill="none" stroke-linecap="round"/>
      <text x="92" y="30" font-size="16" font-weight="700" fill="#7a6aa8" font-family="sans-serif">z</text>
      <text x="102" y="18" font-size="11" font-weight="700" fill="#7a6aa8" font-family="sans-serif">z</text>`
  }
  if (expr === 'surprised') return open(42, 15, 5) + open(78, 15, 5)
  if (expr === 'smug') {
    return (
      open(42, 12, 7) +
      open(78, 12, 7) +
      `<path d="M28 54 h28 v-14 h-28z M64 54 h28 v-14 h-28z" fill="#ffb8c9"/>
       <path d="M30 54 h24 M66 54 h24" stroke="#2b2238" stroke-width="3.5" stroke-linecap="round"/>`
    )
  }
  return open(42, 13, 7) + open(78, 13, 7)
}

function mouth(expr) {
  switch (expr) {
    case 'smug':
      return '<path d="M50 80 q12 6 22 -4" stroke="#2b2238" stroke-width="4" fill="none" stroke-linecap="round"/>'
    case 'sleepy':
      return '<ellipse cx="60" cy="82" rx="4" ry="3" fill="#2b2238"/>'
    case 'surprised':
      return '<ellipse cx="60" cy="84" rx="7" ry="9" fill="#2b2238"/><ellipse cx="60" cy="88" rx="4" ry="3" fill="#ff7a93"/>'
    default:
      return '<path d="M48 78 q12 14 24 0" stroke="#2b2238" stroke-width="4" fill="#ff7a93" stroke-linecap="round" stroke-linejoin="round"/>'
  }
}

export function pipSVG(expr = 'happy') {
  return `
  <svg class="pip-svg" viewBox="0 0 120 120" role="img" aria-label="Pip looks ${expr}">
    <defs>
      <radialGradient id="pipBody" cx="40%" cy="35%" r="70%">
        <stop offset="0%" stop-color="#ffd1dc"/>
        <stop offset="100%" stop-color="#ff9fb8"/>
      </radialGradient>
    </defs>
    <ellipse cx="60" cy="112" rx="34" ry="5" fill="#000" opacity=".08"/>
    <path d="M60 14 C92 14 108 40 108 66 C108 94 88 108 60 108 C32 108 12 94 12 66 C12 40 28 14 60 14 Z" fill="url(#pipBody)"/>
    <path d="M60 14 q4 -10 12 -8" stroke="#ff9fb8" stroke-width="5" fill="none" stroke-linecap="round"/>
    <ellipse cx="45" cy="30" rx="12" ry="6" fill="#fff" opacity=".45"/>
    ${eyes(expr)}
    <ellipse cx="27" cy="74" rx="8" ry="5" fill="#ff7a93" opacity=".45"/>
    <ellipse cx="93" cy="74" rx="8" ry="5" fill="#ff7a93" opacity=".45"/>
    ${mouth(expr)}
  </svg>`
}

let active = null

export function isPipShowing() {
  return active !== null
}

export function dismissPip() {
  if (!active) return
  const { layer, timers, onClose, keyHandler } = active
  active = null
  timers.forEach(clearTimeout)
  timers.forEach(clearInterval)
  document.removeEventListener('keydown', keyHandler)
  layer.classList.add('leaving')
  setTimeout(() => layer.remove(), 350)
  onClose?.()
}

export function showPip(reminder, { onLove, onNotNow, onClose } = {}) {
  dismissPip()
  const edge = pick(EDGES)
  let expr = pick(EXPRESSIONS)

  const layer = document.createElement('div')
  layer.className = 'pip-layer'
  layer.setAttribute('role', 'dialog')
  layer.setAttribute('aria-label', 'A reminder from Pip')
  layer.innerHTML = `
    <div class="pip-stage edge-${edge}">
      <div class="bubble">
        <p class="pip-line"></p>
        <p class="reminder-text"></p>
        <span class="tag"></span>
        <div class="bubble-actions">
          <button type="button" class="btn btn-love" data-act="love">💛 Love this</button>
          <button type="button" class="btn btn-ghost" data-act="notnow">Not now</button>
        </div>
      </div>
      <div class="pip-body">${pipSVG(expr)}</div>
    </div>
    <p class="tap-hint">Tap anywhere to dismiss</p>`
  layer.querySelector('.pip-line').textContent = pick(PIP_LINES)
  layer.querySelector('.reminder-text').textContent = reminder.text
  layer.querySelector('.tag').textContent = reminder.category || 'reminder'

  const body = layer.querySelector('.pip-body')
  const setExpr = (e) => {
    expr = e
    body.innerHTML = pipSVG(e)
  }

  layer.addEventListener('click', (ev) => {
    const act = ev.target.closest('[data-act]')?.dataset.act
    if (act === 'love') onLove?.(reminder)
    if (act === 'notnow') onNotNow?.(reminder)
    dismissPip()
  })

  const keyHandler = (ev) => {
    if (ev.key === 'Escape') dismissPip()
  }
  document.addEventListener('keydown', keyHandler)

  const timers = []
  timers.push(
    setInterval(() => {
      setExpr(pick(EXPRESSIONS.filter((e) => e !== expr)))
    }, 2600),
  )
  timers.push(
    setTimeout(() => {
      if (!active || active.layer !== layer) return
      layer.querySelector('.pip-line').textContent = pick(PIP_POKES)
      setExpr('surprised')
      const stage = layer.querySelector('.pip-stage')
      stage.classList.remove('poke')
      void stage.offsetWidth
      stage.classList.add('poke')
    }, POKE_AFTER_MS),
  )

  document.body.appendChild(layer)
  active = { layer, timers, onClose, keyHandler }
  layer.querySelector('[data-act="love"]').focus({ preventScroll: true })
}
