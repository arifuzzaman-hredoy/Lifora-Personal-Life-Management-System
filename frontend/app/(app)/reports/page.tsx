'use client';

import React, { useMemo, useState } from 'react';
import { BarChart3, Lightbulb, ListChecks, Printer, Sparkles } from 'lucide-react';
import { useApi } from '@/lib/hooks';
import { useAuth } from '@/lib/auth';
import { addDays, fmtDate, fmtMinutes, fmtMoney, fmtNumber, isoDate, monthKey } from '@/lib/format';
import { Card, Empty, ErrorBox, PageHeader, Progress, Skeleton, Stat, Tabs } from '@/components/ui';

type AnyRec = Record<string, any>;
type PeriodKey = 'daily' | 'weekly' | 'monthly' | 'range';

export default function ReportsPage() {
  const [period, setPeriod] = useState<PeriodKey>('weekly');
  const [day, setDay] = useState(isoDate());
  const [weekEnd, setWeekEnd] = useState(isoDate());
  const [month, setMonth] = useState(monthKey());
  const [from, setFrom] = useState(addDays(isoDate(), -29));
  const [dayTo, setTo] = useState(isoDate());

  const rangeInvalid = period === 'range' && from > dayTo;

  const path = useMemo(() => {
    if (period === 'daily') return `/api/v1/reports/daily?date=${day}`;
    if (period === 'weekly') return `/api/v1/reports/weekly?end=${weekEnd}`;
    if (period === 'monthly') return `/api/v1/reports/monthly?month=${month}`;
    return rangeInvalid ? null : `/api/v1/reports/range?from=${from}&to=${dayTo}`;
  }, [period, day, weekEnd, month, from, dayTo, rangeInvalid]);

  return (
    <div className="space-y-4">
      <PageHeader
        title="Reports & Analytics"
        subtitle="Evidence-based summaries computed directly from your LIFORA database — tasks, habits, routines, study, health, finance and reading. No invented numbers."
        actions={
          <button className="btn btn-secondary no-print" onClick={() => window.print()}>
            <Printer size={14} /> Print / Save PDF
          </button>
        }
      />

      <Card className="no-print" bodyClassName="p-3.5">
        <div className="flex flex-wrap items-end gap-3">
          <div className="min-w-[260px]">
            <Tabs<PeriodKey>
              value={period}
              onChange={setPeriod}
              tabs={[
                { value: 'daily', label: 'Daily' },
                { value: 'weekly', label: 'Weekly' },
                { value: 'monthly', label: 'Monthly' },
                { value: 'range', label: 'Custom range' },
              ]}
            />
          </div>
          <div className="flex flex-wrap items-end gap-2">
            {period === 'daily' && (
              <div>
                <label className="label" htmlFor="rep-day">Date</label>
                <input id="rep-day" type="date" className="input h-9 w-[160px]" value={day} max={isoDate()} onChange={(e) => setDay(e.target.value || isoDate())} />
              </div>
            )}
            {period === 'weekly' && (
              <div>
                <label className="label" htmlFor="rep-week">Week ending</label>
                <input id="rep-week" type="date" className="input h-9 w-[160px]" value={weekEnd} onChange={(e) => setWeekEnd(e.target.value || isoDate())} />
              </div>
            )}
            {period === 'monthly' && (
              <div>
                <label className="label" htmlFor="rep-month">Month</label>
                <input id="rep-month" type="month" className="input h-9 w-[160px]" value={month} onChange={(e) => setMonth(e.target.value || monthKey())} />
              </div>
            )}
            {period === 'range' && (
              <>
                <div>
                  <label className="label" htmlFor="rep-from">From</label>
                  <input id="rep-from" type="date" className="input h-9 w-[150px]" value={from} max={dayTo} onChange={(e) => setFrom(e.target.value || from)} />
                </div>
                <div>
                  <label className="label" htmlFor="rep-to">To</label>
                  <input id="rep-to" type="date" className="input h-9 w-[150px]" value={dayTo} min={from} onChange={(e) => setTo(e.target.value || dayTo)} />
                </div>
              </>
            )}
          </div>
        </div>
        {rangeInvalid && <p className="mt-2 text-xs text-danger">The “From” date must be on or before the “To” date.</p>}
      </Card>

      {path ? <ReportView path={path} /> : (
        <Card><Empty title="Choose a valid date range" message="Adjust the from and to dates to generate a report." icon={<BarChart3 size={18} />} /></Card>
      )}
    </div>
  );
}

function ReportView({ path }: { path: string }) {
  const { prefs } = useAuth();
  const cur = prefs?.currency || 'BDT';
  const { data, loading, error, reload } = useApi<AnyRec>(path, [path]);

  if (loading && !data) {
    return (
      <div className="space-y-4">
        <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
          {[0, 1, 2, 3].map((i) => (
            <Card key={i}><Skeleton rows={2} /></Card>
          ))}
        </div>
        <Card><Skeleton rows={6} /></Card>
      </div>
    );
  }
  if (error && !data) return <ErrorBox message={error} onRetry={() => reload()} />;
  if (!data) return null;

  const tasks = data.tasks || {};
  const habits = data.habits || {};
  const routine = data.routine || {};
  const study = data.study || {};
  const health = data.health || {};
  const finance = data.finance || {};
  const reading = data.reading || {};
  const highlights: string[] = data.highlights || [];
  const insights: string[] = data.insights || [];

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <div>
          <h2 className="text-base font-semibold capitalize text-ink">{String(data.period || '').toLowerCase()} report</h2>
          <p className="text-xs text-muted">
            {fmtDate(data.from, { long: true, withYear: true })} – {fmtDate(data.to, { long: true, withYear: true })} · {data.days} day{data.days === 1 ? '' : 's'}
          </p>
        </div>
      </div>

      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Task completion" value={`${fmtNumber(tasks.completionRate ?? 0, 0)}%`} hint={`${tasks.completed ?? 0} completed · ${tasks.created ?? 0} created`} tone={(tasks.completionRate ?? 0) >= 70 ? 'accent' : 'default'} />
        <Stat label="Habit consistency" value={`${fmtNumber(habits.consistencyPct ?? 0, 0)}%`} hint={`${habits.completedLogs ?? 0} check-ins · ${habits.activeHabits ?? 0} habits`} tone={(habits.consistencyPct ?? 0) >= 70 ? 'accent' : 'default'} />
        <Stat label="Routine adherence" value={`${fmtNumber(routine.adherencePct ?? 0, 0)}%`} hint={`${routine.completed ?? 0} of ${routine.planned ?? 0} planned`} tone={(routine.adherencePct ?? 0) >= 70 ? 'accent' : 'default'} />
        <Stat label="Net balance" value={fmtMoney(finance.net ?? 0, cur)} hint={`Income ${fmtMoney(finance.income ?? 0, cur)} · Expense ${fmtMoney(finance.expense ?? 0, cur)}`} tone={Number(finance.net ?? 0) < 0 ? 'danger' : 'default'} />
      </div>

      {(highlights.length > 0 || insights.length > 0) && (
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
          <Card title={<span className="flex items-center gap-1.5"><Sparkles size={15} className="text-accent" /> Highlights</span>}>
            {highlights.length === 0 ? (
              <p className="text-sm text-muted">No highlights for this period yet — keep logging your routines, tasks and habits.</p>
            ) : (
              <ul className="space-y-2">
                {highlights.map((h, i) => (
                  <li key={i} className="flex gap-2 text-sm text-ink">
                    <span className="mt-2 h-1.5 w-1.5 shrink-0 rounded-full bg-accent" />
                    <span>{h}</span>
                  </li>
                ))}
              </ul>
            )}
          </Card>
          <Card title={<span className="flex items-center gap-1.5"><Lightbulb size={15} className="text-warn" /> Insights</span>}>
            {insights.length === 0 ? (
              <p className="text-sm text-muted">No insights yet. Insights appear when there is enough real data in the period to compare.</p>
            ) : (
              <ul className="space-y-2">
                {insights.map((h, i) => (
                  <li key={i} className="flex gap-2 text-sm text-ink">
                    <span className="mt-2 h-1.5 w-1.5 shrink-0 rounded-full bg-warn" />
                    <span>{h}</span>
                  </li>
                ))}
              </ul>
            )}
          </Card>
        </div>
      )}

      <div className="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
        <Card title="Tasks">
          <dl className="space-y-2 text-sm">
            <Row label="Created in period" value={tasks.created ?? 0} />
            <Row label="Completed in period" value={tasks.completed ?? 0} />
            <Row label="Open now" value={tasks.openNow ?? 0} />
            <Row label="Overdue now" value={tasks.overdueNow ?? 0} danger={(tasks.overdueNow ?? 0) > 0} />
          </dl>
          <div className="mt-3 border-t border-line pt-3">
            <div className="flex justify-between text-xs">
              <span className="text-muted">Completion rate</span>
              <span className="font-medium tabular-nums text-ink">{fmtNumber(tasks.completionRate ?? 0, 1)}%</span>
            </div>
            <Progress value={tasks.completionRate ?? 0} className="mt-1.5" />
          </div>
        </Card>

        <Card title="Habits &amp; routine">
          <dl className="space-y-2 text-sm">
            <Row label="Active habits" value={habits.activeHabits ?? 0} />
            <Row label="Habit check-ins" value={habits.completedLogs ?? 0} />
            <Row label="Routine planned" value={routine.planned ?? 0} />
            <Row label="Routine completed" value={routine.completed ?? 0} />
            <Row label="Routine skipped" value={routine.skipped ?? 0} />
          </dl>
          <div className="mt-3 space-y-3 border-t border-line pt-3">
            <div>
              <div className="flex justify-between text-xs">
                <span className="text-muted">Habit consistency</span>
                <span className="font-medium tabular-nums text-ink">{fmtNumber(habits.consistencyPct ?? 0, 1)}%</span>
              </div>
              <Progress value={habits.consistencyPct ?? 0} className="mt-1.5" />
            </div>
            <div>
              <div className="flex justify-between text-xs">
                <span className="text-muted">Routine adherence</span>
                <span className="font-medium tabular-nums text-ink">{fmtNumber(routine.adherencePct ?? 0, 1)}%</span>
              </div>
              <Progress value={routine.adherencePct ?? 0} className="mt-1.5" />
            </div>
          </div>
        </Card>

        <Card title="Study &amp; focus">
          <dl className="space-y-2 text-sm">
            <Row label="Study time" value={fmtMinutes(study.studyMinutes ?? 0)} />
            <Row label="Study sessions" value={study.studySessions ?? 0} />
            <Row label="Focus time" value={fmtMinutes(study.focusMinutes ?? 0)} />
            <Row label="Focus sessions" value={study.focusSessions ?? 0} />
            <Row label="Avg distractions / focus" value={fmtNumber(study.avgDistractionsPerFocus ?? 0, 1)} />
          </dl>
        </Card>

        <Card title="Health">
          <dl className="space-y-2 text-sm">
            <Row label="Workouts completed" value={health.workoutsCompleted ?? 0} />
            <Row label="Workout time" value={fmtMinutes(health.workoutMinutes ?? 0)} />
            <Row label="Average water" value={`${fmtNumber(health.waterAvgMl ?? 0)} ml`} />
            <Row label="Average sleep" value={fmtMinutes(health.sleepAvgMinutes ?? 0)} />
            <Row label="Average calories" value={`${fmtNumber(health.caloriesAvg ?? 0)} kcal`} />
          </dl>
        </Card>

        <Card title="Finance">
          <dl className="space-y-2 text-sm">
            <Row label="Income" value={fmtMoney(finance.income ?? 0, cur)} />
            <Row label="Expense" value={fmtMoney(finance.expense ?? 0, cur)} />
            <Row label="Net" value={fmtMoney(finance.net ?? 0, cur)} danger={Number(finance.net ?? 0) < 0} />
          </dl>
          <p className="mt-3 border-t border-line pt-3 text-2xs text-muted">Currency: {cur}. Change it in Settings → Preferences.</p>
        </Card>

        <Card title="Reading &amp; practice">
          <dl className="space-y-2 text-sm">
            <Row label="Pages read" value={reading.pages ?? 0} />
            <Row label="Reading time" value={fmtMinutes(reading.readingMinutes ?? 0)} />
            <Row label="English practice" value={fmtMinutes(reading.practiceMinutes ?? 0)} />
          </dl>
        </Card>
      </div>

      <p className="flex items-center gap-1.5 text-2xs text-muted">
        <ListChecks size={12} /> All figures above are calculated by the backend from records in your account for the selected period.
      </p>
    </div>
  );
}

function Row({ label, value, danger }: { label: string; value: React.ReactNode; danger?: boolean }) {
  return (
    <div className="flex items-center justify-between gap-3">
      <dt className="text-muted">{label}</dt>
      <dd className={`font-medium tabular-nums ${danger ? 'text-danger' : 'text-ink'}`}>{value}</dd>
    </div>
  );
}
