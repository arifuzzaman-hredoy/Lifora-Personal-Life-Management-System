'use client';

import React, { useMemo, useState } from 'react';
import { AlertTriangle, CalendarClock, Check, Clock, RotateCcw, SkipForward } from 'lucide-react';
import { errorMessage, get, post } from '@/lib/api';
import { useApi } from '@/lib/hooks';
import { useToast } from '@/lib/toast';
import { addDays, fmtDate, fmtTime12, isoDate } from '@/lib/format';
import { Card, Empty, ErrorBox, PageHeader, Skeleton, StatusBadge, Tabs } from '@/components/ui';
import { ResourceManager, humanizeOption } from '@/components/resource-manager';

type TabKey = 'today' | 'routines' | 'activities' | 'history';

export default function RoutinePage() {
  const [tab, setTab] = useState<TabKey>('today');
  return (
    <div>
      <PageHeader
        title="Daily Routine"
        subtitle="Plan your day as timed activities, follow it live and review your adherence over time."
      />
      <Tabs<TabKey>
        value={tab}
        onChange={setTab}
        tabs={[
          { value: 'today', label: 'Today' },
          { value: 'routines', label: 'Routines' },
          { value: 'activities', label: 'Activities' },
          { value: 'history', label: 'History' },
        ]}
      />
      <div className="mt-4">
        {tab === 'today' && <TodayTab />}
        {tab === 'routines' && <RoutinesTab />}
        {tab === 'activities' && <ActivitiesTab />}
        {tab === 'history' && <HistoryTab />}
      </div>
    </div>
  );
}

type AnyRec = Record<string, any>;

function TodayTab() {
  const toast = useToast();
  const [date, setDate] = useState(isoDate());
  const { data: items, loading, error, reload } = useApi<AnyRec[]>(`/api/v1/routines/today?date=${date}`, [date]);
  const { data: conflicts, reload: reloadConflicts } = useApi<AnyRec[]>(`/api/v1/routines/conflicts?date=${date}`, [date]);
  const [busy, setBusy] = useState<number | null>(null);
  const [suggestion, setSuggestion] = useState<AnyRec | null>(null);

  const log = async (activityId: number, status: 'COMPLETED' | 'SKIPPED' | 'CLEAR') => {
    setBusy(activityId);
    try {
      await post(`/api/v1/activities/${activityId}/log`, { date, status });
      toast.success(status === 'COMPLETED' ? 'Marked as completed' : status === 'SKIPPED' ? 'Marked as skipped' : 'Log cleared');
      reload(true);
      reloadConflicts(true);
      window.dispatchEvent(new CustomEvent('lifora:data-changed'));
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(null);
    }
  };

  const suggest = async (activityId: number) => {
    try {
      const res = await get<AnyRec>(`/api/v1/routines/suggest-reschedule?activityId=${activityId}&date=${date}`);
      setSuggestion(res);
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  const done = (items || []).filter((i) => i.logStatus === 'COMPLETED').length;

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <button className="btn btn-secondary btn-sm" onClick={() => setDate(addDays(date, -1))}>
            ← Previous
          </button>
          <input type="date" className="input h-8 w-[150px] text-xs" value={date} onChange={(e) => setDate(e.target.value || isoDate())} aria-label="Routine date" />
          <button className="btn btn-secondary btn-sm" onClick={() => setDate(addDays(date, 1))}>
            Next →
          </button>
          <button className="btn btn-ghost btn-sm" onClick={() => setDate(isoDate())}>
            Today
          </button>
        </div>
        {items && (
          <span className="text-xs text-muted">
            {done} of {items.length} completed · {fmtDate(date, { long: true })}
          </span>
        )}
      </div>

      {(conflicts?.length ?? 0) > 0 && (
        <div className="rounded-md border border-warn/30 bg-warn-soft px-3.5 py-3 text-sm text-warn">
          <div className="flex items-center gap-2 font-medium">
            <AlertTriangle size={15} /> {conflicts!.length} overlapping activit{conflicts!.length === 1 ? 'y' : 'ies'} detected
          </div>
          <ul className="mt-1 space-y-0.5 pl-6 text-xs">
            {conflicts!.map((c) => (
              <li key={`${c.first.id}-${c.second.id}`} className="list-disc">{c.message}</li>
            ))}
          </ul>
        </div>
      )}

      {suggestion && (
        <div className={`rounded-md border px-3.5 py-2.5 text-sm ${suggestion.found ? 'border-accent/30 bg-accent-soft text-accent-ink' : 'border-line bg-surface text-muted'}`}>
          {suggestion.found
            ? `Suggested free slot: ${fmtDate(suggestion.date)} from ${fmtTime12(suggestion.startTime)} to ${fmtTime12(suggestion.endTime)} — ${suggestion.message || 'no conflicts'}`
            : suggestion.message || 'No free slot found within the next 7 days.'}
          <button className="btn btn-ghost btn-sm ml-2" onClick={() => setSuggestion(null)}>
            Dismiss
          </button>
        </div>
      )}

      <Card bodyClassName="p-0">
        {loading && !items ? (
          <div className="p-4">
            <Skeleton rows={5} />
          </div>
        ) : error && !items ? (
          <div className="p-4">
            <ErrorBox message={error} onRetry={() => reload()} />
          </div>
        ) : !items || items.length === 0 ? (
          <Empty
            title="No activities scheduled"
            message="Routines contain activities with days and time slots. Create a routine and add activities to see your day here."
            icon={<CalendarClock size={18} />}
          />
        ) : (
          <ul className="divide-y divide-line">
            {items.map((item) => {
              const a = item.activity;
              const completed = item.logStatus === 'COMPLETED';
              const skipped = item.logStatus === 'SKIPPED';
              return (
                <li key={a.id} className={`flex flex-wrap items-center gap-3 px-4 py-3 ${completed ? 'bg-accent-soft/20' : ''}`}>
                  <div className="w-[110px] shrink-0 text-xs tabular-nums text-muted">
                    <div className="font-medium text-ink">{fmtTime12(a.startTime)}</div>
                    <div>to {fmtTime12(a.endTime)}</div>
                  </div>
                  <div className="min-w-[180px] flex-1">
                    <div className={`text-sm font-medium ${completed || skipped ? 'text-muted line-through' : 'text-ink'}`}>{a.title}</div>
                    <div className="mt-0.5 flex flex-wrap items-center gap-x-2 gap-y-0.5 text-xs text-muted">
                      <span>{item.routineName || 'Unassigned'}</span>
                      {a.category && <span>· {a.category}</span>}
                      {a.location && <span>· {a.location}</span>}
                    </div>
                    {a.description && <p className="mt-1 text-xs text-muted">{a.description}</p>}
                  </div>
                  <StatusBadge value={item.status} />
                  <div className="flex items-center gap-1.5">
                    {!completed && (
                      <button className="btn btn-primary btn-sm" disabled={busy === a.id} onClick={() => log(a.id, 'COMPLETED')} title="Mark completed">
                        <Check size={13} /> Done
                      </button>
                    )}
                    {!skipped && !completed && (
                      <button className="btn btn-secondary btn-sm" disabled={busy === a.id} onClick={() => log(a.id, 'SKIPPED')} title="Mark skipped">
                        <SkipForward size={13} /> Skip
                      </button>
                    )}
                    {(completed || skipped) && (
                      <button className="btn btn-ghost btn-sm" disabled={busy === a.id} onClick={() => log(a.id, 'CLEAR')} title="Clear log">
                        <RotateCcw size={13} /> Undo
                      </button>
                    )}
                    <button className="icon-btn h-7 w-7" onClick={() => suggest(a.id)} title="Suggest a free time slot" aria-label="Suggest reschedule">
                      <Clock size={14} />
                    </button>
                  </div>
                </li>
              );
            })}
          </ul>
        )}
      </Card>
    </div>
  );
}

function RoutinesTab() {
  return (
    <ResourceManager<AnyRec>
      resource="routines"
      title="Routines"
      createLabel="Add routine"
      emptyTitle="No routines yet"
      emptyMessage="Group related activities into a routine such as Morning Routine or Study Routine."
      searchText={(r) => `${r.name} ${r.description || ''}`}
      searchPlaceholder="Search routines…"
      defaultValues={{ active: true }}
      fields={[
        { key: 'name', label: 'Routine name', required: true, placeholder: 'e.g. Morning Routine' },
        { key: 'active', label: 'Active (shown in today view)', type: 'checkbox', default: true },
        { key: 'description', label: 'Description', type: 'textarea', rows: 3, placeholder: 'What is this routine for?' },
      ]}
      columns={[
        { key: 'name', label: 'Name' },
        { key: 'description', label: 'Description', render: (r) => <span className="text-muted">{r.description || '—'}</span> },
        { key: 'active', label: 'Status', render: (r) => <StatusBadge value={r.active ? 'ACTIVE' : 'PAUSED'} /> },
      ]}
    />
  );
}

function ActivitiesTab() {
  const { data: routines } = useApi<AnyRec[]>('/api/v1/routines');
  const routineOptions = useMemo(() => (routines || []).map((r) => ({ value: r.id, label: r.name })), [routines]);
  const days = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'];
  return (
    <ResourceManager<AnyRec>
      resource="activities"
      title="Activities"
      createLabel="Add activity"
      emptyTitle="No activities yet"
      emptyMessage="Activities are time-blocked items that appear on your daily routine."
      searchText={(a) => `${a.title} ${a.category || ''} ${a.location || ''}`}
      searchPlaceholder="Search activities…"
      defaultValues={{ active: true, daysOfWeek: 'MON,TUE,WED,THU,FRI,SAT,SUN', reminderMinutes: 10 }}
      sort={(a, b) => String(a.startTime || '').localeCompare(String(b.startTime || ''))}
      fields={[
        { key: 'title', label: 'Title', required: true, placeholder: 'e.g. Morning walk' },
        { key: 'routineId', label: 'Routine', type: 'select', options: routineOptions },
        { key: 'daysOfWeek', label: 'Days of week', placeholder: 'MON,TUE,WED,THU,FRI,SAT,SUN', help: 'Comma-separated: MON,TUE,WED,THU,FRI,SAT,SUN', full: true },
        { key: 'startTime', label: 'Start time', type: 'time', required: true },
        { key: 'endTime', label: 'End time', type: 'time', required: true },
        { key: 'category', label: 'Category', placeholder: 'Health, Study, Prayer…' },
        { key: 'location', label: 'Location', placeholder: 'Home, Gym, University…' },
        { key: 'reminderMinutes', label: 'Reminder (minutes before)', type: 'number', min: 0, max: 1440 },
        { key: 'active', label: 'Active', type: 'checkbox', default: true },
        { key: 'description', label: 'Description', type: 'textarea', rows: 2 },
      ]}
      columns={[
        { key: 'title', label: 'Activity' },
        {
          key: 'startTime',
          label: 'Time',
          render: (a) => <span className="whitespace-nowrap tabular-nums">{fmtTime12(a.startTime)} – {fmtTime12(a.endTime)}</span>,
        },
        {
          key: 'daysOfWeek',
          label: 'Days',
          render: (a) => <span className="text-xs text-muted">{String(a.daysOfWeek || '').split(',').filter(Boolean).map((d: string) => d.trim().slice(0, 3)).join(', ') || 'Daily'}</span>,
        },
        { key: 'category', label: 'Category' },
        { key: 'routineId', label: 'Routine', render: (a) => routineOptions.find((o) => o.value === a.routineId)?.label || '—' },
        { key: 'active', label: 'Status', render: (a) => <StatusBadge value={a.active ? 'ACTIVE' : 'PAUSED'} /> },
      ]}
    />
  );
}

function HistoryTab() {
  const [from, setFrom] = useState(addDays(isoDate(), -14));
  const [to, setTo] = useState(isoDate());
  const { data, loading, error, reload } = useApi<AnyRec[]>(`/api/v1/routines/history?from=${from}&to=${to}`, [from, to]);
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center gap-2">
        <label className="text-xs text-muted" htmlFor="hist-from">From</label>
        <input id="hist-from" type="date" className="input h-8 w-[150px] text-xs" value={from} onChange={(e) => setFrom(e.target.value)} />
        <label className="text-xs text-muted" htmlFor="hist-to">To</label>
        <input id="hist-to" type="date" className="input h-8 w-[150px] text-xs" value={to} onChange={(e) => setTo(e.target.value)} />
        <button className="btn btn-secondary btn-sm" onClick={() => reload()}>Apply</button>
      </div>
      <Card bodyClassName="p-0">
        {loading && !data ? (
          <div className="p-4"><Skeleton rows={4} /></div>
        ) : error && !data ? (
          <div className="p-4"><ErrorBox message={error} onRetry={() => reload()} /></div>
        ) : !data || data.length === 0 ? (
          <Empty title="No routine history in this range" message="Completed or skipped activities will appear here." />
        ) : (
          <div className="overflow-x-auto">
            <table className="tbl">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Activity</th>
                  <th>Category</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {data.map((h) => (
                  <tr key={h.id}>
                    <td className="whitespace-nowrap">{fmtDate(h.date)}</td>
                    <td>{h.activityTitle}</td>
                    <td className="text-muted">{h.category || '—'}</td>
                    <td><StatusBadge value={h.status === 'COMPLETED' ? 'COMPLETED' : h.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </div>
  );
}
