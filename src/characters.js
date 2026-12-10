// Original pixel-art characters, drawn as 16x16 grids and rendered to crisp SVG.
const BODIES = {
  pip: {
    name: 'Pip',
    colors: { B: '#ff9fb8', S: '#e87496', H: '#ffd6e2', A: '#e87496', C: '#ff6f8d' },
    grid: [
      '................',
      '.........AA.....',
      '........A.......',
      '.....BBBBBB.....',
      '...BBBBBBBBBB...',
      '..BBHHBBBBBBBB..',
      '..BHHBBBBBBBBB..',
      '.BBBBBBBBBBBBBB.',
      '.BBBBBBBBBBBBBB.',
      '.BBBBBBBBBBBBBB.',
      '.BCCBBBBBBBBCCB.',
      '.BBBBBBBBBBBBBB.',
      '..BBBBBBBBBBBB..',
      '..SBBBBBBBBBBS..',
      '...SSBBBBBBSS...',
      '.....SSSSSS.....',
    ],
  },
  mochi: {
    name: 'Mochi',
    colors: { B: '#f4f1ff', S: '#c4b8ea', H: '#ffffff', A: '#ffb3c6', C: '#ffb3c6' },
    grid: [
      '................',
      '..S..........S..',
      '..SS........SS..',
      '..SAS......SAS..',
      '..SBBBBBBBBBBS..',
      '.SBBBBBBBBBBBBS.',
      '.SBHHBBBBBBBBBS.',
      '.SBHBBBBBBBBBBS.',
      '.SBBBBBBBBBBBBS.',
      '.SBBBBBBBBBBBBS.',
      '.SBCCBBBBBBCCBS.',
      '.SBBBBBBBBBBBBS.',
      '.SBBBBBBBBBBBBS.',
      '..SBBBBBBBBBBS..',
      '...SSSSSSSSSS...',
      '................',
    ],
  },
  sprout: {
    name: 'Sprout',
    colors: { B: '#9be3a5', S: '#5fbf74', H: '#d4f7d9', A: '#3e9a52', C: '#ff9fb8' },
    grid: [
      '................',
      '......AA.AA.....',
      '.......AAA......',
      '........A.......',
      '.....BBBBBB.....',
      '...BBBBBBBBBB...',
      '..BHHBBBBBBBBB..',
      '.BBHBBBBBBBBBBB.',
      '.BBBBBBBBBBBBBB.',
      '.BBBBBBBBBBBBBB.',
      '.BCCBBBBBBBBCCB.',
      '.BBBBBBBBBBBBBB.',
      '.BBBBBBBBBBBBBB.',
      '..SBBBBBBBBBBS..',
      '...SSSSSSSSSS...',
      '................',
    ],
  },
  bolt: {
    name: 'Bolt',
    colors: { B: '#ffe27a', S: '#c9a43a', H: '#fff5c2', A: '#ff7a93', C: '#ffb07a' },
    grid: [
      '........A.......',
      '.......AAA......',
      '........S.......',
      '..SSSSSSSSSSSS..',
      '..SBBBBBBBBBBS..',
      '..SBHHBBBBBBBS..',
      '.ASBHBBBBBBBBSA.',
      '.ASBBBBBBBBBBSA.',
      '.ASBBBBBBBBBBSA.',
      '..SBBBBBBBBBBS..',
      '..SCCBBBBBBCCS..',
      '..SBBBBBBBBBBS..',
      '..SBBBBBBBBBBS..',
      '..SBBBBBBBBBBS..',
      '..SSSSSSSSSSSS..',
      '................',
    ],
  },
}

export const CHARACTER_IDS = Object.keys(BODIES)
export const EXPRESSIONS = ['happy', 'smug', 'sleepy', 'surprised']

export function characterName(id) {
  return BODIES[id]?.name ?? 'Random'
}

const K = '#2b2238'
const W = '#ffffff'
const Z = '#7a6aa8'

const rect = (x, y, w, h, c) => Array.from({ length: w * h }, (_, i) => [x + (i % w), y + Math.floor(i / w), c])

const FACES = {
  happy: [
    ...rect(4, 7, 2, 3, K), [5, 7, W],
    ...rect(10, 7, 2, 3, K), [11, 7, W],
    [5, 11, K], [10, 11, K], ...rect(6, 12, 4, 1, K),
  ],
  smug: [
    ...rect(3, 8, 3, 1, K), ...rect(4, 9, 2, 1, K),
    ...rect(10, 8, 3, 1, K), ...rect(10, 9, 2, 1, K),
    ...rect(6, 12, 3, 1, K), [9, 12, K], [10, 11, K],
  ],
  sleepy: [
    ...rect(3, 9, 3, 1, K), ...rect(10, 9, 3, 1, K),
    ...rect(7, 12, 2, 1, K),
    ...rect(12, 0, 3, 1, Z), [13, 1, Z], ...rect(12, 2, 3, 1, Z),
  ],
  surprised: [
    ...rect(3, 6, 3, 3, W), [4, 7, K],
    ...rect(10, 6, 3, 3, W), [11, 7, K],
    ...rect(7, 11, 2, 1, K), [6, 12, K], [9, 12, K], ...rect(7, 13, 2, 1, K),
  ],
}

export function resolveCharacter(id) {
  return BODIES[id] ? id : CHARACTER_IDS[Math.floor(Math.random() * CHARACTER_IDS.length)]
}

export function spriteSVG(id = 'pip', expr = 'happy') {
  const body = BODIES[id] ?? BODIES.pip
  const pixels = new Map()
  body.grid.forEach((row, y) =>
    [...row].forEach((ch, x) => {
      if (body.colors[ch]) pixels.set(`${x},${y}`, body.colors[ch])
    }),
  )
  for (const [x, y, c] of FACES[expr] ?? FACES.happy) pixels.set(`${x},${y}`, c)
  const rects = [...pixels].map(([k, c]) => {
    const [x, y] = k.split(',')
    return `<rect x="${x}" y="${y}" width="1.02" height="1.02" fill="${c}"/>`
  })
  return `<svg class="sprite-svg" viewBox="0 0 16 16" shape-rendering="crispEdges" role="img" aria-label="${body.name} looks ${expr}">${rects.join('')}</svg>`
}
