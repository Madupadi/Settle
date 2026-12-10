import { showPip, isPipShowing, lastShownKey, msSinceDismiss } from './popup.js'
import { getMyReminders, remindersLoaded, onRemindersChange, markShown } from './reminders.js'
import { isDue } from './schedule.js'

export const COOLDOWN_MS = 2 * 60000
const QUEUE_GAP_MS = 3000
const TICK_MS = 15000

let openCheck = true
let draining = false
let gapTimer = null

/** Due reminders, longest-waiting first, never repeating the last one shown if another is waiting. */
function dueQueue(now = new Date()) {
  const due = getMyReminders()
    .filter((r) => isDue(r, now))
    .sort((a, b) => new Date(a.next_due_at) - new Date(b.next_due_at))
  if (due.length > 1 && due[0].id === lastShownKey()) due.push(due.shift())
  return due
}

function check() {
  if (!remindersLoaded() || isPipShowing()) return
  if (openCheck) {
    if (msSinceDismiss() < COOLDOWN_MS) return
    openCheck = false
    draining = true
  }
  const queue = dueQueue()
  if (!queue.length) {
    draining = false
    return
  }
  if (!draining && msSinceDismiss() < COOLDOWN_MS) return
  const r = queue[0]
  showPip(r, {
    onDismiss: () => markShown(r.id),
    onClose: () => {
      if (!draining) return
      clearTimeout(gapTimer)
      gapTimer = setTimeout(check, QUEUE_GAP_MS)
    },
  })
}

/** Shows due personal reminders on open/resume and at their random due times while open. */
export function initScheduler() {
  onRemindersChange(() => check())
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState !== 'visible') return
    openCheck = true
    check()
  })
  setInterval(check, TICK_MS)
}
