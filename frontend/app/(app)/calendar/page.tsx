'use client';

import React, { useMemo, useState } from 'react';
import { CalendarDays, ChevronLeft, ChevronRight } from 'lucide-react';
import { useApi } from '@/lib/hooks';
import { useAuth } from '@/lib/auth';
import { addDays, fmtDate, fmtTime12, isoDate, pad } from '@/lib/format';
import { Card, Empty, ErrorBox, PageHeader, Skeleton, StatusBadge } from '@/components/ui';
import { ResourceManager, humanizeOption } from '@/components/resource-manager';

type AnyRec = Record<string, any>;

const WEEKDAYS_MON = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
const WEEKDAYS_SUN = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];

function toIso(d: Date): string {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

const SOURCE_STYLES: Record<string, { chip: string; dot: string; label: string }> = {
  event: { chip: 'border-accent/30 bg-accent-soft text-accent-ink', dot: 'bg-accent', label: 'Event' },
  task: { chip: 'border-line bg-canvas text-ink', dot: 'bg-muted', label: 'Task' },
  exam: { chip: 'border-danger/25 bg-danger-soft text-danger', dot: 'bg-danger', label: 'Exam' },
  assignment: { chip: 'border-warn/25 bg-warn-soft text-warn', dot: 'bg-warn', label: 'Assignment' },
  social: { chip: 'border-accent/20 bg-accent-soft/60 text-accent-ink', dot: 'bg-accent/70', label: 'Social' },
  activity: { chip: 'border-line bg-surface text-muted', dot: 'bg-subtle', label: 'Routine' },
};

export default function CalendarPage() {
  const { prefs } = useAuth();
  const now = new Date();
  const [cursor, setCursor] = useState({ year: now.getFullYear(), month: now.getMonth() });
  const [selected, setSelected] = useState(isoDate());
  const [version, setVersion] = useState(0);

  const weekStartsMonday = (prefs?.weekStart || 'MONDAY').toUpperCase() !== 'SUNDAY';
  const weekdayLabels = weekStartsMonday ? WEEKDAYS_MON : WEEKDAYS_SUN;

  const { cells, from, to } = useMemo(() => {
    const first = new Date(cursor.year, cursor.month, 1);
    const firstWeekday = first.getDay();
    const offset = weekStartsMonday ? (firstWeekday === 0 ? 6 : firstWeekday - 1) : firstWeekday;
    const arr: Date[] = [];
    for (let i = 0; i < 42; i += 1) arr.push(new Date(cursor.year, cursor.month, 1 - offset + i));
    return { cells: arr, from: toIso(arr[0]), to: toIso(arr[41]) };
  }, [cursor, weekStartsMonday]);

  const { data, loading, error, reload } = useApi<AnyRec[]>(`/api/v1/calendar?from=${from}&to=${to}`, [from, to, version]);

  const byDate = useMemo(() => {
    const map = new Map<string, AnyRec[]>();
    (data || []).forEach((item) => {
      const key = String(item.date);
      if (!map.has(key)) map.set(key, []);
      map.get(key)!.push(item);
    });
    return map;
  }, [data]);

  const todayIso = isoDate();
  const selectedItems = byDate.get(selected) || [];

  const move = (delta: number) => {
    setCursor((c) => {
      const d = new Date(c.year, c.month + delta, 1);
      return { year: d.getFullYear(), month: d.getMonth() };
    });
  };

  const goToday = () => {
    const n = new Date();
    setCursor({ year: n.getFullYear(), month: n.getMonth() });
    setSelected(isoDate());
  };

  return (
    <div className="space-y-4">
      <PageHeader
        title="Calendar"
        subtitle="One timeline for your events, tasks, exams, assignment deadlines, social occasions and routine activities — all pulled from your real LIFORA data."
      />

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-[1fr_320px]">
        <Card bodyClassName="p-0">
          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-line px-3.5 py-2.5">
            <div className="flex items-center gap-1.5">
              <button className="icon-btn h-8 w-8" onClick={() => move(-1)} aria-label="Previous month" title="Previous month">
                <ChevronLeft size={16} />
              </button>
              <button className="icon-btn h-8 w-8" onClick={() => move(1)} aria-label="Next month" title="Next month">
                <ChevronRight size={16} />
              </button>
              <h2 className="ml-1 text-base font-semibold text-ink">
                {MONTHS[cursor.month]} {cursor.year}
              </h2>
            </div>
            <div className="flex items-center gap-2">
              {loading && <span className="text-2xs text-muted">Loading…</span>}
              <button className="btn btn-secondary btn-sm" onClick={goToday}>Today</button>
            </div>
          </div>

          {error && !data ? (
            <div className="p-4"><ErrorBox message={error} onRetry={() => reload()} /></div>
          ) : (
            <>
              <div className="grid grid-cols-7 border-b border-line bg-canvas/50 text-center text-2xs font-semibold uppercase tracking-wide text-muted">
                {weekdayLabels.map((d) => (
                  <div key={d} className="px-1 py-2">{d}</div>
                ))}
              </div>
              <div className="grid grid-cols-7">
                {cells.map((date, idx) => {
                  const iso = toIso(date);
                  const items = byDate.get(iso) || [];
                  const inMonth = date.getMonth() === cursor.month;
                  const isToday = iso === todayIso;
                  const isSelected = iso === selected;
                  const shown = items.slice(0, 3);
                  return (
                    <button
                      key={iso}
                      onClick={() => setSelected(iso)}
                      className={`min-h-[98px] border-b border-r border-line p-1.5 text-left align-top transition-colors ${
                        idx % 7 === 6 ? 'border-r-0' : ''
                      } ${isSelected ? 'bg-accent-soft/40 ring-1 ring-inset ring-accent/40' : 'hover:bg-canvas/60'} ${inMonth ? '' : 'bg-canvas/30'}`}
                      aria-label={`${fmtDate(iso, { long: true, withYear: true })} — ${items.length} item${items.length === 1 ? '' : 's'}`}
                      aria-pressed={isSelected}
                    >
                      <div className="flex items-center justify-between">
                        <span
                          className={`inline-flex h-6 w-6 items-center justify-center rounded-full text-xs tabular-nums ${
                            isToday ? 'bg-accent font-semibold text-white' : inMonth ? 'text-ink' : 'text-subtle'
                          }`}
                        >
                          {date.getDate()}
                        </span>
                        {items.length > 3 && <span className="text-2xs text-muted">+{items.length - 3}</span>}
                      </div>
                      <div className="mt-1 space-y-0.5">
                        {shown.map((item) => {
                          const style = SOURCE_STYLES[item.source] || SOURCE_STYLES.event;
                          const done = item.status === 'DONE' || item.status === 'COMPLETED' || item.status === 'CANCELLED';
                          return (
                            <div
                              key={`${item.source}-${item.id}-${item.title}`}
                              className={`truncate rounded border px-1 py-0.5 text-[10px] leading-tight ${style.chip} ${done ? 'opacity-55 line-through' : ''}`}
                            >
                              {item.startTime && !item.startTime.startsWith('00:00') ? `${String(item.startTime).slice(0, 5)} ` : ''}
                              {item.title}
                            </div>
                          );
                        })}
                      </div>
                    </button>
                  );
                })}
              </div>
            </>
          )}

          <div className="flex flex-wrap items-center gap-x-4 gap-y-1.5 border-t border-line px-3.5 py-2.5 text-2xs text-muted">
            {Object.entries(SOURCE_STYLES).map(([key, s]) => (
              <span key={key} className="inline-flex items-center gap-1.5">
                <span className={`h-2 w-2 rounded-full ${s.dot}`} /> {s.label}
              </span>
            ))}
          </div>
        </Card>

        <div className="space-y-4">
          <Card
            title={
              <span>
                {fmtDate(selected, { long: true, withYear: true })}
                {selected === todayIso ? ' · Today' : ''}
              </span>
            }
            bodyClassName="p-0"
          >
            {loading && !data ? (
              <div className="p-4"><Skeleton rows={4} /></div>
            ) : selectedItems.length === 0 ? (
              <Empty title="Nothing scheduled" message="No events, tasks, exams, classes or routine activities on this day." icon={<CalendarDays size={18} />} />
            ) : (
              <ul className="max-h-[420px] divide-y divide-line overflow-y-auto">
                {selectedItems.map((item) => {
                  const style = SOURCE_STYLES[item.source] || SOURCE_STYLES.event;
                  return (
                    <li key={`${item.source}-${item.id}-${item.date}-${item.title}`} className="flex gap-2.5 px-3.5 py-2.5">
                      <span className={`mt-1.5 h-2 w-2 shrink-0 rounded-full ${style.dot}`} />
                      <div className="min-w-0 flex-1">
                        <div className="text-sm font-medium text-ink">{item.title}</div>
                        <div className="mt-0.5 text-xs text-muted">
                          {item.startTime ? fmtTime12(item.startTime) : 'All day'}
                          {item.endTime ? ` – ${fmtTime12(item.endTime)}` : ''}
                          {item.detail ? ` · ${item.detail}` : ''}
                        </div>
                        <div className="mt-1 flex flex-wrap items-center gap-1.5">
                          <span className="badge bg-canvas text-muted">{style.label}</span>
                          <StatusBadge value={item.status} />
                        </div>
                      </div>
                    </li>
                  );
                })}
              </ul>
            )}
          </Card>

          <Card title="Next 7 days">
            <NextSevenDays byDate={byDate} today={todayIso} onPick={(d) => {
              setSelected(d);
              const dt = new Date(`${d}T00:00:00`);
              if (!isNaN(dt.getTime())) setCursor({ year: dt.getFullYear(), month: dt.getMonth() });
            }} />
          </Card>
        </div>
      </div>

      <ResourceManager<AnyRec>
        resource="events"
        title="Events"
        createLabel="Add event"
        refreshKey={version}
        emptyTitle="No events yet"
        emptyMessage="Add meetings, classes, appointments or personal events with a date, time and optional reminder."
        searchText={(e) => `${e.title} ${e.description || ''} ${e.location || ''} ${e.eventType || ''}`}
        searchPlaceholder="Search events…"
        defaultValues={{ eventType: 'EVENT', allDay: false, recurrence: 'NONE', reminderMinutes: 15 }}
        onChanged={() => setVersion((v) => v + 1)}
        fields={[
          { key: 'title', label: 'Event title', required: true, placeholder: 'e.g. Project demo meeting' },
          { key: 'eventType', label: 'Type', type: 'select', options: humanizeOption(['EVENT', 'MEETING', 'CLASS', 'APPOINTMENT', 'REMINDER', 'OTHER']), default: 'EVENT' },
          { key: 'startAt', label: 'Starts at', type: 'datetime', required: true },
          { key: 'endAt', label: 'Ends at', type: 'datetime' },
          { key: 'allDay', label: 'All day', type: 'checkbox', default: false },
          { key: 'location', label: 'Location', placeholder: 'Room, address or link' },
          { key: 'recurrence', label: 'Recurrence', type: 'select', options: humanizeOption(['NONE', 'DAILY', 'WEEKLY', 'MONTHLY', 'YEARLY']), default: 'NONE' },
          { key: 'reminderMinutes', label: 'Reminder (minutes before)', type: 'number', min: 0, max: 10080, default: 15 },
          { key: 'description', label: 'Description', type: 'textarea', rows: 3 },
        ]}
        columns={[
          { key: 'title', label: 'Event', render: (e) => <div><div className="font-medium">{e.title}</div>{e.location && <div className="text-xs text-muted">{e.location}</div>}</div> },
          { key: 'eventType', label: 'Type', render: (e) => <StatusBadge value={e.eventType} /> },
          { key: 'startAt', label: 'Starts', render: (e) => `${fmtDate(e.startAt)}${e.allDay ? ' · all day' : e.startAt ? ` · ${fmtTime12(new Date(e.startAt).toTimeString().slice(0, 8))}` : ''}` },
          { key: 'endAt', label: 'Ends', render: (e) => (e.allDay ? '—' : fmtDate(e.endAt)) },
          { key: 'recurrence', label: 'Recurrence' },
          { key: 'reminderMinutes', label: 'Reminder', render: (e) => (e.reminderMinutes != null ? `${e.reminderMinutes} min before` : '—') },
        ]}
      />
    </div>
  );
}

function NextSevenDays({
  byDate,
  today,
  onPick,
}: {
  byDate: Map<string, AnyRec[]>;
  today: string;
  onPick: (date: string) => void;
}) {
  const days: { date: string; items: AnyRec[] }[] = [];
  for (let i = 0; i < 7; i += 1) {
    const date = addDays(today, i);
    days.push({ date, items: byDate.get(date) || [] });
  }
  const total = days.reduce((sum, d) => sum + d.items.length, 0);
  if (total === 0) {
    return <p className="text-xs text-muted">No items in the next 7 days.</p>;
  }
  return (
    <ul className="space-y-1">
      {days.map((d) => (
        <li key={d.date}>
          <button
            onClick={() => onPick(d.date)}
            className="flex w-full items-center justify-between gap-2 rounded px-2 py-1.5 text-left text-xs hover:bg-canvas"
          >
            <span className="font-medium text-ink">
              {d.date === today ? 'Today' : fmtDate(d.date, { withYear: false })}
            </span>
            <span className="flex items-center gap-1">
              {d.items.slice(0, 4).map((item, i) => {
                const style = SOURCE_STYLES[item.source] || SOURCE_STYLES.event;
                return <span key={i} className={`h-2 w-2 rounded-full ${style.dot}`} title={item.title} />;
              })}
              <span className="ml-1 tabular-nums text-muted">{d.items.length}</span>
            </span>
          </button>
        </li>
      ))}
    </ul>
  );
}
