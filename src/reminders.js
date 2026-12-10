import { supabase } from './supabase.js'
import { BUILT_IN_SAYINGS, CATEGORIES } from './sayings.js'

let session = null
let mine = []
let editingId = null
let toast = () => {}

export function getMyReminders() {
  return mine
}

const $ = (sel) => document.querySelector(sel)

function el(tag, attrs = {}, ...children) {
  const node = document.createElement(tag)
  for (const [k, v] of Object.entries(attrs)) {
    if (k === 'class') node.className = v
    else if (k.startsWith('on')) node.addEventListener(k.slice(2), v)
    else if (v !== false && v != null) node.setAttribute(k, v === true ? '' : v)
  }
  node.append(...children.filter((c) => c != null))
  return node
}

function categorySelect(value, id) {
  return el(
    'select',
    { id, name: 'category', 'aria-label': 'Category' },
    ...CATEGORIES.map((c) => el('option', { value: c, selected: c === value }, c)),
  )
}

export function remindersSectionHTML() {
  return `
  <section class="card" aria-labelledby="mine-title">
    <h2 id="mine-title">Your reminders</h2>
    <div id="auth-box"></div>
    <form id="add-form" class="stack" hidden>
      <label class="field">New reminder
        <textarea id="add-text" rows="2" maxlength="280" required placeholder="e.g. Call Mum this week"></textarea>
      </label>
      <label class="field">Category <span id="add-cat-slot"></span></label>
      <button type="submit" class="btn btn-primary">+ Add reminder</button>
    </form>
    <p id="mine-msg" class="hint" aria-live="polite"></p>
    <ul id="mine-list" class="r-list"></ul>
    <details class="builtins">
      <summary>Pip's ${BUILT_IN_SAYINGS.length} built-in sayings</summary>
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

function renderAuth() {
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
    { class: 'stack', id: 'auth-form' },
    el('p', { class: 'hint left' }, 'Pip works without an account. Sign in only to save your own reminders.'),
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
    if (error) {
      status.textContent = error.message
    } else if (mode === 'signup' && !data.session) {
      status.textContent = '📬 Check your email to confirm your account, then sign in.'
    } else {
      status.textContent = ''
    }
  })
  box.append(form)
}

function renderList() {
  const list = $('#mine-list')
  list.replaceChildren()
  $('#add-form').hidden = !session
  if (!session) return
  if (!mine.length) {
    setMsg('No reminders yet. Add one above and Pip will mix it in.')
    return
  }
  setMsg('')
  for (const r of mine) {
    if (r.id === editingId) {
      const text = el('textarea', { rows: '2', maxlength: '280', required: true, 'aria-label': 'Reminder text' })
      text.value = r.text
      const form = el(
        'form',
        { class: 'stack' },
        el('label', { class: 'field' }, 'Edit reminder', text),
        el('label', { class: 'field' }, 'Category', categorySelect(r.category)),
        el(
          'div',
          { class: 'btn-row' },
          el('button', { type: 'submit', class: 'btn btn-secondary btn-small' }, 'Save'),
          el(
            'button',
            { type: 'button', class: 'btn btn-ghost btn-small', onclick: () => ((editingId = null), renderList()) },
            'Cancel',
          ),
        ),
      )
      form.addEventListener('submit', (ev) => {
        ev.preventDefault()
        updateReminder(r.id, text.value, form.querySelector('select').value)
      })
      list.append(el('li', { class: 'r-item editing' }, form))
      setTimeout(() => text.focus(), 0)
    } else {
      list.append(
        el(
          'li',
          { class: 'r-item' },
          el('span', { class: 'r-text' }, r.text),
          el('span', { class: 'tag small' }, r.category),
          el(
            'div',
            { class: 'r-actions' },
            el(
              'button',
              { type: 'button', class: 'btn btn-ghost btn-small', onclick: () => ((editingId = r.id), renderList()) },
              'Edit',
            ),
            el('button', { type: 'button', class: 'btn btn-danger btn-small', onclick: () => deleteReminder(r) }, 'Delete'),
          ),
        ),
      )
    }
  }
}

async function loadReminders() {
  if (!session) {
    mine = []
    renderList()
    return
  }
  setMsg('Loading your reminders…')
  const { data, error } = await supabase
    .from('reminders')
    .select('id, created_at, text, category')
    .order('created_at', { ascending: false })
  if (error) {
    setMsg(`Couldn't load reminders: ${error.message}`)
    return
  }
  mine = data
  renderList()
}

async function addReminder(text, category) {
  text = text.trim()
  if (!text) return false
  const { data, error } = await supabase
    .from('reminders')
    .insert({ text, category, user_id: session.user.id })
    .select('id, created_at, text, category')
    .single()
  if (error) {
    setMsg(`Couldn't save: ${error.message}`)
    return false
  }
  mine = [data, ...mine]
  renderList()
  toast('Saved! Pip will slip it into the mix.')
  return true
}

async function updateReminder(id, text, category) {
  text = text.trim()
  if (!text) return
  const { data, error } = await supabase
    .from('reminders')
    .update({ text, category })
    .eq('id', id)
    .select('id, created_at, text, category')
    .single()
  if (error) {
    setMsg(`Couldn't update: ${error.message}`)
    return
  }
  mine = mine.map((r) => (r.id === id ? data : r))
  editingId = null
  renderList()
  toast('Updated.')
}

async function deleteReminder(r) {
  if (!window.confirm(`Delete "${r.text}"?`)) return
  const { error } = await supabase.from('reminders').delete().eq('id', r.id)
  if (error) {
    setMsg(`Couldn't delete: ${error.message}`)
    return
  }
  mine = mine.filter((x) => x.id !== r.id)
  renderList()
  toast('Deleted.')
}

async function signOut() {
  await supabase.auth.signOut()
}

export function initReminders(opts = {}) {
  toast = opts.toast || toast
  $('#add-cat-slot').replaceWith(categorySelect('quote', 'add-category'))
  $('#add-form').addEventListener('submit', async (ev) => {
    ev.preventDefault()
    const btn = ev.target.querySelector('button[type=submit]')
    btn.disabled = true
    const ok = await addReminder($('#add-text').value, $('#add-category').value)
    btn.disabled = false
    if (ok) $('#add-text').value = ''
  })

  renderAuth()
  renderList()
  supabase.auth.onAuthStateChange((_event, newSession) => {
    const changed = (newSession?.user?.id || null) !== (session?.user?.id || null)
    session = newSession
    if (changed) {
      editingId = null
      renderAuth()
      setTimeout(loadReminders, 0)
    }
  })
}
