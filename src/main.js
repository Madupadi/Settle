import '@fontsource/vt323'
import '@fontsource/press-start-2p'
import './style.css'
import { BUILT_IN_SAYINGS, pick } from './sayings.js'
import { showPip, isPipShowing, lastShownKey, reminderKey, msSinceDismiss } from './popup.js'
import { initScheduler, COOLDOWN_MS } from './scheduler.js'
import { spriteSVG } from './characters.js'
import { isSoundOn, setSound, unlockAudio } from './sound.js'
import { installBannerHTML, initInstallBanner } from './install.js'
import { remindersSectionHTML, initReminders, getMyReminders, markShown } from './reminders.js'

const TAGLINE =
  'Reminders that surprise you: no schedule, no robotic alerts, just the sayings and goals you care about, delivered by a cheeky little character at random.'

const app = document.querySelector('#app')
app.innerHTML = `
  <header class="hero">
    <button type="button" id="sound-btn" class="sound-toggle" aria-pressed="false"></button>
    <div class="hero-pip" aria-hidden="true">${spriteSVG('pip', 'happy')}</div>
    <h1>Nudge</h1>
    <p class="tagline">${TAGLINE}</p>
  </header>

  <section class="card">
    <button type="button" id="try-btn" class="btn btn-primary btn-big">✨ Try it now</button>
    <p id="try-status" class="hint" aria-live="polite">A pixel pal will pop in within 5 seconds.</p>
  </section>

  ${installBannerHTML()}

  <section class="card" aria-labelledby="nudge-title">
    <h2 id="nudge-title">Start Nudging</h2>
    <p class="hint left">While Nudge is open, Pip pops in at random times with one of your reminders.</p>
    <div class="range-row" id="range-row">
      <label class="field">Min gap (minutes)
        <input type="number" id="min-gap" inputmode="numeric" min="1" max="720" step="1" />
      </label>
      <label class="field">Max gap (minutes)
        <input type="number" id="max-gap" inputmode="numeric" min="1" max="720" step="1" />
      </label>
    </div>
    <label class="switch-row">
      <input type="checkbox" id="demo-speed" class="switch" />
      <span>Demo speed <small>(every 15–45 seconds)</small></span>
    </label>
    <button type="button" id="nudge-btn" class="btn btn-secondary btn-big">▶ Start Nudging</button>
    <p id="nudge-status" class="hint" aria-live="polite"></p>
    <label class="switch-row">
      <input type="checkbox" id="wake-lock" class="switch" />
      <span>Keep screen on <small>(so Pip keeps appearing)</small></span>
    </label>
    <p id="wake-status" class="hint" aria-live="polite" hidden></p>
  </section>

  ${remindersSectionHTML()}

  <section id="toast" class="toast" role="status" aria-live="polite" hidden></section>
`

const LOVED_KEY = 'nudge.loved'
const loved = new Set(JSON.parse(localStorage.getItem(LOVED_KEY) || '[]'))
// Personal reminders follow their own schedule; only Demo speed mixes active ones in early.
function reminderPool(includePersonal) {
  return [...BUILT_IN_SAYINGS, ...(includePersonal ? getMyReminders().filter((r) => !r.paused) : [])]
}

function randomReminder(includePersonal = false) {
  const pool = reminderPool(includePersonal).flatMap((r) => (loved.has(r.id) ? [r, r] : [r]))
  const choices = pool.length > 1 ? pool.filter((r) => reminderKey(r) !== lastShownKey()) : pool
  return pick(choices)
}

let toastTimer
function toast(msg) {
  const el = document.querySelector('#toast')
  el.textContent = msg
  el.hidden = false
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => (el.hidden = true), 2800)
}

function popReminder(opts = {}, includePersonal = false) {
  return showPip(randomReminder(includePersonal), {
    onDismiss: (r) => !r.builtIn && markShown(r.id),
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
    tryStatus.textContent = 'A pixel pal will pop in within 5 seconds.'
    popReminder()
  }, 1500 + Math.random() * 3000)
})

// ---------- Start Nudging ----------
const SETTINGS_KEY = 'nudge.settings'
const settings = { min: 5, max: 30, demo: false, ...JSON.parse(localStorage.getItem(SETTINGS_KEY) || '{}') }
const minInput = document.querySelector('#min-gap')
const maxInput = document.querySelector('#max-gap')
const demoInput = document.querySelector('#demo-speed')
const rangeRow = document.querySelector('#range-row')
const nudgeBtn = document.querySelector('#nudge-btn')
const nudgeStatus = document.querySelector('#nudge-status')

minInput.value = settings.min
maxInput.value = settings.max
demoInput.checked = settings.demo

function readSettings() {
  let min = Math.max(1, Math.round(Number(minInput.value) || 5))
  let max = Math.max(1, Math.round(Number(maxInput.value) || 30))
  if (min > max) [min, max] = [max, min]
  minInput.value = min
  maxInput.value = max
  settings.min = min
  settings.max = max
  settings.demo = demoInput.checked
  localStorage.setItem(SETTINGS_KEY, JSON.stringify(settings))
  rangeRow.classList.toggle('disabled', settings.demo)
  minInput.disabled = maxInput.disabled = settings.demo
}

function gapRangeMs() {
  return settings.demo ? [15000, 45000] : [settings.min * 60000, settings.max * 60000]
}

function describeRange() {
  return settings.demo ? '15–45 seconds' : `${settings.min}–${settings.max} minutes`
}

let nudging = false
let nudgeTimer = null

function scheduleNext() {
  clearTimeout(nudgeTimer)
  if (!nudging) return
  const [lo, hi] = gapRangeMs()
  nudgeTimer = setTimeout(fireNudge, lo + Math.random() * (hi - lo))
}

function fireNudge() {
  if (!nudging) return
  if (isPipShowing()) {
    nudgeTimer = setTimeout(fireNudge, 3000)
    return
  }
  const wait = settings.demo ? 0 : COOLDOWN_MS - msSinceDismiss()
  if (wait > 0) {
    nudgeTimer = setTimeout(fireNudge, wait)
    return
  }
  popReminder({ onClose: scheduleNext }, settings.demo)
}

function renderNudging() {
  nudgeBtn.textContent = nudging ? '⏸ Stop Nudging' : '▶ Start Nudging'
  nudgeBtn.classList.toggle('btn-ghost', nudging)
  nudgeBtn.classList.toggle('btn-secondary', !nudging)
  nudgeStatus.textContent = nudging
    ? `Nudging is on 👀 Pip will pop in at a random moment every ${describeRange()}. Keep this tab open.`
    : 'Pick a gap, then let Pip surprise you.'
}

function onSettingsChange() {
  readSettings()
  if (nudging) scheduleNext()
  renderNudging()
}
minInput.addEventListener('change', onSettingsChange)
maxInput.addEventListener('change', onSettingsChange)
demoInput.addEventListener('change', onSettingsChange)

nudgeBtn.addEventListener('click', () => {
  readSettings()
  nudging = !nudging
  if (nudging) scheduleNext()
  else clearTimeout(nudgeTimer)
  renderNudging()
})

readSettings()
renderNudging()

// ---------- Keep screen on (Screen Wake Lock API) ----------
const wakeInput = document.querySelector('#wake-lock')
const wakeStatus = document.querySelector('#wake-status')
let wakeLock = null

function setWakeStatus(msg) {
  wakeStatus.hidden = !msg
  wakeStatus.textContent = msg || ''
}

async function acquireWakeLock() {
  try {
    wakeLock = await navigator.wakeLock.request('screen')
    wakeLock.addEventListener('release', () => {
      wakeLock = null
    })
    setWakeStatus('☀️ Screen will stay on while Nudge is open.')
  } catch (err) {
    wakeInput.checked = false
    setWakeStatus(`Couldn't keep the screen on: ${err.message}`)
  }
}

if (!('wakeLock' in navigator)) {
  wakeInput.disabled = true
  setWakeStatus('Keep screen on isn’t supported in this browser.')
} else {
  wakeInput.addEventListener('change', async () => {
    if (wakeInput.checked) {
      await acquireWakeLock()
    } else {
      await wakeLock?.release()
      wakeLock = null
      setWakeStatus('')
    }
  })
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible' && wakeInput.checked && !wakeLock) acquireWakeLock()
  })
}

initReminders({ toast })
initScheduler()
initInstallBanner()

if ('serviceWorker' in navigator && import.meta.env.PROD) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch((err) => console.warn('Service worker failed', err))
  })
}

const soundBtn = document.querySelector('#sound-btn')
function renderSound() {
  soundBtn.textContent = isSoundOn() ? '🔊 Sound on' : '🔇 Sound off'
  soundBtn.setAttribute('aria-pressed', String(isSoundOn()))
}
soundBtn.addEventListener('click', () => {
  setSound(!isSoundOn())
  renderSound()
})
document.addEventListener('pointerdown', () => isSoundOn() && unlockAudio(), { once: true })
renderSound()
