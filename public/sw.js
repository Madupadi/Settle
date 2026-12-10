// Nudge service worker: fast repeat loads + offline use with the built-in sayings.
const VERSION = 'nudge-v2'
const CORE = ['/', '/manifest.webmanifest', '/icons/icon-192.png', '/icons/icon-512.png', '/icons/apple-touch-icon.png']

async function precache() {
  const cache = await caches.open(VERSION)
  await cache.addAll(CORE)
  // Also cache the hashed JS/CSS bundles referenced by the current page.
  const html = await (await cache.match('/')).text()
  const assets = [...html.matchAll(/(?:src|href)="(\/assets\/[^"]+)"/g)].map((m) => m[1])
  await cache.addAll(assets)
}

self.addEventListener('install', (event) => {
  event.waitUntil(precache().then(() => self.skipWaiting()))
})

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== VERSION).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  )
})

async function cacheFirst(request) {
  const cached = await caches.match(request)
  if (cached) return cached
  const response = await fetch(request)
  if (response.ok) (await caches.open(VERSION)).put(request, response.clone())
  return response
}

async function staleWhileRevalidate(request, cacheKey = request) {
  const cache = await caches.open(VERSION)
  const cached = await cache.match(cacheKey)
  const network = fetch(request)
    .then((response) => {
      if (response.ok) cache.put(cacheKey, response.clone())
      return response
    })
    .catch(() => cached)
  return cached || network
}

self.addEventListener('fetch', (event) => {
  const { request } = event
  if (request.method !== 'GET') return
  const url = new URL(request.url)
  if (url.origin !== self.location.origin) return // never touch Supabase/API calls

  if (request.mode === 'navigate') {
    event.respondWith(staleWhileRevalidate(request, '/'))
  } else if (url.pathname.startsWith('/assets/')) {
    event.respondWith(cacheFirst(request))
  } else {
    event.respondWith(staleWhileRevalidate(request))
  }
})
