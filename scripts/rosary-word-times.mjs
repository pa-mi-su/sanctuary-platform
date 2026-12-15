// Convert local whisper.cpp -ojf -sow -ml 1 output into Admin's word-timings JSON.
// This does not send audio anywhere, change the written prayer, or publish anything.
import { readFileSync } from 'node:fs';
const input = process.argv[2];
if (!input) throw Error('Usage: node scripts/rosary-word-times.mjs recording.json');
const words = [];
for (const segment of JSON.parse(readFileSync(input,'utf8')).transcription) {
  const text = segment.text.trim();
  if (!text || !/[\p{L}\p{N}]/u.test(text)) continue;
  const tokens = segment.tokens.filter(token => !token.text.startsWith('[_'));
  if (!tokens.length || text.length>120 || !Number.isFinite(segment.offsets.from)) throw Error('Expected whisper.cpp word timestamp output.');
  words.push({text,ms:segment.offsets.from,confidence:tokens.reduce((n,t)=>n+t.p,0)/tokens.length});
}
if(!words.length) throw Error('No timed words in file.');
process.stdout.write(JSON.stringify(words));
