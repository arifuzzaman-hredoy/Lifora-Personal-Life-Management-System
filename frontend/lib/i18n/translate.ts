import phrasesBn from './phrases-bn.json';
import overridesBn from './overrides-bn.json';

export type Lang = 'en' | 'bn';

/**
 * Centralized Bangla phrase dictionary (English UI string -> natural Bangla).
 * Keys with `{x}` are dynamic templates; every `{x}` captures one runtime value.
 * `overrides-bn.json` carries hand-curated terms that take precedence over the bulk dictionary.
 */
export const phraseDictionary: Record<string, string> = {
  ...(phrasesBn as Record<string, string>),
  ...(overridesBn as Record<string, string>),
};

const exact = new Map<string, string>();
const lower = new Map<string, string>();
type Template = { regex: RegExp; translation: string };
const templates: Template[] = [];

function escapeRegex(s: string): string {
  return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

for (const [key, value] of Object.entries(phraseDictionary)) {
  if (!key || !value) continue;
  const normalizedKey = key.replace(/\s+/g, ' ').trim();
  if (normalizedKey.includes('{x}')) {
    const parts = normalizedKey.split('{x}');
    const pattern = '^' + parts.map(escapeRegex).join('(.+?)') + '$';
    templates.push({ regex: new RegExp(pattern), translation: value });
  } else {
    exact.set(normalizedKey, value);
    if (!lower.has(normalizedKey.toLowerCase())) lower.set(normalizedKey.toLowerCase(), value);
  }
}
// Longer literal templates first so specific sentences win over generic ones.
templates.sort((a, b) => b.regex.source.length - a.regex.source.length);

function directTranslation(text: string): string | undefined {
  const normalized = text.replace(/\s+/g, ' ').trim();
  if (!normalized) return undefined;
  return exact.get(normalized) ?? lower.get(normalized.toLowerCase());
}

function applyTemplate(translation: string, groups: string[]): string {
  let i = 0;
  return translation.replace(/\{x\}/g, () => {
    const group = i < groups.length ? groups[i++] : '';
    return directTranslation(group) ?? group;
  });
}

/** Translates a single UI string. Returns the input unchanged for English or unknown phrases. */
export function translateUiText(raw: string, lang: Lang): string {
  if (lang !== 'bn' || !raw) return raw;
  if (!/[A-Za-z]/.test(raw)) return raw;
  const m = /^(\s*)([\s\S]*?)(\s*)$/.exec(raw);
  if (!m) return raw;
  const [, lead, core, trail] = m;
  if (!core) return raw;
  const normalized = core.replace(/\s+/g, ' ').trim();
  if (!normalized) return raw;

  let translated = exact.get(normalized) ?? lower.get(normalized.toLowerCase());
  if (translated === undefined) {
    for (const template of templates) {
      const tm = template.regex.exec(normalized);
      if (tm) {
        translated = applyTemplate(template.translation, tm.slice(1).map((g) => g.trim()));
        break;
      }
    }
  }
  if (translated === undefined || translated === normalized) return raw;
  return lead + translated + trail;
}

export function hasPhrase(text: string): boolean {
  return exact.has(text.replace(/\s+/g, ' ').trim());
}

export const phraseCount = Object.keys(phraseDictionary).length;
