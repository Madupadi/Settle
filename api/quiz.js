// Turns study material into multiple-choice questions for the Nudge Android app.
// The Gemini key lives only in this server's environment (GEMINI_API_KEY), never in the app.

const MODEL = process.env.GEMINI_MODEL || 'gemini-2.5-flash';
const MAX_FILES = 5;

const schema = {
  type: 'OBJECT',
  properties: {
    title: { type: 'STRING', description: 'A short name for the quiz, at most 5 words.' },
    questions: {
      type: 'ARRAY',
      items: {
        type: 'OBJECT',
        properties: {
          q: { type: 'STRING' },
          options: { type: 'ARRAY', items: { type: 'STRING' } },
          answer: { type: 'INTEGER', description: 'Index of the correct option, starting at 0.' },
          explain: { type: 'STRING', description: 'One short sentence on why the answer is right.' },
        },
        required: ['q', 'options', 'answer', 'explain'],
      },
    },
  },
  required: ['title', 'questions'],
};

export const config = { maxDuration: 60 };

// Basic abuse guard: at most 20 quizzes per phone address every 10 minutes (per server instance).
const hits = new Map();
function limited(ip) {
  const now = Date.now();
  const recent = (hits.get(ip) || []).filter((t) => now - t < 10 * 60 * 1000);
  recent.push(now);
  hits.set(ip, recent);
  return recent.length > 20;
}

export default async function handler(req, res) {
  if (req.method !== 'POST') return res.status(405).json({ error: 'Use POST.' });
  if (req.headers['x-nudge-app'] !== 'android') return res.status(403).json({ error: 'Not allowed.' });
  const ip = String(req.headers['x-forwarded-for'] || '').split(',')[0].trim() || 'unknown';
  if (limited(ip)) return res.status(429).json({ error: 'Too many quizzes at once. Try again in a few minutes.' });
  const key = process.env.GEMINI_API_KEY;
  if (!key) return res.status(503).json({ error: "Quiz making isn't switched on yet. Try again later." });

  const body = typeof req.body === 'string' ? JSON.parse(req.body || '{}') : req.body || {};
  const topic = String(body.topic || '').slice(0, 300);
  const tag = String(body.tag || '').slice(0, 40);
  const count = Math.min(Math.max(parseInt(body.count, 10) || 10, 3), 30);
  const files = Array.isArray(body.files) ? body.files.slice(0, MAX_FILES) : [];
  if (!topic && files.length === 0) return res.status(400).json({ error: 'Add some study material or type a topic.' });

  const parts = [{
    text:
      `Write ${count} multiple-choice quiz questions that test real understanding` +
      (files.length ? ' of the attached study material' : '') +
      (topic ? `${files.length ? ', focusing on' : ' about'}: ${topic}` : '') +
      (tag ? ` (subject: ${tag})` : '') +
      '. Each question has exactly 4 short options with one correct answer; vary which position is correct. ' +
      'Keep questions under 25 words so they fit on a small pop-up card. No "all of the above".',
  }];
  for (const f of files) {
    if (f.text) parts.push({ text: `Material "${String(f.name || '').slice(0, 80)}":\n${String(f.data || '').slice(0, 200000)}` });
    else if (/^(image\/(jpeg|png|webp)|application\/pdf)$/.test(f.mime)) parts.push({ inline_data: { mime_type: f.mime, data: f.data } });
  }

  try {
    const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${MODEL}:generateContent`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'x-goog-api-key': key },
      body: JSON.stringify({
        contents: [{ role: 'user', parts }],
        generationConfig: { responseMimeType: 'application/json', responseSchema: schema, temperature: 0.7 },
      }),
    });
    const data = await r.json();
    if (!r.ok) {
      console.error('gemini', r.status, JSON.stringify(data).slice(0, 500));
      return res.status(502).json({ error: 'The quiz maker is busy. Try again in a minute.' });
    }
    const text = data?.candidates?.[0]?.content?.parts?.map((p) => p.text || '').join('') || '{}';
    const out = JSON.parse(text);
    const questions = (out.questions || [])
      .filter((q) => q && q.q && Array.isArray(q.options) && q.options.length >= 2 && q.answer >= 0 && q.answer < q.options.length)
      .slice(0, count);
    if (!questions.length) return res.status(502).json({ error: "Couldn't make questions from that. Try clearer pages or a topic." });
    return res.status(200).json({ title: String(out.title || '').slice(0, 60), questions });
  } catch (e) {
    console.error(e);
    return res.status(500).json({ error: 'Something went wrong making the quiz. Try again.' });
  }
}
