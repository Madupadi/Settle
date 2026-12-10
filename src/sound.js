const KEY = 'nudge.sound'
let enabled = localStorage.getItem(KEY) === 'on'
let ctx = null

export function isSoundOn() {
  return enabled
}

export function setSound(on) {
  enabled = on
  localStorage.setItem(KEY, on ? 'on' : 'off')
  if (on) unlockAudio()
}

export function unlockAudio() {
  const AC = window.AudioContext || window.webkitAudioContext
  if (!AC) return
  ctx ??= new AC()
  if (ctx.state === 'suspended') ctx.resume()
}

export function blip() {
  if (!enabled || !ctx || ctx.state !== 'running') return
  const t = ctx.currentTime
  const osc = ctx.createOscillator()
  const gain = ctx.createGain()
  osc.type = 'square'
  osc.frequency.value = 520 + Math.random() * 160
  gain.gain.setValueAtTime(0.0001, t)
  gain.gain.exponentialRampToValueAtTime(0.035, t + 0.005)
  gain.gain.exponentialRampToValueAtTime(0.0001, t + 0.05)
  osc.connect(gain).connect(ctx.destination)
  osc.start(t)
  osc.stop(t + 0.06)
}
