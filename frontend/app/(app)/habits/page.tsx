'use client';

import React, { useState } from 'react';
import { CheckCircle2, Circle, Flame, ListChecks } from 'lucide-react';
import { errorMessage, post } from '@/lib/api';
import { useApi } from '@/lib/hooks';
import { useToast } from '@/lib/toast';
import { addDays, fmtDate, isoDate } from '@/lib/format';
import { Card, Empty, ErrorBox, PageHeader, Progress, Skeleton, StatusBadge } from '@/components/ui';
import { ResourceManager } from '@/components/resource-manager';

type AnyRec = Record<string, any>;

export default function HabitsPage() {
  const [version, setVersion] = useState(0);
  return (
    <div className="space-y-5">
      <PageHeader title="Habit Tracker" subtitle="Build consistency with daily and weekly habits, streaks and a visual check-in history." />
      <HabitToday version={version} />
      <ResourceManager<AnyRec>
        resource="habits"
        title="Manage habits"
        createLabel="Add habit"
        emptyTitle="No habits yet"
        emptyMessage="Create your first habit, e.g. Read 20 minutes, Drink 8 glasses of water or Walk 30 minutes."
        searchText={(h) => `${h.name} ${h.category || ''} ${h.description || ''}`}
        searchPlaceholder="Search habits…"
        defaultValues={{ active: true, frequency: 'DAILY', targetPerPeriod: 1 }}
        onChanged={() => setVersion((v) => v + 1)}
        fields={[
          { key: 'name', label: 'Habit name', required: true, placeholder: 'e.g. Read 20 minutes' },
          { key: 'category', label: 'Category', placeholder: 'Health, Study, Faith…' },
          {
            key: 'frequency',
            label: 'Frequency',
            type: 'select',
            options: [
              { value: 'DAILY', label: 'Daily' },
              { value: 'WEEKLY', label: 'Weekly' },
            ],
            default: 'DAILY',
          },
          { key: 'targetPerPeriod', label: 'Target per period', type: 'number', min: 1, max: 100, default: 1, help: 'Times per day or per week depending on frequency.' },
          { key: 'reminderTime', label: 'Reminder time', type: 'time' },
          { key: 'active', label: 'Active', type: 'checkbox', default: true },
          { key: 'description', label: 'Description', type: 'textarea', rows: 2 },
        ]}
        columns={[
          { key: 'name', label: 'Habit' },
          { key: 'category', label: 'Category' },
          { key: 'frequency', label: 'Frequency', render: (h) => <StatusBadge value={h.frequency || 'DAILY'} /> },
          { key: 'targetPerPeriod', label: 'Target' },
          { key: 'reminderTime', label: 'Reminder', render: (h) => h.reminderTime ? String(h.reminderTime).slice(0, 5) : '—' },
          { key: 'active', label: 'Status', render: (h) => <StatusBadge value={h.active ? 'ACTIVE' : 'PAUSED'} /> },
        ]}
      />
    </div>
  );
}

function HabitToday({ version }: { version: number }) {
  const toast = useToast();
  const [date, setDate] = useState(isoDate());
  const { data, loading, error, reload } = useApi<AnyRec[]>('/api/v1/habits/overview', [version]);
  const [busy, setBusy] = useState<number | null>(null);

  const toggle = async (habitId: number) => {
    setBusy(habitId);
    try {
      const res = await post<{ completed: boolean; currentStreak: number; periodCompleted: number; periodTarget: number }>(
        `/api/v1/habits/${habitId}/toggle?date=${date}`,
        {},
      );
      toast.success(res.completed ? `Checked in — ${res.currentStreak} day streak` : 'Check-in removed');
      await reload(true);
      window.dispatchEvent(new CustomEvent('lifora:data-changed'));
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(null);
    }
  };

  const last7 = Array.from({ length: 7 }, (_, i) => addDays(isoDate(), i - 6));
  const active = (data || []).filter((h) => h.habit.active);

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="section-title">Habits &amp; streaks</h2>
        <div className="flex items-center gap-2">
          <label htmlFor="habit-date" className="text-xs text-muted">Check-in date</label>
          <input id="habit-date" type="date" className="input h-8 w-[150px] text-xs" value={date} max={isoDate()} onChange={(e) => setDate(e.target.value || isoDate())} />
        </div>
      </div>

      {loading && !data ? (
        <Card><Skeleton rows={4} /></Card>
      ) : error && !data ? (
        <ErrorBox message={error} onRetry={() => reload()} />
      ) : active.length === 0 ? (
        <Card>
          <Empty title="No active habits yet" message="Add a habit below to start tracking daily check-ins and streaks." icon={<ListChecks size={18} />} />
        </Card>
      ) : (
        <div className="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-3">
          {active.map((h) => {
            const doneOnDate = date === isoDate() ? h.todayCompleted : Boolean(h.logs?.find((l: AnyRec) => l.date === date && l.completed));
            const logMap = new Map<string, boolean>((h.logs || []).map((l: AnyRec) => [l.date, Boolean(l.completed)]));
            return (
              <div key={h.habit.id} className={`card p-4 ${doneOnDate ? 'border-accent/40' : ''}`}>
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="truncate text-sm font-semibold text-ink">{h.habit.name}</div>
                    <div className="mt-0.5 text-xs text-muted">
                      {h.habit.category || 'General'} · {String(h.habit.frequency || 'DAILY').toLowerCase()}
                    </div>
                  </div>
                  <button
                    onClick={() => toggle(h.habit.id)}
                    disabled={busy === h.habit.id}
                    className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-full border transition-colors ${
                      doneOnDate ? 'border-accent bg-accent text-white' : 'border-line-strong text-subtle hover:border-accent hover:text-accent'
                    }`}
                    title={doneOnDate ? 'Remove check-in' : 'Mark done'}
                    aria-label={doneOnDate ? `Remove check-in for ${h.habit.name}` : `Check in ${h.habit.name}`}
                    aria-pressed={doneOnDate}
                  >
                    {doneOnDate ? <CheckCircle2 size={18} /> : <Circle size={18} />}
                  </button>
                </div>

                <div className="mt-3">
                  <div className="flex items-center justify-between text-xs">
                    <span className="text-muted">
                      This {String(h.habit.frequency || 'DAILY').toLowerCase() === 'weekly' ? 'week' : 'day'}: {h.periodCompleted}/{h.periodTarget}
                    </span>
                    <span className="font-medium tabular-nums text-ink">{Math.round(h.periodProgress || 0)}%</span>
                  </div>
                  <Progress value={h.periodProgress || 0} className="mt-1.5" tone={h.periodProgress >= 100 ? 'accent' : undefined} />
                </div>

                <div className="mt-3 flex items-center justify-between gap-2 rounded border border-line bg-canvas/50 px-2.5 py-1.5 text-xs">
                  <span className="flex items-center gap-1.5 text-ink">
                    <Flame size={13} className="text-warn" /> <strong className="tabular-nums">{h.currentStreak}</strong> day streak
                  </span>
                  <span className="text-muted">Best {h.bestStreak}d · {Math.round(h.completionRate || 0)}% rate</span>
                </div>

                <div className="mt-3 flex items-center justify-between gap-1">
                  {last7.map((d) => {
                    const isDone = Boolean(logMap.get(d));
                    const isToday = d === isoDate();
                    return (
                      <div key={d} className="flex flex-1 flex-col items-center gap-1" title={`${fmtDate(d)}: ${isDone ? 'completed' : 'not completed'}`}>
                        <span
                          className={`flex h-5 w-5 items-center justify-center rounded text-[10px] ${
                            isDone ? 'bg-accent text-white' : isToday ? 'border border-accent text-accent' : 'border border-line bg-surface text-subtle'
                          }`}
                        >
                          {isDone ? '✓' : ''}
                        </span>
                        <span className="text-[10px] text-subtle">{fmtDate(d, { withYear: false }).slice(0, 2)}</span>
                      </div>
                    );
                  })}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
