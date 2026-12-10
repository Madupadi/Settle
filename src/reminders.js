import { supabase } from './supabase.js'
import { BUILT_IN_SAYINGS, CATEGORIES } from './sayings.js'
import { CHARACTER_IDS, characterName, spriteSVG } from './characters.js'
import { FREQUENCIES, DAY_NAMES, nextDueAt, describeSchedule, timeAgo } from './schedule.js'

const COLUMNS =
  'id, created_at, text, category, character, frequency, days, window_start, window_end, quiet_start, quiet_end, paused, last_shown_at, next_due_at'
const DRAFT_KEY = 'nudge.draft'
const DEFAULTS = {
  text: '',
  category: 'goal',
  character: 'random',
  frequency: 'daily',
  days: [],
  window_start: '09:00',
  window_end: '21:00',
  quiet_start: null,
  quiet_end: null,
}

let session = null
let mine = []
let loaded = false
let editingId = null
let composing = false
let authOpen = false
let toast = () => {}
const listeners = new Set()

export const getMyReminders = () => mine
export const isSignedIn = () => !!session
export const remindersLoaded = () => loaded
export function onRemindersChange(fn) {
  listeners.add(fn)
}
function emit() {
  listeners.forEach((fn) => fn(mine))
}

const $ = (sel) => document.querySelector(sel)

function el(tag, attrs = {}, ...children) {
  const node = document.createElement(tag)
  for (const [k, v] of Object.entries(attrs)) {
    if (k === 'class') node.className = v
    else if (k === 'html') node.innerHTML = v
    else if (k.startsWith('on')) node.addEventListener(k.slice(2), v)
    else if (v !== false && v != null) node.setAttribute(k, v === true ? '' : v)
  }
  node.append(...children.filter((c) => c != null))
  return node
}

const hhmm = (t) => (t ? String(t).slice(0, 5) : '')

export function remindersSectionHTML() {
  return `
  <section class="card" id="mine" aria-labelledby="mine-title">
    <div class="card-head">
      <h2 id="mine-title">Your reminders</h2>
      <button type="button" id="new-btn" class="btn btn-primary btn-small">+ New reminder</button>
    </div>
    <div id="compose-slot"></div>
    <div id="auth-box"></div>
    <p id="mine-msg" class="hint left" aria-live="polite"></p>
    <ul id="mine-list" class="r-list"></ul>
    <details class="builtins">
      <summary>${BUILT_IN_SAYINGS.length} built-in sayings</summary>
      <ul class="r-list">
        ${BUILT_IN_SAYINGS.map(
          (r) => `<li class="r-item"><span class="r-text">${r.text}</span><span class="tag small">${r.category}</span></li>`,
        ).join('')}
      </ul>
    </details>
  </section>`
}

function setMsg(text) {
  $('#mine-msg').textContent = text || ''
}

function explainError(error) {
  if (/column|schema cache|does not exist/i.test(error.message)) {
    return `${error.message}. Run the latest supabase/schema.sql in the Supabase SQL Editor.`
  }
  return error.message
}

// ---------- Reminder form (new + edit) ----------
function reminderForm(values, { title, submitLabel, onSubmit, onCancel }) {
  const v = { ...DEFAULTS, ...values }
  const uid = Math.random().toString(36).slice(2, 8)
  const text = el('textarea', { name: 'text', rows: '2', maxlength: '280', required: true, placeholder: 'e.g. Stretch your back for one minute' })
  text.value = v.text

  const category = el('select', { name: 'category' }, ...CATEGORIES.map((c) => el('option', { value: c, selected: c === v.category }, c)))

  const charPicker = el(
    'div',
    { class: 'char-picker', role: 'radiogroup', 'aria-label': 'Character' },
    ...['random', ...CHARACTER_IDS].map((id) =>
      el(
        'label',
        { class: 'char-chip' },
        el('input', { type: 'radio', name: `character-${uid}`, value: id, checked: id === v.character }),
        el('span', { class: 'char-face', html: id === 'random' ? '<span class="char-dice">?</span>' : spriteSVG(id, 'happy') }),
        el('span', { class: 'char-name' }, id === 'random' ? 'Random' : characterName(id)),
      ),
    ),
  )

  const frequency = el(
    'select',
    { name: 'frequency' },
    ...Object.entries(FREQUENCIES).map(([k, label]) => el('option', { value: k, selected: k === v.frequency }, label)),
  )
  const days = el(
    'fieldset',
    { class: 'days' },
    el('legend', {}, 'Which days?'),
    ...DAY_NAMES.map((d, i) =>
      el('label', { class: 'day-chip' }, el('input', { type: 'checkbox', name: 'days', value: String(i), checked: v.days.includes(i) }), el('span', {}, d)),
    ),
  )
  const syncDays = () => (days.hidden = frequency.value !== 'days')
  frequency.addEventListener('change', syncDays)
  syncDays()

  const wStart = el('input', { type: 'time', name: 'window_start', required: true, value: hhmm(v.window_start) })
  const wEnd = el('input', { type: 'time', name: 'window_end', required: true, value: hhmm(v.window_end) })
  const hasQuiet = !!(v.quiet_start && v.quiet_end)
  const quietOn = el('input', { type: 'checkbox', name: 'quiet_on', class: 'switch', checked: hasQuiet })
  const qStart = el('input', { type: 'time', name: 'quiet_start', value: hhmm(v.quiet_start) || '12:00' })
  const qEnd = el('input', { type: 'time', name: 'quiet_end', value: hhmm(v.quiet_end) || '13:00' })
  const quietRow = el('div', { class: 'time-row' }, el('label', { class: 'field' }, 'Quiet from', qStart), el('label', { class: 'field' }, 'until', qEnd))
  const syncQuiet = () => (quietRow.hidden = !quietOn.checked)
  quietOn.addEventListener('change', syncQuiet)
  syncQuiet()

  const status = el('p', { class: 'hint left', 'aria-live': 'polite' })
  const submit = el('button', { type: 'submit', class: 'btn btn-primary' }, submitLabel)

  const form = el(
    'form',
    { class: 'stack r-form' },
    el('h3', {}, title),
    el('label', { class: 'field' }, 'What should it say?', text),
    el('label', { class: 'field' }, 'Kind', category),
    el('div', { class: 'field' }, 'Who delivers it?', charPicker),
    el('label', { class: 'field' }, 'How often?', frequency),
    days,
    el('div', { class: 'time-row' }, el('label', { class: 'field' }, 'Only between', wStart), el('label', { class: 'field' }, 'and', wEnd)),
    el('label', { class: 'switch-row' }, quietOn, el('span', {}, 'Quiet hours ', el('small', {}, '(never pop up then)'))),
    quietRow,
    status,
    el('div', { class: 'btn-row' }, submit, onCancel && el('button', { type: 'button', class: 'btn btn-ghost', onclick: onCancel }, 'Cancel')),
  )

  form.addEventListener('submit', async (ev) => {
    ev.preventDefault()
    const data = {
      text: text.value.trim(),
      category: category.value,
      character: form.querySelector('.char-picker input:checked')?.value || 'random',
      frequency: frequency.value,
      days: frequency.value === 'days' ? [...days.querySelectorAll('input:checked')].map((i) => Number(i.value)) : [],
      window_start: wStart.value,
      window_end: wEnd.value,
      quiet_start: quietOn.checked ? qStart.value : null,
      quiet_end: quietOn.checked ? qEnd.value : null,
    }
    if (!data.text) return (status.textContent = 'Write something for your reminder first.')
    if (data.frequency === 'days' && !data.days.length) return (status.textContent = 'Pick at least one day.')
    if (!nextDueAt(data)) return (status.textContent = 'That time window is completely covered by quiet hours.')
    status.textContent = ''
    submit.disabled = true
    const err = await onSubmit(data)
    submit.disabled = false
    if (err) status.textContent = err
  })
  setTimeout(() => text.focus(), 0)
  return form
}

function renderCompose() {
  const slot = $('#compose-slot')
  slot.replaceChildren()
  $('#new-btn').hidden = composing
  if (!composing) return
  const draft = JSON.parse(localStorage.getItem(DRAFT_KEY) || 'null')
  slot.append(
    reminderForm(draft || {}, {
      title: 'New reminder',
      submitLabel: 'Save reminder',
      onCancel: () => {
        composing = false
        authOpen = false
        localStorage.removeItem(DRAFT_KEY)
        renderCompose()
        renderAuth()
      },
      onSubmit: async (data) => {
        if (!session) {
          localStorage.setItem(DRAFT_KEY, JSON.stringify(data))
          authOpen = true
          renderAuth('Sign in or create a free account so your reminder is saved. It will save automatically after you sign in.')
          $('#auth-email')?.focus()
          return null
        }
        return addReminder(data)
      },
    }),
  )
}

// ---------- Auth ----------
function renderAuth(prompt) {
  const box = $('#auth-box')
  box.replaceChildren()
  if (session) {
    box.append(
      el(
        'div',
        { class: 'signed-in' },
        el('span', {}, 'Signed in as ', el('strong', {}, session.user.email)),
        el('button', { type: 'button', class: 'btn btn-ghost btn-small', onclick: signOut }, 'Sign out'),
      ),
    )
    return
  }
  if (!authOpen) {
    box.append(
      el(
        'p',
        { class: 'hint left' },
        'No account needed to try Nudge. ',
        el('button', { type: 'button', class: 'link-btn', onclick: () => ((authOpen = true), renderAuth(), $('#auth-email').focus()) }, 'Sign in'),
        ' to see your saved reminders.',
      ),
    )
    return
  }
  const email = el('input', { type: 'email', id: 'auth-email', autocomplete: 'email', required: true, placeholder: 'you@example.com' })
  const password = el('input', {
    type: 'password',
    id: 'auth-password',
    autocomplete: 'current-password',
    required: true,
    minlength: '6',
    placeholder: 'At least 6 characters',
  })
  const status = el('p', { class: 'hint', 'aria-live': 'polite' })
  const form = el(
    'form',
    { class: 'stack auth-form', id: 'auth-form' },
    el('p', { class: 'hint left' + (prompt ? ' prompt' : '') }, prompt || 'Sign in to see and save your own reminders.'),
    el('label', { class: 'field' }, 'Email', email),
    el('label', { class: 'field' }, 'Password', password),
    el(
      'div',
      { class: 'btn-row' },
      el('button', { type: 'submit', class: 'btn btn-secondary', value: 'signin' }, 'Sign in'),
      el('button', { type: 'submit', class: 'btn btn-ghost', value: 'signup' }, 'Create account'),
    ),
    status,
  )
  form.addEventListener('submit', async (ev) => {
    ev.preventDefault()
    const mode = ev.submitter?.value || 'signin'
    const buttons = form.querySelectorAll('button')
    buttons.forEach((b) => (b.disabled = true))
    status.textContent = mode === 'signup' ? 'Creating your account…' : 'Signing in…'
    const creds = { email: email.value.trim(), password: password.value }
    const { data, error } =
      mode === 'signup'
        ? await supabase.auth.signUp({ ...creds, options: { emailRedirectTo: window.location.origin } })
        : await supabase.auth.signInWithPassword(creds)
    buttons.forEach((b) => (b.disabled = false))
    if (error) status.textContent = error.message
    else if (mode === 'signup' && !data.session)
      status.textContent = '📬 Check your email to confirm your account, then sign in. Your reminder is kept on this device until then.'
    else status.textContent = ''
  })
  box.append(form)
}

// ---------- List ----------
function renderList() {
  const list = $('#mine-list')
  list.replaceChildren()
  if (!session) return setMsg('')
  if (!loaded) return
  if (!mine.length) return setMsg('No reminders yet. Tap “New reminder” to add one.')
  setMsg('')
  for (const r of mine) {
    if (r.id === editingId) {
      list.append(
        el(
          'li',
          { class: 'r-item editing' },
          reminderForm(r, {
            title: 'Edit reminder',
            submitLabel: 'Save changes',
            onCancel: () => ((editingId = null), renderList()),
            onSubmit: (data) => updateReminder(r, data),
          }),
        ),
      )
      continue
    }
    const who = r.character === 'random' ? 'Random pal' : characterName(r.character)
    list.append(
      el(
        'li',
        { class: 'r-item' + (r.paused ? ' paused' : '') },
        el('span', { class: 'r-text' }, r.text),
        el('div', { class: 'r-meta' }, el('span', { class: 'tag small' }, r.category), el('span', {}, `${who} · ${describeSchedule(r)}`)),
        el('div', { class: 'r-meta' }, el('span', {}, r.paused ? '⏸ Paused' : timeAgo(r.last_shown_at))),
        el(
          'div',
          { class: 'r-actions' },
          el('button', { type: 'button', class: 'btn btn-ghost btn-small', onclick: () => ((editingId = r.id), renderList()) }, 'Edit'),
          el('button', { type: 'button', class: 'btn btn-ghost btn-small', onclick: () => togglePause(r) }, r.paused ? 'Resume' : 'Pause'),
          el('button', { type: 'button', class: 'btn btn-danger btn-small', onclick: () => deleteReminder(r) }, 'Delete'),
        ),
      ),
    )
  }
}

function sortMine() {
  mine.sort((a, b) => new Date(b.created_at) - new Date(a.created_at))
}

function replaceLocal(row) {
  mine = mine.map((r) => (r.id === row.id ? row : r))
}

// ---------- Data ----------
export async function loadReminders() {
  loaded = false
  if (!session) {
    mine = []
    renderList()
    emit()
    return
  }
  setMsg('Loading your reminders…')
  const { data, error } = await supabase.from('reminders').select(COLUMNS).order('created_at', { ascending: false })
  if (error) {
    setMsg(`Couldn't load reminders: ${explainError(error)}`)
    return
  }
  mine = data
  loaded = true
  // Reminders saved before scheduling existed get a first due time now.
  for (const r of mine.filter((x) => !x.next_due_at && !x.paused)) {
    patch(r, { next_due_at: nextDueAt(r, r.last_shown_at)?.toISOString() ?? null })
  }
  renderList()
  emit()
}

async function patch(r, changes) {
  const { data, error } = await supabase.from('reminders').update(changes).eq('id', r.id).select(COLUMNS).single()
  if (error) return error
  replaceLocal(data)
  return null
}

async function addReminder(data) {
  const row = { ...data, user_id: session.user.id, next_due_at: nextDueAt(data)?.toISOString() ?? null }
  const { data: saved, error } = await supabase.from('reminders').insert(row).select(COLUMNS).single()
  if (error) return `Couldn't save: ${explainError(error)}`
  localStorage.removeItem(DRAFT_KEY)
  mine = [saved, ...mine]
  sortMine()
  composing = false
  renderCompose()
  renderList()
  emit()
  toast('Saved! It will pop up at a surprise moment.')
  return null
}

async function updateReminder(r, data) {
  const merged = { ...r, ...data }
  const next = r.paused ? r.next_due_at : nextDueAt(merged, r.last_shown_at)?.toISOString() ?? null
  const error = await patch(r, { ...data, next_due_at: next })
  if (error) return `Couldn't update: ${explainError(error)}`
  editingId = null
  renderList()
  emit()
  toast('Updated.')
  return null
}

async function togglePause(r) {
  const paused = !r.paused
  const changes = paused ? { paused } : { paused, next_due_at: nextDueAt(r)?.toISOString() ?? null }
  const error = await patch(r, changes)
  if (error) return setMsg(`Couldn't update: ${explainError(error)}`)
  renderList()
  emit()
  toast(paused ? 'Paused. It won’t pop up until you resume it.' : 'Resumed.')
}

async function deleteReminder(r) {
  if (!window.confirm(`Delete "${r.text}"?`)) return
  const { error } = await supabase.from('reminders').delete().eq('id', r.id)
  if (error) return setMsg(`Couldn't delete: ${explainError(error)}`)
  mine = mine.filter((x) => x.id !== r.id)
  renderList()
  emit()
  toast('Deleted.')
}

/** Records that a reminder was shown and picks its next random due time. */
export async function markShown(id, at = new Date()) {
  const r = mine.find((x) => x.id === id)
  if (!r) return
  const changes = { last_shown_at: at.toISOString(), next_due_at: nextDueAt(r, at)?.toISOString() ?? null }
  replaceLocal({ ...r, ...changes })
  renderList()
  emit()
  const error = await patch(r, changes)
  if (error) console.warn('Could not record last_shown_at', error)
}

async function signOut() {
  await supabase.auth.signOut()
}

export function initReminders(opts = {}) {
  toast = opts.toast || toast
  $('#new-btn').addEventListener('click', () => {
    composing = true
    editingId = null
    renderCompose()
  })
  if (localStorage.getItem(DRAFT_KEY)) composing = true

  renderCompose()
  renderAuth()
  renderList()
  setInterval(() => session && loaded && !editingId && renderList(), 60000)
  supabase.auth.onAuthStateChange((_event, newSession) => {
    const changed = (newSession?.user?.id || null) !== (session?.user?.id || null)
    session = newSession
    if (!changed) return
    editingId = null
    authOpen = false
    renderAuth()
    setTimeout(async () => {
      await loadReminders()
      const draft = JSON.parse(localStorage.getItem(DRAFT_KEY) || 'null')
      if (session && draft && loaded) {
        const err = await addReminder(draft)
        if (err) setMsg(err)
      }
    }, 0)
  })
}
