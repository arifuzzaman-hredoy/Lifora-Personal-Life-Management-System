import test from 'node:test';
import assert from 'node:assert/strict';
import {
  addDays,
  daysInMonth,
  fmtDate,
  fmtMinutes,
  fmtMoney,
  fmtNumber,
  fmtTime12,
  initials,
  isoDate,
  monthKey,
  pad,
  parseDate,
  toTitle,
} from '../lib/format.ts';

test('pad and isoDate format local dates as YYYY-MM-DD', () => {
  assert.equal(pad(3), '03');
  assert.equal(pad(12), '12');
  assert.equal(isoDate(new Date(2026, 0, 5)), '2026-01-05');
  assert.equal(isoDate(new Date(2026, 11, 31)), '2026-12-31');
});

test('addDays crosses month and year boundaries without timezone drift', () => {
  assert.equal(addDays('2026-01-31', 1), '2026-02-01');
  assert.equal(addDays('2026-12-31', 1), '2027-01-01');
  assert.equal(addDays('2026-03-01', -1), '2026-02-28');
  assert.equal(addDays('2024-03-01', -1), '2024-02-29');
});

test('parseDate handles calendar dates and ISO instants', () => {
  const d = parseDate('2026-08-15');
  assert.ok(d);
  assert.equal(d.getFullYear(), 2026);
  assert.equal(d.getMonth(), 7);
  assert.equal(d.getDate(), 15);
  assert.equal(parseDate(''), null);
  assert.equal(parseDate(null), null);
  assert.equal(parseDate('not-a-date'), null);
});

test('fmtDate renders short and long forms', () => {
  assert.equal(fmtDate('2026-08-15'), '15 Aug 2026');
  assert.equal(fmtDate('2026-08-15', { withYear: false }), '15 Aug');
  assert.equal(fmtDate('2026-08-15', { long: true }), 'Sat, 15 Aug 2026');
  assert.equal(fmtDate('2026-08-15', { long: true, withYear: false }), 'Sat, 15 Aug');
  assert.equal(fmtDate(null), '—');
});

test('fmtTime12 converts 24-hour times to 12-hour format', () => {
  assert.equal(fmtTime12('00:00'), '12:00 AM');
  assert.equal(fmtTime12('09:05'), '9:05 AM');
  assert.equal(fmtTime12('12:30'), '12:30 PM');
  assert.equal(fmtTime12('13:45:00'), '1:45 PM');
  assert.equal(fmtTime12(''), '');
});

test('fmtMinutes renders compact hour/minute durations', () => {
  assert.equal(fmtMinutes(0), '0m');
  assert.equal(fmtMinutes(45), '45m');
  assert.equal(fmtMinutes(60), '1h');
  assert.equal(fmtMinutes(95), '1h 35m');
  assert.equal(fmtMinutes(null), '—');
});

test('fmtNumber and fmtMoney format values safely', () => {
  assert.equal(fmtNumber(1234.5, 1), '1,234.5');
  assert.equal(fmtNumber(null), '0');
  assert.match(fmtMoney(1500, 'BDT'), /1,500/);
  assert.match(fmtMoney(12.5, 'USD'), /12\.5/);
  assert.match(fmtMoney(100, 'NOT_A_CURRENCY'), /NOT_A_CURRENCY 100\.00/);
});

test('toTitle, initials, monthKey and daysInMonth behave consistently', () => {
  assert.equal(toTitle('IN_PROGRESS'), 'In Progress');
  assert.equal(initials('Arifuzzaman Hredoy'), 'AH');
  assert.equal(initials('Lifora'), 'L');
  assert.equal(initials(''), 'L');
  assert.equal(monthKey(new Date(2026, 4, 20)), '2026-05');
  assert.equal(daysInMonth(2024, 1), 29);
  assert.equal(daysInMonth(2026, 1), 28);
  assert.equal(daysInMonth(2026, 11), 31);
});
