import './style.css'
import { BUILT_IN_SAYINGS, pick } from './sayings.js'
import { pipSVG, showPip, isPipShowing } from './pip.js'

const TAGLINE =
  'Reminders that surprise you: no schedule, no robotic alerts, just the sayings and goals you care about, delivered by a cheeky little character at random.'

const app = document.querySelector('#app')
app.innerHTML = `
  <header class="hero">
    <div class="hero-pip" aria-hidden="true">${pipSVG('happy')}</div>
    <h1>Nudge</h1>
    <p class="tagline">${TAGLINE}</p>
  </header>

  <section class="card">
    <button type="button" id="try-btn" class="btn btn-primary btn-big">✨ Try it now</button>
    <p id="try-status" class="hint" aria-live="polite">Pip will pop in within 5 seconds.</p>
  </section>

  <section id="toast" class="toast" role="status" aria-live="polite" hidden></section>
`

const LOVED_KEY = 'nudge.loved'
const loved = new Set(JSON.parse(localStorage.getItem(LOVED_KEY) || '[]'))
let lastId = null

export function allReminders() {
  return BUILT_IN_SAYINGS
}

function randomReminder() {
  const pool = allReminders().flatMap((r) => (loved.has(r.id) ? [r, r] : [r]))
  const choices = pool.length > 1 ? pool.filter((r) => r.id !== lastId) : pool
  const r = pick(choices)
  lastId = r.id
  return r
}

let toastTimer
export function toast(msg) {
  const el = document.querySelector('#toast')
  el.textContent = msg
  el.hidden = false
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => (el.hidden = true), 2800)
}

export function popReminder(opts = {}) {
  showPip(randomReminder(), {
    onLove: (r) => {
      loved.add(r.id)
      localStorage.setItem(LOVED_KEY, JSON.stringify([...loved]))
      toast('💛 Pip will bring that one back more often.')
    },
    ...opts,
  })
}

const tryBtn = document.querySelector('#try-btn')
const tryStatus = document.querySelector('#try-status')
let tryTimer = null
tryBtn.addEventListener('click', () => {
  if (tryTimer || isPipShowing()) return
  tryBtn.disabled = true
  tryStatus.textContent = 'Shh… Pip is sneaking in 👀'
  tryTimer = setTimeout(() => {
    tryTimer = null
    tryBtn.disabled = false
    tryStatus.textContent = 'Pip will pop in within 5 seconds.'
    popReminder()
  }, 1500 + Math.random() * 3000)
})
