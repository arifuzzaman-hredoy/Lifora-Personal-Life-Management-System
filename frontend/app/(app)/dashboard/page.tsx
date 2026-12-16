'use client';

import React, { useCallback, useEffect, useMemo, useState } from 'react';
import Link from 'next/link';
import {
  AlertTriangle,
  ArrowDown,
  ArrowUp,
  Bell,
  BookOpen,
  Bot,
  Briefcase,
  CalendarClock,
  CheckCircle2,
  CheckSquare,
  Circle,
  Clock,
  Droplets,
  GraduationCap,
  ListChecks,
  RefreshCw,
  Settings2,
  Target,
  Wallet,
  HeartPulse,
} from 'lucide-react';
import { api, errorMessage, post } from '@/lib/api';
import { useApi } from '@/lib/hooks';
import { useAuth } from '@/lib/auth';
import { useI18n } from '@/lib/i18n';
import { useToast } from '@/lib/toast';
import { fmtDate, fmtMinutes, fmtMoney, fmtNumber, fmtTime, fmtTime12, isoDate, relativeTime } from '@/lib/format';
import { BarChart, Card, Empty, ErrorBox, Loading, Modal, Progress, Stat, StatusBadge, Switch, humanize } from '@/components/ui';

type WidgetMeta = { id: string; label: string; description: string };

type AnyRec = Record<string, any>;

export default function DashboardPage() {
  const { user, prefs, updatePrefs } = useAuth();
  const { t } = useI18n();
  const toast = useToast();
  const [date, setDate] = useState<string>('');
  const path = `/api/v1/dashboard${date ? `?date=${date}` : ''}`;
  const { data, loading, error, reload } = useApi<AnyRec>(path, [date]);
  const { data: widgetMeta } = useApi<WidgetMeta[]>('/api/v1/dashboard/widgets');
  const [customizing, setCustomizing] = useState(false);
  const [draftWidgets, setDraftWidgets] = useState<string[]>([]);
  const [savingWidgets, setSavingWidgets] = useState(false);
  const [completing, setCompleting] = useState<number | null>(null);

  useEffect(() => {
    setDate(isoDate());
  }, []);

  useEffect(() => {
    const onChange = () => reload(true);
    window.addEventListener('lifora:data-changed', onChange);
    return () => window.removeEventListener('lifora:data-changed', onChange);
  }, [reload]);

  const widgets: string[] = useMemo(() => {
    const list = (data?.widgets as string[]) || prefs?.dashboardWidgets || [];
    return list.length ? list : ['schedule', 'tasks', 'habits', 'health', 'summary'];
  }, [data, prefs]);

  const openCustomize = () => {
    const all = (widgetMeta || []).map((w) => w.id);
    const current = widgets.filter((w) => all.includes(w));
    const rest = all.filter((w) => !current.includes(w));
    setDraftWidgets([...current, ...rest]);
    setCustomizing(true);
  };

  const moveWidget = (id: string, dir: -1 | 1) => {
    setDraftWidgets((prev) => {
      const idx = prev.indexOf(id);
      const next = idx + dir;
      if (idx < 0 || next < 0 || next >= prev.length) return prev;
      const copy = [...prev];
      [copy[idx], copy[next]] = [copy[next], copy[idx]];
      return copy;
    });
  };

  const toggleWidget = (id: string) => {
    setDraftWidgets((prev) => (prev.includes(id) ? prev.filter((w) => w !== id) : [...prev, id]));
  };

  const saveWidgets = async () => {
    const active = draftWidgets;
    const currentSet = new Set(widgets);
    // Persist the full order (selected ones first, hidden ones afterwards in catalogue order).
    const ordered = [...active];
    for (const w of widgets) if (!ordered.includes(w)) ordered.push(w);
    setSavingWidgets(true);
    try {
      await updatePrefs({ dashboardWidgets: active.length ? active : ['schedule', 'tasks', 'summary'] });
      toast.success('Dashboard layout saved');
      setCustomizing(false);
      reload(true);
      void currentSet;
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setSavingWidgets(false);
    }
  };

  const completeTask = async (task: AnyRec) => {
    setCompleting(task.id);
    try {
      const res = await post<{ nextOccurrence?: AnyRec | null }>(`/api/v1/tasks/${task.id}/complete`, {});
      toast.success(res?.nextOccurrence ? 'Task completed — next recurring occurrence scheduled' : 'Task completed');
      reload(true);
      window.dispatchEvent(new CustomEvent('lifora:notifications-changed'));
      window.dispatchEvent(new CustomEvent('lifora:data-changed'));
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setCompleting(null);
    }
  };

  if (error && !data) {
    return (
      <div className="space-y-4">
        <h1 className="text-xl font-semibold tracking-tight">{t('nav.dashboard')}</h1>
        <ErrorBox message={error} onRetry={() => reload()} />
      </div>
    );
  }

  if (!data) return <Loading label="Loading dashboard…" />;

  const greeting = data.greeting || {};
  const summary = data.summary || {};
  const taskSummary = data.taskSummary || {};
  const habits: AnyRec[] = data.habits || [];
  const habitsDone = habits.filter((h) => h.todayCompleted).length;
  const todayRoutine: AnyRec[] = data.todayRoutine || [];
  const routineDone = todayRoutine.filter((r) => ['DONE', 'COMPLETED'].includes(String(r.status).toUpperCase())).length;
  const health = data.health || {};
  const finance = data.finance || {};
  const english = data.english || {};
  const academics = data.academics || {};
  const career = data.career || {};
  const currency = prefs?.currency || finance.currency || 'BDT';
  const greetingWord =
    greeting.partOfDay === 'morning'
      ? t('dash.goodMorning')
      : greeting.partOfDay === 'afternoon'
        ? t('dash.goodAfternoon')
        : t('dash.goodEvening');
  const focus = data.activeFocus;
  const metaById = new Map((widgetMeta || []).map((w) => [w.id, w]));

  return (
    <div className="space-y-5">
      {/* Header */}
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h1 className="text-xl font-semibold tracking-tight text-ink">
            {greetingWord}, {greeting.name || user?.fullName?.split(' ')[0] || 'there'}
          </h1>
          <p className="mt-0.5 text-sm text-muted">
            {fmtDate(data.date, { long: true })} · {data.timezone}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <input
            type="date"
            className="input h-8 w-[150px] text-xs"
            value={date || data.date}
            max={isoDate()}
            onChange={(e) => setDate(e.target.value)}
            aria-label="Dashboard date"
          />
          <button className="btn btn-secondary btn-sm" onClick={openCustomize}>
            <Settings2 size={14} /> {t('dash.customize')}
          </button>
          <button className="btn btn-secondary btn-sm" onClick={() => reload()} disabled={loading}>
            <RefreshCw size={14} className={loading ? 'animate-spin' : ''} /> {t('dash.refresh')}
          </button>
        </div>
      </div>

      {/* Stat strip */}
      <div className="grid grid-cols-2 gap-3 md:grid-cols-4 xl:grid-cols-6">
        <Stat
          label="Tasks open"
          value={taskSummary.todo + taskSummary.inProgress}
          hint={`${taskSummary.done} completed · ${taskSummary.overdue} overdue`}
          tone={taskSummary.overdue > 0 ? 'danger' : 'default'}
          icon={<CheckSquare size={15} />}
        />
        <Stat label="Routine today" value={`${routineDone}/${todayRoutine.length}`} hint="Activities completed" icon={<CalendarClock size={15} />} />
        <Stat label="Habits today" value={`${habitsDone}/${habits.length}`} hint="Daily check-ins" icon={<ListChecks size={15} />} tone={habits.length > 0 && habitsDone === habits.length ? 'accent' : 'default'} />
        <Stat label="Water intake" value={`${fmtNumber(health.waterMl || 0)} ml`} hint={`Goal ${fmtNumber(health.waterGoalMl || 2000)} ml`} icon={<Droplets size={15} />} />
        <Stat
          label="Net this month"
          value={fmtMoney(finance.net || 0, currency)}
          hint={`Income ${fmtMoney(finance.income || 0, currency)}`}
          tone={Number(finance.net || 0) < 0 ? 'danger' : 'default'}
          icon={<Wallet size={15} />}
        />
        <Stat
          label="Focus (7 days)"
          value={fmtMinutes(summary.study?.focusMinutes || 0)}
          hint={`${summary.study?.focusSessions || 0} sessions`}
          icon={<Target size={15} />}
        />
      </div>

      {focus && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-md border border-accent/30 bg-accent-soft px-3.5 py-2.5 text-sm">
          <span className="flex items-center gap-2 text-accent-ink">
            <Target size={15} /> Focus session in progress: <strong>{focus.title}</strong> ({focus.plannedMinutes} min planned)
          </span>
          <Link href="/wellness" className="btn btn-primary btn-sm">
            Open focus timer
          </Link>
        </div>
      )}

      {data.conflicts?.length > 0 && (
        <div className="rounded-md border border-warn/30 bg-warn-soft px-3.5 py-2.5 text-sm text-warn">
          <div className="flex items-center gap-2 font-medium">
            <AlertTriangle size={15} /> {data.conflicts.length} schedule conflict{data.conflicts.length === 1 ? '' : 's'} today
          </div>
          <ul className="mt-1 space-y-0.5 pl-6 text-xs">
            {data.conflicts.slice(0, 3).map((c: AnyRec, i: number) => (
              <li key={i} className="list-disc">{c.message}</li>
            ))}
          </ul>
        </div>
      )}

      {/* Widget grid */}
      {widgets.length === 0 ? (
        <Card>
          <Empty title="No widgets enabled" message="Use Customize to choose which widgets appear on your dashboard." action={<button className="btn btn-secondary btn-sm" onClick={openCustomize}>Customize dashboard</button>} />
        </Card>
      ) : (
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-2 xl:grid-cols-3">
          {widgets.map((id) => (
            <Widget key={id} id={id} data={data} summary={summary} habits={habits} currency={currency} completing={completing} onCompleteTask={completeTask} />
          ))}
        </div>
      )}

      {/* Coming up strip */}
      {((data.comingUp?.exams?.length ?? 0) > 0 || (data.comingUp?.assignments?.length ?? 0) > 0 || (data.upcomingSocial?.length ?? 0) > 0) && (
        <div className="grid grid-cols-1 gap-4 xl:grid-cols-3">
          {(data.comingUp?.exams?.length ?? 0) > 0 && (
            <Card title="Upcoming exams">
              <ul className="space-y-2">
                {data.comingUp.exams.map((e: AnyRec) => (
                  <li key={e.exam.id} className="flex items-center justify-between gap-2 text-sm">
                    <span className="min-w-0">
                      <span className="block truncate font-medium">{e.exam.title}</span>
                      <span className="text-xs text-muted">{e.subjectName || 'General'} · {fmtDate(e.exam.examDate)}</span>
                    </span>
                    <StatusBadge value={e.daysLeft === 0 ? 'OVERDUE' : 'UPCOMING'} className="shrink-0" />
                    <span className="shrink-0 text-xs font-medium tabular-nums text-muted">{e.daysLeft === 0 ? 'Today' : `${e.daysLeft}d`}</span>
                  </li>
                ))}
              </ul>
            </Card>
          )}
          {(data.comingUp?.assignments?.length ?? 0) > 0 && (
            <Card title="Upcoming assignments">
              <ul className="space-y-2">
                {data.comingUp.assignments.map((a: AnyRec) => (
                  <li key={a.assignment.id} className="flex items-center justify-between gap-2 text-sm">
                    <span className="min-w-0">
                      <span className="block truncate font-medium">{a.assignment.title}</span>
                      <span className="text-xs text-muted">{a.subjectName || 'General'} · due {fmtDate(a.assignment.dueDate)}</span>
                    </span>
                    <span className="shrink-0 text-xs font-medium tabular-nums text-muted">{a.daysLeft === 0 ? 'Today' : `${a.daysLeft}d`}</span>
                  </li>
                ))}
              </ul>
            </Card>
          )}
          {(data.upcomingSocial?.length ?? 0) > 0 && (
            <Card title="Upcoming social commitments">
              <ul className="space-y-2">
                {data.upcomingSocial.map((s: AnyRec) => (
                  <li key={s.commitment.id} className="flex items-center justify-between gap-2 text-sm">
                    <span className="min-w-0">
                      <span className="block truncate font-medium">{s.commitment.title}</span>
                      <span className="text-xs text-muted">{s.commitment.personName ? `${s.commitment.personName} · ` : ''}{fmtDate(s.nextDate)}</span>
                    </span>
                    <span className="shrink-0 text-xs font-medium tabular-nums text-muted">{s.daysUntil === 0 ? 'Today' : `${s.daysUntil}d`}</span>
                  </li>
                ))}
              </ul>
            </Card>
          )}
        </div>
      )}

      {/* Customize modal */}
      <Modal
        open={customizing}
        onClose={() => !savingWidgets && setCustomizing(false)}
        title="Customize dashboard"
        size="lg"
        footer={
          <>
            <button className="btn btn-secondary" onClick={() => setCustomizing(false)} disabled={savingWidgets}>
              Cancel
            </button>
            <button className="btn btn-primary" onClick={saveWidgets} disabled={savingWidgets}>
              {savingWidgets ? 'Saving…' : 'Save layout'}
            </button>
          </>
        }
      >
        <p className="mb-3 text-sm text-muted">Turn widgets on or off and reorder them. The layout is saved to your account.</p>
        <ul className="divide-y divide-line rounded-md border border-line">
          {draftWidgets.map((id, idx) => {
            const m = metaById.get(id) || { id, label: humanize(id), description: '' };
            const enabled = widgets.includes(id);
            return (
              <li key={id} className="flex items-center gap-3 px-3 py-2.5">
                <div className="flex flex-col">
                  <button className="icon-btn h-5 w-5" onClick={() => moveWidget(id, -1)} disabled={idx === 0} aria-label={`Move ${m.label} up`}>
                    <ArrowUp size={12} />
                  </button>
                  <button className="icon-btn h-5 w-5" onClick={() => moveWidget(id, 1)} disabled={idx === draftWidgets.length - 1} aria-label={`Move ${m.label} down`}>
                    <ArrowDown size={12} />
                  </button>
                </div>
                <div className="min-w-0 flex-1">
                  <div className="text-sm font-medium text-ink">{m.label}</div>
                  {m.description && <div className="text-xs text-muted">{m.description}</div>}
                </div>
                <Switch checked={enabled} onChange={() => toggleWidget(id)} />
              </li>
            );
          })}
        </ul>
      </Modal>
    </div>
  );
}

function Widget({
  id,
  data,
  summary,
  habits,
  currency,
  completing,
  onCompleteTask,
}: {
  id: string;
  data: AnyRec;
  summary: AnyRec;
  habits: AnyRec[];
  currency: string;
  completing: number | null;
  onCompleteTask: (task: AnyRec) => void;
}) {
  if (id === 'schedule') {
    const items: AnyRec[] = data.todayRoutine || [];
    return (
      <Card
        title="Today's schedule"
        action={
          <Link href="/routine" className="text-xs font-medium text-accent hover:underline">
            Open routine
          </Link>
        }
        bodyClassName="p-0"
      >
        {items.length === 0 ? (
          <Empty title="No activities scheduled today" message="Add activities to your routine to see them here." icon={<CalendarClock size={18} />} />
        ) : (
          <ul className="divide-y divide-line">
            {items.map((item: AnyRec) => {
              const a = item.activity;
              const done = ['DONE', 'COMPLETED'].includes(String(item.status).toUpperCase());
              const missed = ['MISSED', 'SKIPPED'].includes(String(item.status).toUpperCase());
              return (
                <li key={a.id} className="flex items-center gap-3 px-4 py-2.5">
                  {done ? <CheckCircle2 size={16} className="shrink-0 text-accent" /> : <Circle size={16} className={missed ? 'shrink-0 text-danger' : 'shrink-0 text-subtle'} />}
                  <div className="min-w-0 flex-1">
                    <div className={`truncate text-sm ${done ? 'text-muted line-through' : 'font-medium text-ink'}`}>{a.title}</div>
                    <div className="truncate text-xs text-muted">
                      {fmtTime12(a.startTime)} – {fmtTime12(a.endTime)} · {item.routineName}
                      {a.location ? ` · ${a.location}` : ''}
                    </div>
                  </div>
                  <StatusBadge value={item.status} />
                </li>
              );
            })}
          </ul>
        )}
      </Card>
    );
  }

  if (id === 'tasks') {
    const due: AnyRec[] = data.tasksDueToday || [];
    const overdue: AnyRec[] = data.tasksOverdue || [];
    const ts = data.taskSummary || {};
    return (
      <Card
        title="Tasks"
        action={
          <Link href="/tasks" className="text-xs font-medium text-accent hover:underline">
            All tasks
          </Link>
        }
        bodyClassName="p-0"
      >
        <div className="grid grid-cols-4 divide-x divide-line border-b border-line text-center">
          {[
            ['To do', ts.todo],
            ['In progress', ts.inProgress],
            ['Done', ts.done],
            ['Overdue', ts.overdue],
          ].map(([label, value]) => (
            <div key={String(label)} className="px-2 py-2.5">
              <div className={`text-base font-semibold tabular-nums ${label === 'Overdue' && Number(value) > 0 ? 'text-danger' : 'text-ink'}`}>{value ?? 0}</div>
              <div className="text-2xs text-muted">{label}</div>
            </div>
          ))}
        </div>
        {due.length === 0 && overdue.length === 0 ? (
          <Empty title="Nothing due today" message="You're clear for today. Add a task or plan ahead." icon={<CheckSquare size={18} />} />
        ) : (
          <ul className="max-h-[290px] divide-y divide-line overflow-y-auto">
            {[...overdue.map((t) => ({ t, over: true })), ...due.map((t) => ({ t, over: false }))].map(({ t, over }) => (
              <li key={t.id} className="flex items-center gap-2.5 px-4 py-2">
                <button
                  onClick={() => onCompleteTask(t)}
                  disabled={completing === t.id}
                  className="flex h-4.5 w-4.5 shrink-0 items-center justify-center rounded-full border border-line-strong text-transparent hover:border-accent hover:text-accent disabled:opacity-40"
                  title="Mark complete"
                  aria-label={`Complete ${t.title}`}
                >
                  <CheckCircle2 size={14} />
                </button>
                <div className="min-w-0 flex-1">
                  <div className="truncate text-sm font-medium text-ink">{t.title}</div>
                  <div className={`text-xs ${over ? 'text-danger' : 'text-muted'}`}>
                    {over ? `Overdue · ${fmtDate(t.dueDate)}` : t.dueTime ? fmtTime12(t.dueTime) : 'Due today'}
                    {t.category ? ` · ${t.category}` : ''}
                  </div>
                </div>
                <StatusBadge value={t.priority} />
              </li>
            ))}
          </ul>
        )}
      </Card>
    );
  }

  if (id === 'habits') {
    return (
      <Card
        title="Habits"
        action={
          <Link href="/habits" className="text-xs font-medium text-accent hover:underline">
            Open tracker
          </Link>
        }
        bodyClassName="p-0"
      >
        {habits.length === 0 ? (
          <Empty title="No habits yet" message="Create a habit and start building streaks." icon={<ListChecks size={18} />} />
        ) : (
          <ul className="divide-y divide-line">
            {habits.slice(0, 6).map((h: AnyRec) => (
              <li key={h.habit.id} className="flex items-center gap-3 px-4 py-2.5">
                {h.todayCompleted ? <CheckCircle2 size={16} className="shrink-0 text-accent" /> : <Circle size={16} className="shrink-0 text-subtle" />}
                <div className="min-w-0 flex-1">
                  <div className="truncate text-sm font-medium text-ink">{h.habit.name}</div>
                  <div className="text-xs text-muted">
                    {h.periodCompleted}/{h.periodTarget} this {String(h.habit.frequency || 'daily').toLowerCase() === 'weekly' ? 'week' : 'day'}
                    {h.habit.category ? ` · ${h.habit.category}` : ''}
                  </div>
                </div>
                <span className="shrink-0 rounded bg-canvas px-1.5 py-0.5 text-2xs font-medium tabular-nums text-muted" title="Current streak">
                  {h.currentStreak}d streak
                </span>
              </li>
            ))}
          </ul>
        )}
      </Card>
    );
  }

  if (id === 'health') {
    const h = data.health || {};
    const week: AnyRec[] = h.lastSevenDays || [];
    const waterPct = Math.min(100, ((h.waterMl || 0) / Math.max(1, h.waterGoalMl || 2000)) * 100);
    return (
      <Card
        title="Health & fitness"
        action={
          <Link href="/health" className="text-xs font-medium text-accent hover:underline">
            Open health
          </Link>
        }
      >
        <div className="grid grid-cols-2 gap-3 text-sm">
          <div>
            <div className="text-xs text-muted">Water</div>
            <div className="font-medium tabular-nums">{fmtNumber(h.waterMl || 0)} / {fmtNumber(h.waterGoalMl || 2000)} ml</div>
            <Progress value={waterPct} className="mt-1.5" />
          </div>
          <div>
            <div className="text-xs text-muted">Workouts today</div>
            <div className="font-medium tabular-nums">{h.workoutsCompleted || 0} done · {fmtMinutes(h.workoutMinutes || 0)}</div>
            <div className="mt-1 text-xs text-muted">{h.caloriesBurned || 0} kcal burned</div>
          </div>
          <div>
            <div className="text-xs text-muted">Sleep last night</div>
            <div className="font-medium tabular-nums">{h.sleepMinutes ? fmtMinutes(h.sleepMinutes) : 'Not logged'}{h.sleepQuality ? ` · ${h.sleepQuality}/5` : ''}</div>
          </div>
          <div>
            <div className="text-xs text-muted">Meals & calories</div>
            <div className="font-medium tabular-nums">{h.mealsLogged || 0} meals · {fmtNumber(h.caloriesConsumed || 0)} kcal</div>
          </div>
        </div>
        {week.length > 0 && (
          <div className="mt-4 border-t border-line pt-3">
            <div className="mb-2 text-xs font-medium text-muted">Water (ml) — last 7 days</div>
            <BarChart data={week.map((d) => ({ label: String(d.date).slice(8, 10), value: d.waterMl || 0 }))} height={80} format={(v) => `${v} ml`} />
          </div>
        )}
      </Card>
    );
  }

  if (id === 'academics') {
    const a = data.academics || {};
    return (
      <Card
        title="Academics"
        action={
          <Link href="/academics" className="text-xs font-medium text-accent hover:underline">
            Open academics
          </Link>
        }
      >
        <div className="grid grid-cols-3 gap-2 text-center">
          <div className="rounded border border-line bg-canvas/50 px-2 py-2">
            <div className="text-base font-semibold tabular-nums">{fmtMinutes(a.studyMinutes7d || 0)}</div>
            <div className="text-2xs text-muted">Studied (7d)</div>
          </div>
          <div className="rounded border border-line bg-canvas/50 px-2 py-2">
            <div className="text-base font-semibold tabular-nums">{a.sessions7d || 0}</div>
            <div className="text-2xs text-muted">Sessions (7d)</div>
          </div>
          <div className="rounded border border-line bg-canvas/50 px-2 py-2">
            <div className="text-base font-semibold tabular-nums">{(a.subjects || []).length}</div>
            <div className="text-2xs text-muted">Subjects</div>
          </div>
        </div>
        {(a.subjects || []).length > 0 && (
          <ul className="mt-3 space-y-2">
            {(a.subjects || []).slice(0, 4).map((s: AnyRec) => (
              <li key={s.subject.id}>
                <div className="flex items-center justify-between gap-2 text-xs">
                  <span className="truncate font-medium text-ink">{s.subject.name}</span>
                  <span className="shrink-0 tabular-nums text-muted">{s.chaptersCompleted}/{s.chaptersTotal} chapters</span>
                </div>
                <Progress value={s.progressPercent || 0} className="mt-1" />
              </li>
            ))}
          </ul>
        )}
        {(a.upcomingExams || []).length === 0 && (a.subjects || []).length === 0 && (
          <p className="mt-3 text-xs text-muted">Add subjects, chapters and study sessions to track your academic progress.</p>
        )}
      </Card>
    );
  }

  if (id === 'career') {
    const c = data.career || {};
    return (
      <Card
        title="Career"
        action={
          <Link href="/career" className="text-xs font-medium text-accent hover:underline">
            Open career
          </Link>
        }
      >
        <div className="grid grid-cols-2 gap-3">
          {[
            ['Active career goals', c.activeGoals],
            ['Skills tracked', c.skills],
            ['Projects in progress', c.activeProjects],
            ['Job applications', c.applications],
          ].map(([label, value]) => (
            <div key={String(label)} className="rounded border border-line bg-canvas/50 px-3 py-2.5">
              <div className="text-lg font-semibold tabular-nums">{value ?? 0}</div>
              <div className="text-xs text-muted">{label}</div>
            </div>
          ))}
        </div>
        <p className="mt-3 flex items-center gap-1.5 text-xs text-muted">
          <Briefcase size={13} /> Connect your GitHub username in Settings to show repositories here.
        </p>
      </Card>
    );
  }

  if (id === 'finance') {
    const f = data.finance || {};
    const cur = f.currency || currency;
    return (
      <Card
        title="Finance"
        action={
          <Link href="/finance" className="text-xs font-medium text-accent hover:underline">
            Open finance
          </Link>
        }
      >
        <div className="grid grid-cols-3 gap-2 text-center">
          <div className="rounded border border-line bg-canvas/50 px-2 py-2">
            <div className="truncate text-sm font-semibold tabular-nums text-ok">{fmtMoney(f.income || 0, cur)}</div>
            <div className="text-2xs text-muted">Income</div>
          </div>
          <div className="rounded border border-line bg-canvas/50 px-2 py-2">
            <div className="truncate text-sm font-semibold tabular-nums text-danger">{fmtMoney(f.expense || 0, cur)}</div>
            <div className="text-2xs text-muted">Expense</div>
          </div>
          <div className="rounded border border-line bg-canvas/50 px-2 py-2">
            <div className={`truncate text-sm font-semibold tabular-nums ${Number(f.net || 0) < 0 ? 'text-danger' : 'text-ink'}`}>{fmtMoney(f.net || 0, cur)}</div>
            <div className="text-2xs text-muted">Net · {f.month || ''}</div>
          </div>
        </div>
        {(f.budgets || []).length > 0 && (
          <ul className="mt-3 space-y-2">
            {f.budgets.slice(0, 4).map((b: AnyRec) => (
              <li key={b.budget.id}>
                <div className="flex items-center justify-between gap-2 text-xs">
                  <span className="truncate font-medium text-ink">{b.categoryName}</span>
                  <span className={`shrink-0 tabular-nums ${b.overBudget ? 'text-danger' : 'text-muted'}`}>
                    {fmtMoney(b.spent, cur)} / {fmtMoney(b.budget.limitAmount, cur)}
                  </span>
                </div>
                <Progress value={Math.min(100, b.percentUsed || 0)} tone={b.overBudget ? 'danger' : b.percentUsed > 80 ? 'warn' : 'accent'} className="mt-1" />
              </li>
            ))}
          </ul>
        )}
        {(f.budgets || []).length === 0 && <p className="mt-3 text-xs text-muted">Set monthly budgets to track spending by category.</p>}
      </Card>
    );
  }

  if (id === 'english') {
    const e = data.english || {};
    return (
      <Card
        title="English & reading"
        action={
          <Link href="/english" className="text-xs font-medium text-accent hover:underline">
            Open English
          </Link>
        }
      >
        <div className="grid grid-cols-2 gap-3">
          <div>
            <div className="text-xs text-muted">Reading today</div>
            <div className="text-sm font-semibold tabular-nums">{e.readingMinutesToday || 0} / {e.readingGoalMinutesPerDay || 20} min</div>
            <Progress value={((e.readingMinutesToday || 0) / Math.max(1, e.readingGoalMinutesPerDay || 20)) * 100} className="mt-1.5" />
          </div>
          <div>
            <div className="text-xs text-muted">Books this month</div>
            <div className="text-sm font-semibold tabular-nums">{e.booksCompletedThisMonth || 0} / {e.readingGoalBooksPerMonth || 1}</div>
            <Progress value={((e.booksCompletedThisMonth || 0) / Math.max(1, e.readingGoalBooksPerMonth || 1)) * 100} className="mt-1.5" />
          </div>
          <div className="rounded border border-line bg-canvas/50 px-2.5 py-2">
            <div className="text-base font-semibold tabular-nums">{e.vocabTotal || 0}</div>
            <div className="text-2xs text-muted">Words · {e.vocabDueToday || 0} due review</div>
          </div>
          <div className="rounded border border-line bg-canvas/50 px-2.5 py-2">
            <div className="text-base font-semibold tabular-nums">{fmtMinutes(e.practiceMinutes30d || 0)}</div>
            <div className="text-2xs text-muted">Practice (30d)</div>
          </div>
        </div>
      </Card>
    );
  }

  if (id === 'goals') {
    const goals: AnyRec[] = data.goals || [];
    return (
      <Card
        title="Goals"
        action={
          <Link href="/personal" className="text-xs font-medium text-accent hover:underline">
            All goals
          </Link>
        }
        bodyClassName="p-0"
      >
        {goals.length === 0 ? (
          <Empty title="No active goals" message="Set a goal in Personal Development to start tracking progress." icon={<Target size={18} />} />
        ) : (
          <ul className="divide-y divide-line">
            {goals.map((g: AnyRec) => (
              <li key={g.id} className="px-4 py-2.5">
                <div className="flex items-center justify-between gap-2">
                  <span className="truncate text-sm font-medium text-ink">{g.title}</span>
                  <span className="shrink-0 text-xs tabular-nums text-muted">{g.progressPct}%</span>
                </div>
                <Progress value={g.progressPct} className="mt-1.5" />
                <div className="mt-1 text-2xs text-muted">
                  {fmtNumber(g.currentValue)} / {fmtNumber(g.targetValue)} {g.unit || ''}
                  {g.targetDate ? ` · by ${fmtDate(g.targetDate)}` : ''}
                </div>
              </li>
            ))}
          </ul>
        )}
      </Card>
    );
  }

  if (id === 'prayer') return <PrayerWidget />;

  if (id === 'reminders') {
    const items: AnyRec[] = data.recentNotifications || [];
    return (
      <Card
        title="Notifications"
        action={
          <Link href="/notifications" className="text-xs font-medium text-accent hover:underline">
            Open center
          </Link>
        }
        bodyClassName="p-0"
      >
        {items.length === 0 ? (
          <Empty title="No notifications yet" message="Reminders and automation alerts will show up here." icon={<Bell size={18} />} />
        ) : (
          <ul className="divide-y divide-line">
            {items.map((n: AnyRec) => (
              <li key={n.id} className="flex items-start gap-2.5 px-4 py-2.5">
                <span className={`mt-1.5 h-1.5 w-1.5 shrink-0 rounded-full ${n.read ? 'bg-line-strong' : 'bg-accent'}`} />
                <div className="min-w-0 flex-1">
                  <div className="flex items-center justify-between gap-2">
                    <span className={`truncate text-sm ${n.read ? 'text-muted' : 'font-medium text-ink'}`}>{n.title}</span>
                    <StatusBadge value={n.priority} />
                  </div>
                  <p className="line-clamp-2 text-xs text-muted">{n.message}</p>
                  <span className="text-2xs text-subtle">{relativeTime(n.createdAt)}</span>
                </div>
              </li>
            ))}
          </ul>
        )}
      </Card>
    );
  }

  if (id === 'summary') {
    const highlights: string[] = summary.highlights || [];
    const insights: string[] = summary.insights || [];
    return (
      <Card title="Daily summary">
        <div className="grid grid-cols-2 gap-1.5 text-sm">
          <span className="text-muted">Tasks completed</span>
          <span className="text-right font-medium tabular-nums">{summary.tasks?.completed ?? 0}</span>
          <span className="text-muted">Habit check-ins</span>
          <span className="text-right font-medium tabular-nums">{summary.habits?.completedLogs ?? 0}</span>
          <span className="text-muted">Routine adherence</span>
          <span className="text-right font-medium tabular-nums">{summary.routine?.adherencePct ?? 0}%</span>
          <span className="text-muted">Study & focus</span>
          <span className="text-right font-medium tabular-nums">{fmtMinutes((summary.study?.studyMinutes || 0) + (summary.study?.focusMinutes || 0))}</span>
          <span className="text-muted">Reading</span>
          <span className="text-right font-medium tabular-nums">{summary.reading?.readingMinutes ?? 0} min · {summary.reading?.pages ?? 0} pages</span>
        </div>
        {highlights.length > 0 && (
          <div className="mt-3 border-t border-line pt-3">
            <div className="mb-1 text-xs font-semibold uppercase tracking-wide text-subtle">Highlights</div>
            <ul className="space-y-1 text-xs text-ink">
              {highlights.slice(0, 4).map((h, i) => (
                <li key={i} className="flex gap-1.5">
                  <span className="text-accent">•</span> {h}
                </li>
              ))}
            </ul>
          </div>
        )}
        {insights.length > 0 && (
          <div className="mt-2.5">
            <div className="mb-1 text-xs font-semibold uppercase tracking-wide text-subtle">Insights</div>
            <ul className="space-y-1 text-xs text-muted">
              {insights.slice(0, 4).map((h, i) => (
                <li key={i} className="flex gap-1.5">
                  <span>•</span> {h}
                </li>
              ))}
            </ul>
          </div>
        )}
      </Card>
    );
  }

  return (
    <Card title={humanize(id)}>
      <p className="text-sm text-muted">This widget is not available in this version.</p>
    </Card>
  );
}

function PrayerWidget() {
  const { data, loading, error, reload } = useApi<AnyRec>('/api/v1/prayer-times', []);
  const names = ['Fajr', 'Sunrise', 'Dhuhr', 'Asr', 'Maghrib', 'Isha'];
  const timings: AnyRec = data?.timings || {};
  return (
    <Card
      title={<span className="flex items-center gap-1.5"><Clock size={15} className="text-accent" /> Prayer times</span>}
      action={data?.city ? <span className="text-2xs text-subtle">{data.city}</span> : undefined}
    >
      {loading && !data ? (
        <Loading label="Loading prayer times…" />
      ) : error && !data ? (
        <ErrorBox message={error} onRetry={() => reload()} />
      ) : !data ? null : !data.available ? (
        <p className="text-sm text-muted">{data.error || 'Prayer times are unavailable right now.'}</p>
      ) : (
        <>
          <div className="grid grid-cols-2 gap-x-3 gap-y-1">
            {names.filter((n) => timings[n]).map((n) => {
              const isNext = typeof data.nextPrayer === 'string' && data.nextPrayer.startsWith(n);
              return (
                <div
                  key={n}
                  className={`flex items-center justify-between rounded px-1.5 py-1 text-sm ${isNext ? 'bg-accent-soft font-medium text-accent-ink' : ''}`}
                >
                  <span className={n === 'Sunrise' ? 'text-muted' : ''}>{n}</span>
                  <span className="tabular-nums">{fmtTime12(timings[n])}</span>
                </div>
              );
            })}
          </div>
          <div className="mt-3 border-t border-line pt-2 text-xs text-muted">
            Next: <span className="font-medium text-ink">{data.nextPrayer}</span> at {fmtTime12(data.nextPrayerTime)}
            {data.minutesUntilNext !== null && data.minutesUntilNext !== undefined ? ` (in ${data.minutesUntilNext} min)` : ''}
            {data.wakeUpTime && (
              <div className="mt-0.5">
                Recommended wake-up: <span className="font-medium text-ink">{fmtTime12(data.wakeUpTime)}</span> before Fajr
              </div>
            )}
          </div>
        </>
      )}
      <p className="mt-2 text-2xs text-subtle">
        {data?.source || 'Aladhan API'} · {data?.methodName || 'provider default method'} · Asr: {data?.asrSchool === 0 ? 'Shafi' : 'Hanafi'}
      </p>
    </Card>
  );
}
