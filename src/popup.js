import { spriteSVG, resolveCharacter, characterName, EXPRESSIONS } from './characters.js'
import { PIP_LINES, PIP_POKES, GOODBYES, pick } from './sayings.js'
import { blip } from './sound.js'

const SIZE = 96
const POKE_AFTER_MS = 10000
const TYPE_MS = 38
const EDGES = ['top', 'bottom', 'left', 'right']
const reducedMotion = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches
const rand = (lo, hi) => lo + Math.random() * Math.max(0, hi - lo)

let active = null
let lastKey = null
const DISMISS_KEY = 'nudge.lastDismissAt'

export const reminderKey = (r) => r.id ?? r.text
export const lastShownKey = () => lastKey
export const msSinceDismiss = () => Date.now() - Number(localStorage.getItem(DISMISS_KEY) || 0)

export function isPipShowing() {
  return active !== null
}

export function dismissPip(reason = 'code') {
  active?.dismiss(reason)
}

function placeBubble(layer, sprite, bubble) {
  const vw = window.innerWidth
  const vh = window.innerHeight
  const bw = Math.min(vw - 24, 360)
  bubble.style.width = `${bw}px`
  const bh = bubble.offsetHeight
  const x = Math.round(rand(10, vw - SIZE - 10))
  const belowRange = [16, vh - SIZE - bh - 28]
  const aboveRange = [bh + 28, vh - SIZE - 20]
  const canBelow = belowRange[1] >= belowRange[0]
  const canAbove = aboveRange[1] >= aboveRange[0]
  let below = canBelow && (!canAbove || Math.random() < 0.5)
  let y
  if (below) y = rand(...belowRange)
  else if (canAbove) y = rand(...aboveRange)
  else {
    below = false
    y = vh - SIZE - 16
    bubble.style.maxHeight = `${Math.max(160, y - 24)}px`
  }
  y = Math.round(y)
  sprite.style.left = `${x}px`
  sprite.style.top = `${y}px`
  const left = Math.min(Math.max(12, x + SIZE / 2 - bw / 2), vw - bw - 12)
  bubble.style.left = `${left}px`
  if (below) bubble.style.top = `${y + SIZE + 14}px`
  else bubble.style.bottom = `${vh - y + 14}px`
  bubble.classList.add(below ? 'tail-up' : 'tail-down')
  bubble.style.setProperty('--tail-x', `${Math.min(Math.max(22, x + SIZE / 2 - left), bw - 22)}px`)
  return { x, y, vw, vh }
}

function entrance(sprite, { x, y, vw, vh }) {
  const edge = pick(EDGES)
  let dx = 0
  let dy = 0
  if (edge === 'top') dy = -(y + SIZE + 20)
  if (edge === 'bottom') dy = vh - y + 20
  if (edge === 'left') dx = -(x + SIZE + 20)
  if (edge === 'right') dx = vw - x + 20
  const hops = 4
  const frames = []
  for (let i = 0; i <= hops; i++) {
    const f = 1 - i / hops
    frames.push({ transform: `translate(${dx * f}px, ${dy * f}px)`, easing: 'steps(3, end)' })
    if (i < hops) {
      const m = 1 - (i + 0.5) / hops
      frames.push({ transform: `translate(${dx * m}px, ${dy * m - 30}px)`, easing: 'steps(3, end)' })
    }
  }
  const duration = reducedMotion() ? 1 : 900
  const anim = sprite.animate(frames, { duration, fill: 'backwards' })
  return anim.finished.then(() =>
    sprite.animate(
      [
        { transform: 'scale(1.18, 0.82)', transformOrigin: '50% 100%' },
        { transform: 'translateY(-14px) scale(0.92, 1.12)', transformOrigin: '50% 100%' },
        { transform: 'translateY(0) scale(1.06, 0.94)', transformOrigin: '50% 100%' },
        { transform: 'none', transformOrigin: '50% 100%' },
      ],
      { duration: reducedMotion() ? 1 : 420, easing: 'steps(4, end)' },
    ).finished,
  )
}

function poof(sprite) {
  sprite.querySelector('.sprite-svg')?.remove()
  const colors = ['#ffffff', '#ffe27a', '#ff9fb8', '#b9a6f2']
  for (let i = 0; i < 10; i++) {
    const p = document.createElement('span')
    p.className = 'poof-px'
    p.style.background = colors[i % colors.length]
    sprite.appendChild(p)
    const a = (Math.PI * 2 * i) / 10
    const r = 34 + Math.random() * 18
    p.animate(
      [
        { transform: 'translate(0, 0) scale(1.4)', opacity: 1 },
        { transform: `translate(${Math.cos(a) * r}px, ${Math.sin(a) * r}px) scale(0.6)`, opacity: 0 },
      ],
      { duration: 520, easing: 'steps(5, end)', fill: 'forwards' },
    )
  }
}

/**
 * Shows a character with a reminder. Returns false if one is already on screen.
 * reminder: { text, category, character }
 */
export function showPip(reminder, { onLove, onNotNow, onDismiss, onClose } = {}) {
  if (active) return false
  const charId = resolveCharacter(reminder.character)
  const name = characterName(charId)
  let expr = 'happy'

  const layer = document.createElement('div')
  layer.className = 'pip-layer'
  layer.innerHTML = `
    <button type="button" class="sprite" aria-label="Tap ${name} to send it away">${spriteSVG(charId, expr)}</button>
    <div class="bubble" role="dialog" aria-label="A reminder from ${name}">
      <button type="button" class="bubble-x" data-act="close" aria-label="Dismiss reminder">✕</button>
      <p class="pip-line"><span class="pip-name"></span> <span class="pip-say"></span></p>
      <p class="reminder-text" aria-live="polite"><span class="typed"></span><span class="ghost" aria-hidden="true"></span></p>
      <div class="bubble-foot">
        <span class="tag"></span>
        <div class="bubble-actions">
          <button type="button" class="btn btn-love btn-small" data-act="love">💛 Love this</button>
          <button type="button" class="btn btn-ghost btn-small" data-act="notnow">Not now</button>
        </div>
      </div>
    </div>`
  const sprite = layer.querySelector('.sprite')
  const bubble = layer.querySelector('.bubble')
  const say = layer.querySelector('.pip-say')
  const typed = layer.querySelector('.typed')
  const ghost = layer.querySelector('.ghost')
  layer.querySelector('.pip-name').textContent = `${name}:`
  say.textContent = pick(PIP_LINES)
  ghost.textContent = reminder.text
  layer.querySelector('.tag').textContent = reminder.category || 'reminder'

  const timers = []
  const later = (fn, ms) => timers.push(setTimeout(fn, ms))
  const setExpr = (e) => {
    expr = e
    const svg = sprite.querySelector('.sprite-svg')
    if (svg) svg.outerHTML = spriteSVG(charId, e)
  }

  let typingDone = false
  const finishTyping = () => {
    typingDone = true
    typed.textContent = reminder.text
    ghost.textContent = ''
  }
  const typeNext = (i) => {
    if (typingDone || !active || active.leaving) return
    if (i >= reminder.text.length) return finishTyping()
    typed.textContent = reminder.text.slice(0, i + 1)
    ghost.textContent = reminder.text.slice(i + 1)
    if (reminder.text[i].trim()) blip()
    later(() => typeNext(i + 1), TYPE_MS)
  }

  const keyHandler = (ev) => {
    if (ev.key === 'Escape') dismiss('esc')
  }

  function dismiss(reason) {
    if (!active || active.leaving) return
    active.leaving = true
    lastKey = reminderKey(reminder)
    localStorage.setItem(DISMISS_KEY, String(Date.now()))
    timers.forEach(clearTimeout)
    clearInterval(exprTimer)
    document.removeEventListener('keydown', keyHandler)
    sprite.getAnimations().forEach((a) => a.cancel())
    onDismiss?.(reminder, reason)
    poof(sprite)
    say.textContent = ''
    typed.textContent = reason === 'love' ? 'Yay! I’ll bring that one back.' : pick(GOODBYES)
    ghost.textContent = ''
    bubble.classList.add('goodbye')
    setTimeout(() => {
      bubble.classList.add('leaving')
      setTimeout(() => {
        layer.remove()
        active = null
        onClose?.(reminder, reason)
      }, 280)
    }, 900)
  }

  sprite.addEventListener('click', () => dismiss('tap'))
  bubble.addEventListener('click', (ev) => {
    const act = ev.target.closest('[data-act]')?.dataset.act
    if (act === 'love') {
      onLove?.(reminder)
      dismiss('love')
    } else if (act === 'notnow') {
      onNotNow?.(reminder)
      dismiss('notnow')
    } else if (act === 'close') {
      dismiss('close')
    } else if (!typingDone) {
      finishTyping()
    }
  })
  document.addEventListener('keydown', keyHandler)

  document.body.appendChild(layer)
  const pos = placeBubble(layer, sprite, bubble)
  const exprTimer = setInterval(() => setExpr(pick(EXPRESSIONS.filter((e) => e !== expr))), 2600)
  active = { dismiss, leaving: false }

  entrance(sprite, pos).then(() => {
    if (!active || active.leaving) return
    bubble.classList.add('show')
    later(() => typeNext(0), 220)
    later(() => {
      if (!active || active.leaving) return
      say.textContent = pick(PIP_POKES)
      setExpr('surprised')
      sprite.animate(
        [
          { transform: 'rotate(0)' },
          { transform: 'rotate(-12deg)' },
          { transform: 'rotate(12deg)' },
          { transform: 'rotate(-8deg)' },
          { transform: 'rotate(8deg)' },
          { transform: 'translate(0, -12px) scale(1.15)' },
          { transform: 'none' },
        ],
        { duration: 900, easing: 'steps(7, end)' },
      )
      const ring = document.createElement('span')
      ring.className = 'poke-ring'
      ring.style.left = `${pos.x + SIZE / 2}px`
      ring.style.top = `${pos.y + SIZE / 2}px`
      layer.appendChild(ring)
      later(() => ring.remove(), 900)
    }, POKE_AFTER_MS)
  })
  sprite.focus({ preventScroll: true })
  return true
}
