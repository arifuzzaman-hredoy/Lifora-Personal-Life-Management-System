import test from 'node:test';
import assert from 'node:assert/strict';
import { fmtDate, fmtDateTime, fmtMinutes, fmtMoney, fmtNumber, fmtTime12, relativeTime, toBnDigits } from '../lib/format.ts';

test('Bangla locale formats dates, times and numbers with Bengali digits', () => {
  globalThis.document = { documentElement: { lang: 'bn' } };
  try {
    assert.equal(toBnDigits('2026'), '২০২৬');
    assert.equal(fmtDate('2026-08-15'), '১৫ আগস্ট ২০২৬');
    assert.equal(fmtDate('2026-08-15', { long: true }), 'শনি, ১৫ আগস্ট ২০২৬');
    assert.equal(fmtTime12('13:45'), '১:৪৫ অপরাহ্ন');
    assert.equal(fmtTime12('09:05'), '৯:০৫ পূর্বাহ্ন');
    assert.equal(fmtMinutes(95), '১ ঘ. ৩৫ মি.');
    assert.match(fmtNumber(1234), /[০-৯]/);
    assert.match(fmtMoney(1500, 'BDT'), /[০-৯]/);
    assert.ok(relativeTime(new Date(Date.now() - 5 * 60000).toISOString()).includes('মিনিট আগে'));
    assert.match(fmtDateTime('2026-08-15T09:05:00'), /১৫ আগস্ট ২০২৬, ০৯:০৫/);
  } finally {
    delete globalThis.document;
  }
  assert.equal(fmtDate('2026-08-15'), '15 Aug 2026');
});
