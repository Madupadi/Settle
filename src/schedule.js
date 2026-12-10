// Schedule rules for personal reminders, evaluated in the device's local time.
export const FREQUENCIES = {
  few_daily: 'A few times a day',
  daily: 'Once a day',
  weekly: 'Once a week',
  days: 'On chosen days',
}
export const DAY_NAMES = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat']

const STEP = 5
const DAY_MS = 86400000

export const toMinutes = (t) => {
  if (!t) return null
  const [h, m] = String(t).split(':').map(Number)
  return h * 60 + (m || 0)
}

function inRange(m, start, end) {
  if (start == null || end == null || start === end) return false
  return start < end ? m >= start && m < end : m >= start || m < end
}

/** True if this clock minute is inside the allowed window and outside quiet hours. */
export function minuteAllowed(r, m) {
  const ws = toMinutes(r.window_start) ?? 0
  const we = toMinutes(r.window_end) ?? 1440
  const inWindow = ws === we || inRange(m, ws, we)
  return inWindow && !inRange(m, toMinutes(r.quiet_start), toMinutes(r.quiet_end))
}

export function allowedNow(r, now = new Date()) {
  return minuteAllowed(r, now.getHours() * 60 + now.getMinutes())
}

function dayAllowed(r, date) {
  return r.frequency !== 'days' || (r.days || []).includes(date.getDay())
}

function startOfDay(d) {
  const x = new Date(d)
  x.setHours(0, 0, 0, 0)
  return x
}

function allowedMinutesWindow(r) {
  let n = 0
  for (let m = 0; m < 1440; m += STEP) if (minuteAllowed(r, m)) n++
  return n * STEP
}

/** Random allowed moment on the day of `day`, strictly after `after`, or null. */
function randomSlotOnDay(r, day, after) {
  const base = startOfDay(day)
  const slots = []
  for (let m = 0; m < 1440; m += STEP) {
    const t = new Date(base.getTime() + m * 60000)
    if (t > after && minuteAllowed(r, m)) slots.push(t)
  }
  if (!slots.length) return null
  const t = slots[Math.floor(Math.random() * slots.length)]
  return new Date(t.getTime() + Math.floor(Math.random() * STEP * 60000))
}

function firstSlotFrom(r, from, maxDays = 8) {
  for (let i = 0; i < maxDays; i++) {
    const day = new Date(startOfDay(from).getTime() + i * DAY_MS)
    if (!dayAllowed(r, day)) continue
    const t = randomSlotOnDay(r, day, from)
    if (t) return t
  }
  return null
}

/**
 * Picks the next random due time for a reminder.
 * `shownAt` is when it was last shown (null for a brand-new reminder).
 */
export function nextDueAt(r, shownAt = null, now = new Date()) {
  if (!shownAt) return firstSlotFrom(r, now)
  const shown = new Date(shownAt)
  if (r.frequency === 'few_daily') {
    const gap = Math.max(60, allowedMinutesWindow(r) / 4) * 60000
    const t = firstSlotFrom(r, new Date(shown.getTime() + gap), 2)
    if (t && startOfDay(t).getTime() === startOfDay(shown).getTime()) return t
  }
  const days = r.frequency === 'weekly' ? 7 : 1
  return firstSlotFrom(r, startOfDay(new Date(shown.getTime() + days * DAY_MS)))
}

export function isDue(r, now = new Date()) {
  return !r.paused && r.next_due_at && new Date(r.next_due_at) <= now && allowedNow(r, now)
}

export function describeSchedule(r) {
  const freq = r.frequency === 'days' ? (r.days || []).map((d) => DAY_NAMES[d]).join(', ') || 'No days' : FREQUENCIES[r.frequency]
  const hhmm = (t) => String(t || '').slice(0, 5)
  const allDay = hhmm(r.window_start) === hhmm(r.window_end)
  let s = `${freq} · ${allDay ? 'any time' : `${hhmm(r.window_start)}–${hhmm(r.window_end)}`}`
  if (r.quiet_start && r.quiet_end) s += ` · quiet ${hhmm(r.quiet_start)}–${hhmm(r.quiet_end)}`
  return s
}

export function timeAgo(iso, now = Date.now()) {
  if (!iso) return 'Not shown yet'
  const mins = Math.round((now - new Date(iso).getTime()) / 60000)
  if (mins < 1) return 'Shown just now'
  if (mins < 60) return `Shown ${mins} min ago`
  const hrs = Math.round(mins / 60)
  if (hrs < 24) return `Shown ${hrs} h ago`
  const days = Math.round(hrs / 24)
  return days === 1 ? 'Shown yesterday' : `Shown ${days} days ago`
}
