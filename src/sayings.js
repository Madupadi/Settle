export const CATEGORIES = ['quote', 'goal', 'self-care']

export const BUILT_IN_SAYINGS = [
  { text: 'Small steps still move you forward.', category: 'quote' },
  { text: 'Drink a glass of water. Your future self says thanks.', category: 'self-care' },
  { text: 'You have survived every hard day so far.', category: 'quote' },
  { text: 'Take three slow breaths. In… and out.', category: 'self-care' },
  { text: 'Do one tiny thing for your big goal today.', category: 'goal' },
  { text: 'Progress, not perfection.', category: 'quote' },
  { text: 'Unclench your jaw. Drop your shoulders.', category: 'self-care' },
  { text: 'Send a kind message to someone you miss.', category: 'goal' },
  { text: 'You are allowed to rest without earning it.', category: 'self-care' },
  { text: 'Read 10 pages of a book today.', category: 'goal' },
  { text: 'The best time to start was yesterday. The next best is now.', category: 'quote' },
  { text: 'Stand up and stretch for one minute.', category: 'self-care' },
  { text: 'Be the energy you want to attract.', category: 'quote' },
  { text: 'Write down one thing you are grateful for.', category: 'goal' },
  { text: 'You are doing better than you think.', category: 'quote' },
].map((s, i) => ({ ...s, id: `builtin-${i}`, builtIn: true }))

export const PIP_LINES = [
  'Remember this? I do.',
  "You can't ignore me forever.",
  'Surprise! It’s me again.',
  'I came all this way just for you.',
  'Pop quiz: did you forget?',
  'Nudge, nudge.',
  'Don’t mind me, just being helpful.',
  'Guess who!',
]

export const PIP_POKES = ['Psst. Still here.', 'Ahem. *poke*', 'Hellooo? Tap me when you’re done.']

export function pick(list) {
  return list[Math.floor(Math.random() * list.length)]
}

export const GOODBYES = ['See you later!', 'Bye for now!', 'Poof! Catch you later.', 'Okay, okay, I’m going!']
