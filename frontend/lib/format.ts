export function pad(n: number): string {
  return n < 10 ? `0${n}` : String(n);
}

/** Local date as YYYY-MM-DD (never use toISOString for calendar dates: timezone shift bug). */
export function isoDate(d: Date = new Date()): string {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

export function addDays(dateStr: string, days: number): string {
  const [y, m, d] = dateStr.split('-').map(Number);
  const dt = new Date(y, (m || 1) - 1, d || 1);
  dt.setDate(dt.getDate() + days);
  return isoDate(dt);
}

export function parseDate(dateStr?: string | null): Date | null {
  if (!dateStr) return null;
  // Accept YYYY-MM-DD or full ISO instant
  if (/^\d{4}-\d{2}-\d{2}$/.test(dateStr)) {
    const [y, m, d] = dateStr.split('-').map(Number);
    return new Date(y, m - 1, d);
  }
  const dt = new Date(dateStr);
  return isNaN(dt.getTime()) ? null : dt;
}

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const DAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
const BN_MONTHS = ['জানুয়ারি', 'ফেব্রুয়ারি', 'মার্চ', 'এপ্রিল', 'মে', 'জুন', 'জুলাই', 'আগস্ট', 'সেপ্টেম্বর', 'অক্টোবর', 'নভেম্বর', 'ডিসেম্বর'];
const BN_DAYS = ['রবি', 'সোম', 'মঙ্গল', 'বুধ', 'বৃহস্পতি', 'শুক্র', 'শনি'];
const BN_DIGITS = ['০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯'];

/** Current interface language derived from the document element (defaults to English). */
export function uiLang(): 'en' | 'bn' {
  if (typeof document !== 'undefined' && document.documentElement?.lang === 'bn') return 'bn';
  return 'en';
}

export function toBnDigits(value: string | number): string {
  return String(value).replace(/\d/g, (d) => BN_DIGITS[Number(d)]);
}

function localizeDigits(value: string | number, lang: 'en' | 'bn'): string {
  return lang === 'bn' ? toBnDigits(value) : String(value);
}

export function fmtDate(value?: string | null, opts: { withYear?: boolean; long?: boolean } = {}): string {
  const d = parseDate(value);
  if (!d) return '—';
  const lang = uiLang();
  const withYear = opts.withYear !== false;
  const months = lang === 'bn' ? BN_MONTHS : MONTHS;
  const days = lang === 'bn' ? BN_DAYS : DAYS;
  const day = localizeDigits(String(d.getDate()), lang);
  const year = localizeDigits(String(d.getFullYear()), lang);
  if (opts.long) {
    return `${days[d.getDay()]}, ${day} ${months[d.getMonth()]}${withYear ? ' ' + year : ''}`;
  }
  return `${day} ${months[d.getMonth()]}${withYear ? ' ' + year : ''}`;
}

export function fmtDateTime(value?: string | null): string {
  const d = parseDate(value);
  if (!d) return '—';
  const lang = uiLang();
  const time = localizeDigits(`${pad(d.getHours())}:${pad(d.getMinutes())}`, lang);
  return `${fmtDate(isoDate(d))}, ${time}`;
}

export function fmtTime12(value?: string | null): string {
  if (!value) return '';
  const m = value.match(/^(\d{1,2}):(\d{2})/);
  if (!m) return value;
  const lang = uiLang();
  let h = Number(m[1]);
  const min = m[2];
  const ampm = lang === 'bn' ? (h >= 12 ? 'অপরাহ্ন' : 'পূর্বাহ্ন') : h >= 12 ? 'PM' : 'AM';
  h = h % 12 || 12;
  return `${localizeDigits(h, lang)}:${localizeDigits(min, lang)} ${ampm}`;
}

export function fmtTime(value?: string | null): string {
  if (!value) return '';
  return value.slice(0, 5);
}

export function relativeTime(value?: string | null): string {
  const d = parseDate(value);
  if (!d) return '';
  const diff = Date.now() - d.getTime();
  const abs = Math.abs(diff);
  const mins = Math.floor(abs / 60000);
  const lang = uiLang();
  if (mins < 1) return lang === 'bn' ? 'এইমাত্র' : 'just now';
  if (mins < 60) return lang === 'bn' ? `${toBnDigits(mins)} মিনিট আগে` : `${mins}m ago`;
  const hrs = Math.floor(mins / 60);
  if (hrs < 24) return lang === 'bn' ? `${toBnDigits(hrs)} ঘণ্টা আগে` : `${hrs}h ago`;
  const days = Math.floor(hrs / 24);
  if (days < 7) return lang === 'bn' ? `${toBnDigits(days)} দিন আগে` : `${days}d ago`;
  return fmtDate(value);
}

export function fmtMinutes(mins?: number | null): string {
  if (mins === null || mins === undefined) return '—';
  const m = Math.round(mins);
  const lang = uiLang();
  if (m < 60) return lang === 'bn' ? `${toBnDigits(m)} মি.` : `${m}m`;
  const h = Math.floor(m / 60);
  const r = m % 60;
  if (lang === 'bn') return r === 0 ? `${toBnDigits(h)} ঘ.` : `${toBnDigits(h)} ঘ. ${toBnDigits(r)} মি.`;
  return r === 0 ? `${h}h` : `${h}h ${r}m`;
}

export function fmtNumber(n?: number | null, dec = 0): string {
  if (n === null || n === undefined || isNaN(Number(n))) return '0';
  const locale = uiLang() === 'bn' ? 'bn-BD' : 'en-US';
  try {
    return Number(n).toLocaleString(locale, { minimumFractionDigits: dec, maximumFractionDigits: dec });
  } catch {
    return localizeDigits(Number(n).toLocaleString('en-US', { minimumFractionDigits: dec, maximumFractionDigits: dec }), uiLang());
  }
}

export function fmtMoney(n?: number | string | null, currency = 'BDT'): string {
  const v = Number(n || 0);
  const locale = uiLang() === 'bn' ? 'bn-BD' : 'en-US';
  try {
    return new Intl.NumberFormat(locale, { style: 'currency', currency, maximumFractionDigits: v % 1 === 0 ? 0 : 2 }).format(v);
  } catch {
    return `${currency} ${v.toFixed(2)}`;
  }
}

export function toTitle(s?: string | null): string {
  if (!s) return '';
  return s
    .replace(/_/g, ' ')
    .toLowerCase()
    .replace(/\b\w/g, (c) => c.toUpperCase());
}

export function initials(name?: string | null): string {
  if (!name) return 'L';
  const parts = name.trim().split(/\s+/);
  return ((parts[0]?.[0] || '') + (parts.length > 1 ? parts[parts.length - 1][0] : '')).toUpperCase();
}

/** Convert an ISO instant to a value usable in <input type="datetime-local"> (local timezone). */
export function toLocalInput(value?: string | null): string {
  const d = parseDate(value);
  if (!d) return '';
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export function fromLocalInput(value?: string | null): string | null {
  if (!value) return null;
  const d = new Date(value);
  return isNaN(d.getTime()) ? null : d.toISOString();
}

export function monthKey(d: Date = new Date()): string {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}`;
}

export function daysInMonth(year: number, monthIndex: number): number {
  return new Date(year, monthIndex + 1, 0).getDate();
}

export function greetingPart(): 'morning' | 'afternoon' | 'evening' {
  const h = new Date().getHours();
  if (h < 12) return 'morning';
  if (h < 17) return 'afternoon';
  return 'evening';
}
