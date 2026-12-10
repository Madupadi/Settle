const DISMISS_KEY = 'nudge.installDismissed'

export function installBannerHTML() {
  return `
  <section id="install-banner" class="card install-banner" hidden aria-labelledby="install-title">
    <button type="button" class="icon-btn install-close" aria-label="Hide install hint">✕</button>
    <div class="install-row">
      <img src="/icons/icon-192.png" alt="" width="56" height="56" class="install-icon" />
      <div>
        <h2 id="install-title">Install Nudge</h2>
        <p id="install-text" class="hint left"></p>
      </div>
    </div>
    <button type="button" id="install-btn" class="btn btn-primary" hidden>📲 Install Nudge</button>
  </section>`
}

function isStandalone() {
  return window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone === true
}

function isIOS() {
  const ua = navigator.userAgent
  return /iphone|ipad|ipod/i.test(ua) || (/Macintosh/.test(ua) && navigator.maxTouchPoints > 1)
}

export function initInstallBanner() {
  const banner = document.querySelector('#install-banner')
  const text = document.querySelector('#install-text')
  const btn = document.querySelector('#install-btn')
  let deferredPrompt = null

  const hide = () => (banner.hidden = true)
  if (isStandalone() || localStorage.getItem(DISMISS_KEY)) return

  if (isIOS()) {
    text.innerHTML = 'Tap <strong>Share</strong> <span aria-hidden="true">⬆️</span>, then <strong>Add to Home Screen</strong>.'
  } else {
    text.textContent = 'Add Nudge to your home screen so Pip opens full screen, like an app.'
  }
  banner.hidden = false

  window.addEventListener('beforeinstallprompt', (ev) => {
    ev.preventDefault()
    deferredPrompt = ev
    text.textContent = 'Add Nudge to your home screen so Pip opens full screen, like an app.'
    btn.hidden = false
    banner.hidden = false
  })

  btn.addEventListener('click', async () => {
    if (!deferredPrompt) return
    deferredPrompt.prompt()
    const { outcome } = await deferredPrompt.userChoice
    deferredPrompt = null
    btn.hidden = true
    if (outcome === 'accepted') hide()
  })

  window.addEventListener('appinstalled', hide)
  banner.querySelector('.install-close').addEventListener('click', () => {
    localStorage.setItem(DISMISS_KEY, '1')
    hide()
  })
}
