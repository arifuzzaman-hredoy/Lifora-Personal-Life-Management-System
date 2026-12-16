'use client';

import React, { useEffect, useMemo, useState } from 'react';
import { Pause, Play, ShieldCheck, Target, Timer, Zap } from 'lucide-react';
import { del, errorMessage, get, post } from '@/lib/api';
import { useApi } from '@/lib/hooks';
import { useToast } from '@/lib/toast';
import { useConfirm } from '@/lib/confirm';
import { addDays, fmtDate, fmtDateTime, fmtMinutes, isoDate } from '@/lib/format';
import { BarChart, Card, Empty, ErrorBox, Modal, PageHeader, Progress, Skeleton, Stat, StatusBadge, Tabs } from '@/components/ui';
import { ResourceManager, humanizeOption } from '@/components/resource-manager';

type AnyRec = Record<string, any>;
type TabKey = 'overview' | 'focus' | 'usage' | 'distractions' | 'detox';

const pad = (n: number) => (n < 10 ? `0${n}` : String(n));

function fmtClock(totalSeconds: number): string {
  const s = Math.max(0, Math.floor(totalSeconds));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = s % 60;
  return h > 0 ? `${h}:${pad(m)}:${pad(sec)}` : `${pad(m)}:${pad(sec)}`;
}

export default function WellnessPage() {
  const [tab, setTab] = useState<TabKey>('focus');
  const [version, setVersion] = useState(0);
  const bump = () => setVersion((v) => v + 1);
  return (
    <div>
      <PageHeader title="Digital Wellness" subtitle="Stay intentional with your screen time. Run focus sessions, log digital usage, understand distractions and plan digital detoxes." />
      <Tabs<TabKey>
        value={tab}
        onChange={setTab}
        tabs={[
          { value: 'focus', label: 'Focus timer' },
          { value: 'overview', label: 'Overview' },
          { value: 'usage', label: 'Digital usage' },
          { value: 'distractions', label: 'Distractions' },
          { value: 'detox', label: 'Detox plans' },
        ]}
      />
      <div className="mt-4">
        {tab === 'focus' && <FocusTab version={version} onChanged={bump} />}
        {tab === 'overview' && <OverviewTab version={version} />}
        {tab === 'usage' && (
          <ResourceManager<AnyRec>
            resource="digital-usage"
            title="Digital usage logs"
            createLabel="Log usage"
            emptyTitle="No usage logs yet"
            emptyMessage="Log minutes spent per category (social media, video, games…) to understand your habits."
            searchText={(u) => `${u.category} ${u.appName || ''} ${u.notes || ''}`}
            searchPlaceholder="Search usage logs…"
            defaultValues={{ logDate: isoDate(), category: 'SOCIAL_MEDIA', minutes: 30 }}
            onChanged={bump}
            fields={[
              { key: 'logDate', label: 'Date', type: 'date', required: true, default: isoDate() },
              { key: 'category', label: 'Category', type: 'select', options: humanizeOption(['SOCIAL_MEDIA', 'VIDEO', 'GAMING', 'NEWS', 'MESSAGING', 'SHOPPING', 'WORK', 'OTHER']), default: 'SOCIAL_MEDIA' },
              { key: 'appName', label: 'App / website', placeholder: 'e.g. YouTube, Facebook' },
              { key: 'minutes', label: 'Minutes', type: 'number', required: true, min: 0, max: 1440, default: 30 },
              { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'logDate', label: 'Date', render: (u) => fmtDate(u.logDate) },
              { key: 'category', label: 'Category', render: (u) => <StatusBadge value={u.category} /> },
              { key: 'appName', label: 'App' },
              { key: 'minutes', label: 'Minutes', render: (u) => `${u.minutes || 0} min` },
            ]}
          />
        )}
        {tab === 'distractions' && (
          <ResourceManager<AnyRec>
            resource="distraction-logs"
            title="Distraction log"
            createLabel="Log distraction"
            emptyTitle="No distractions logged"
            emptyMessage="When you notice a distraction, note the trigger and how long it pulled you away."
            searchText={(d) => `${d.activity || ''} ${d.triggerNote || ''} ${d.notes || ''}`}
            searchPlaceholder="Search distractions…"
            defaultValues={{ occurredAt: new Date().toISOString(), durationMinutes: 5 }}
            onChanged={bump}
            fields={[
              { key: 'occurredAt', label: 'When', type: 'datetime', required: true },
              { key: 'activity', label: 'Activity', placeholder: 'e.g. Opened Instagram' },
              { key: 'triggerNote', label: 'Trigger', placeholder: 'Boredom, notification, stress…' },
              { key: 'durationMinutes', label: 'Minutes lost', type: 'number', min: 0, max: 1440, default: 5 },
              { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'occurredAt', label: 'When', render: (d) => fmtDateTime(d.occurredAt) },
              { key: 'activity', label: 'Activity' },
              { key: 'triggerNote', label: 'Trigger', render: (d) => <span className="text-muted">{d.triggerNote || '—'}</span> },
              { key: 'durationMinutes', label: 'Lost', render: (d) => `${d.durationMinutes || 0} min` },
            ]}
          />
        )}
        {tab === 'detox' && (
          <ResourceManager<AnyRec>
            resource="detox-plans"
            title="Digital detox plans"
            createLabel="Create detox plan"
            emptyTitle="No detox plans yet"
            emptyMessage="Plan a period with a daily screen-time limit for a category you want to cut back on."
            searchText={(p) => `${p.title} ${p.targetCategory || ''} ${p.notes || ''}`}
            searchPlaceholder="Search detox plans…"
            defaultValues={{ startDate: isoDate(), endDate: addDays(isoDate(), 6), targetCategory: 'SOCIAL_MEDIA', dailyLimitMinutes: 30, status: 'PLANNED' }}
            onChanged={bump}
            fields={[
              { key: 'title', label: 'Plan title', required: true, placeholder: 'e.g. Social media detox week' },
              { key: 'targetCategory', label: 'Target category', type: 'select', options: humanizeOption(['SOCIAL_MEDIA', 'VIDEO', 'GAMING', 'NEWS', 'MESSAGING', 'SHOPPING', 'ALL']), default: 'SOCIAL_MEDIA' },
              { key: 'startDate', label: 'Start date', type: 'date', required: true },
              { key: 'endDate', label: 'End date', type: 'date', required: true },
              { key: 'dailyLimitMinutes', label: 'Daily limit (minutes)', type: 'number', min: 1, max: 1440, default: 30 },
              { key: 'status', label: 'Status', type: 'select', options: humanizeOption(['PLANNED', 'ACTIVE', 'COMPLETED', 'CANCELLED']), default: 'PLANNED' },
              { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'title', label: 'Plan' },
              { key: 'targetCategory', label: 'Category', render: (p) => <StatusBadge value={p.targetCategory} /> },
              { key: 'startDate', label: 'Start', render: (p) => fmtDate(p.startDate) },
              { key: 'endDate', label: 'End', render: (p) => fmtDate(p.endDate) },
              { key: 'dailyLimitMinutes', label: 'Daily limit', render: (p) => `${p.dailyLimitMinutes} min` },
              { key: 'status', label: 'Status', render: (p) => <StatusBadge value={p.status} /> },
            ]}
          />
        )}
      </div>
    </div>
  );
}

function ActiveFocus({ session, onChanged }: { session: AnyRec; onChanged: () => void }) {
  const toast = useToast();
  const [now, setNow] = useState(Date.now());
  const [busy, setBusy] = useState(false);
  const [finishOpen, setFinishOpen] = useState(false);
  const [notes, setNotes] = useState('');

  useEffect(() => {
    const t = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(t);
  }, []);

  const startMs = new Date(session.startAt).getTime();
  const elapsedSec = Math.max(0, (now - startMs) / 1000);
  const plannedSec = (session.plannedMinutes || 25) * 60;
  const remaining = plannedSec - elapsedSec;
  const pct = Math.min(100, (elapsedSec / Math.max(1, plannedSec)) * 100);

  const distract = async () => {
    try {
      await post(`/api/v1/focus-sessions/${session.id}/distraction`, {});
      toast.info('Distraction recorded — refocus on your task');
      onChanged();
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  const complete = async () => {
    setBusy(true);
    try {
      const minutes = Math.max(1, Math.round(elapsedSec / 60));
      await post(`/api/v1/focus-sessions/${session.id}/complete`, { actualMinutes: minutes, notes: notes.trim() || null });
      toast.success(`Focus session completed — ${minutes} minute${minutes === 1 ? '' : 's'}`);
      setFinishOpen(false);
      onChanged();
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  const cancel = async () => {
    try {
      await post(`/api/v1/focus-sessions/${session.id}/cancel`, {});
      toast.info('Focus session cancelled');
      onChanged();
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  return (
    <Card className={remaining <= 0 ? 'border-accent/50' : ''}>
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="min-w-0">
          <div className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-accent">
            <span className="h-2 w-2 animate-pulse rounded-full bg-accent" /> Focus session in progress
          </div>
          <div className="mt-1 truncate text-lg font-semibold text-ink">{session.title}</div>
          <div className="text-xs text-muted">
            {session.category || 'Focus'} · planned {session.plannedMinutes} min · {session.distractionCount || 0} distraction{session.distractionCount === 1 ? '' : 's'} · started {new Date(session.startAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
          </div>
        </div>
        <div className="text-right">
          <div className="text-3xl font-semibold tabular-nums tracking-tight text-ink">{remaining > 0 ? fmtClock(remaining) : fmtClock(elapsedSec)}</div>
          <div className="text-xs text-muted">{remaining > 0 ? 'remaining' : `+${fmtClock(elapsedSec - plannedSec)} over plan — wrap up when ready`}</div>
        </div>
      </div>
      <Progress value={pct} className="mt-3" tone={remaining <= 0 ? 'accent' : undefined} />
      <div className="mt-3 flex flex-wrap items-center gap-2">
        <button className="btn btn-primary btn-sm" onClick={() => setFinishOpen(true)} disabled={busy}>
          <ShieldCheck size={14} /> Complete session
        </button>
        <button className="btn btn-secondary btn-sm" onClick={distract}>
          <Zap size={14} /> I got distracted
        </button>
        <button className="btn btn-ghost btn-sm" onClick={cancel} disabled={busy}>
          <Pause size={14} /> Cancel session
        </button>
      </div>
      <Modal
        open={finishOpen}
        onClose={() => !busy && setFinishOpen(false)}
        title="Complete focus session"
        size="sm"
        footer={
          <>
            <button className="btn btn-secondary" onClick={() => setFinishOpen(false)} disabled={busy}>Not yet</button>
            <button className="btn btn-primary" onClick={complete} disabled={busy}>{busy ? 'Saving…' : 'Complete session'}</button>
          </>
        }
      >
        <p className="text-sm text-muted">
          You focused for <strong className="text-ink">{Math.max(1, Math.round(elapsedSec / 60))} minutes</strong>. Add an optional note about what you worked on.
        </p>
        <label className="label mt-3" htmlFor="focus-notes">Notes</label>
        <textarea id="focus-notes" className="input" rows={2} value={notes} onChange={(e) => setNotes(e.target.value)} placeholder="What did you accomplish?" maxLength={400} />
      </Modal>
    </Card>
  );
}

function FocusTab({ version, onChanged }: { version: number; onChanged: () => void }) {
  const toast = useToast();
  const confirm = useConfirm();
  const { data, loading, error, reload } = useApi<AnyRec[]>('/api/v1/focus-sessions', [version]);
  const [title, setTitle] = useState('');
  const [category, setCategory] = useState('STUDY');
  const [minutes, setMinutes] = useState(25);
  const [starting, setStarting] = useState(false);

  const active = (data || []).find((s) => s.status === 'ACTIVE');
  const refresh = () => {
    reload(true);
    onChanged();
  };

  const start = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim()) {
      toast.error('Give your focus session a title');
      return;
    }
    setStarting(true);
    try {
      await post('/api/v1/focus-sessions/start', { title: title.trim(), category, plannedMinutes: Number(minutes) });
      toast.success('Focus session started — you got this!');
      setTitle('');
      refresh();
    } catch (err) {
      toast.error(errorMessage(err));
    } finally {
      setStarting(false);
    }
  };

  const remove = async (s: AnyRec) => {
    const ok = await confirm({ title: 'Delete this focus session?', message: 'The session record will be permanently removed.', confirmLabel: 'Delete', danger: true });
    if (!ok) return;
    try {
      await del(`/api/v1/focus-sessions/${s.id}`);
      toast.success('Focus session deleted');
      refresh();
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  return (
    <div className="space-y-4">
      {active && <ActiveFocus session={active} onChanged={refresh} />}

      {!active && (
        <Card title="Start a focus session">
          <form onSubmit={start} className="space-y-3">
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-[1fr_170px_130px]">
              <div>
                <label className="label" htmlFor="focus-title">What are you focusing on?</label>
                <input id="focus-title" className="input" value={title} onChange={(e) => setTitle(e.target.value)} placeholder="e.g. Study Data Structures chapter 4" maxLength={160} />
              </div>
              <div>
                <label className="label" htmlFor="focus-cat">Category</label>
                <select id="focus-cat" className="input" value={category} onChange={(e) => setCategory(e.target.value)}>
                  {['STUDY', 'WORK', 'DEEP_WORK', 'READING', 'CODING', 'OTHER'].map((c) => (
                    <option key={c} value={c}>{c.replace(/_/g, ' ').toLowerCase().replace(/\b\w/g, (x) => x.toUpperCase())}</option>
                  ))}
                </select>
              </div>
              <div>
                <label className="label" htmlFor="focus-min">Duration (min)</label>
                <input id="focus-min" type="number" className="input" min={1} max={240} value={minutes} onChange={(e) => setMinutes(Number(e.target.value))} />
              </div>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              {[15, 25, 45, 60, 90].map((m) => (
                <button type="button" key={m} onClick={() => setMinutes(m)} className={`rounded border px-2.5 py-1 text-xs font-medium ${minutes === m ? 'border-accent bg-accent-soft text-accent-ink' : 'border-line text-muted hover:bg-canvas'}`}>
                  {m} min
                </button>
              ))}
              <button type="submit" className="btn btn-primary ml-auto" disabled={starting || !title.trim()}>
                <Play size={15} /> {starting ? 'Starting…' : 'Start focus'}
              </button>
            </div>
          </form>
        </Card>
      )}

      <Card title="Focus history" bodyClassName="p-0">
        {loading && !data ? (
          <div className="p-4"><Skeleton rows={4} /></div>
        ) : error && !data ? (
          <div className="p-4"><ErrorBox message={error} onRetry={() => reload()} /></div>
        ) : !data || data.length === 0 ? (
          <Empty title="No focus sessions yet" message="Start a 25-minute focus session above and build your deep-work habit." icon={<Timer size={18} />} />
        ) : (
          <div className="overflow-x-auto">
            <table className="tbl">
              <thead>
                <tr>
                  <th>Session</th>
                  <th>Started</th>
                  <th>Planned</th>
                  <th>Actual</th>
                  <th>Distractions</th>
                  <th>Status</th>
                  <th className="text-right">Actions</th>
                </tr>
              </thead>
              <tbody>
                {data.map((s) => (
                  <tr key={s.id}>
                    <td>
                      <div className="font-medium">{s.title}</div>
                      <div className="text-xs text-muted">{s.category || 'Focus'}{s.notes ? ` · ${s.notes}` : ''}</div>
                    </td>
                    <td className="whitespace-nowrap text-xs text-muted">{fmtDateTime(s.startAt)}</td>
                    <td className="tabular-nums">{s.plannedMinutes} min</td>
                    <td className="tabular-nums">{s.actualMinutes != null ? `${s.actualMinutes} min` : '—'}</td>
                    <td className="tabular-nums">{s.distractionCount || 0}</td>
                    <td><StatusBadge value={s.status} /></td>
                    <td className="text-right">
                      {s.status !== 'ACTIVE' && (
                        <button className="btn btn-ghost btn-sm hover:text-danger" onClick={() => remove(s)}>
                          Delete
                        </button>
                      )}
                    </td>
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

function OverviewTab({ version }: { version: number }) {
  const { data, loading, error, reload } = useApi<AnyRec>('/api/v1/digital-wellness/overview', [version]);
  if (loading && !data) return <Card><Skeleton rows={5} /></Card>;
  if (error && !data) return <ErrorBox message={error} onRetry={() => reload()} />;
  if (!data) return null;
  const daily: AnyRec[] = data.dailyUsage || [];
  const usageCats = Object.entries((data.usageByCategory || {}) as Record<string, number>);
  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Focus time (30 days)" value={fmtMinutes(data.focusMinutes30d || 0)} hint={`${data.focusSessions30d || 0} sessions`} icon={<Target size={15} />} />
        <Stat label="Focus time (7 days)" value={fmtMinutes(data.focusMinutes7d || 0)} icon={<Timer size={15} />} />
        <Stat label="Avg distractions / session" value={data.avgDistractions ?? 0} hint="Last 30 days" icon={<Zap size={15} />} />
        <Stat label="Logged screen time" value={fmtMinutes(data.usageMinutes || 0)} hint={`${data.distractionEvents ?? 0} distractions · ${fmtMinutes(data.distractionMinutes || 0)}`} />
      </div>

      {data.activeDetox && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-md border border-accent/30 bg-accent-soft px-3.5 py-3 text-sm text-accent-ink">
          <span>
            <strong>Active detox:</strong> {data.activeDetox.title} ({fmtDate(data.activeDetox.startDate)} – {fmtDate(data.activeDetox.endDate)}) · limit {data.activeDetox.dailyLimitMinutes} min/day for {String(data.activeDetox.targetCategory || '').toLowerCase().replace(/_/g, ' ')}
          </span>
          <StatusBadge value="ACTIVE" />
        </div>
      )}

      <Card title="Last 7 days — usage vs focus minutes">
        {daily.length === 0 ? (
          <Empty title="No daily data yet" message="Log digital usage and complete focus sessions to see this chart." />
        ) : (
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
            <div>
              <div className="mb-1.5 text-xs font-medium text-muted">Logged screen time (min)</div>
              <BarChart data={daily.map((d) => ({ label: String(d.date).slice(8, 10), value: d.usageMinutes || 0 }))} tone="muted" format={(v) => `${v} min`} />
            </div>
            <div>
              <div className="mb-1.5 text-xs font-medium text-muted">Focus minutes</div>
              <BarChart data={daily.map((d) => ({ label: String(d.date).slice(8, 10), value: d.focusMinutes || 0 }))} format={(v) => `${v} min`} />
            </div>
          </div>
        )}
      </Card>

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <Card title="Usage by category">
          {usageCats.length === 0 ? (
            <Empty title="No usage logged" message="Log digital usage to see where your screen time goes." />
          ) : (
            <ul className="space-y-2.5">
              {usageCats.sort((a, b) => b[1] - a[1]).map(([cat, mins]) => (
                <li key={cat}>
                  <div className="flex items-center justify-between text-xs">
                    <span className="font-medium text-ink">{cat.replace(/_/g, ' ').toLowerCase().replace(/\b\w/g, (c) => c.toUpperCase())}</span>
                    <span className="tabular-nums text-muted">{fmtMinutes(mins)}</span>
                  </div>
                  <Progress value={(mins / Math.max(1, data.usageMinutes || 1)) * 100} className="mt-1" tone="warn" />
                </li>
              ))}
            </ul>
          )}
        </Card>
        <Card title="Recent focus sessions" bodyClassName="p-0">
          {(data.recentFocusSessions || []).length === 0 ? (
            <Empty title="No focus sessions yet" />
          ) : (
            <ul className="divide-y divide-line">
              {data.recentFocusSessions.map((s: AnyRec) => (
                <li key={s.id} className="flex items-center justify-between gap-2 px-4 py-2.5 text-sm">
                  <div className="min-w-0">
                    <div className="truncate font-medium">{s.title}</div>
                    <div className="text-xs text-muted">{fmtDateTime(s.startAt)} · {s.actualMinutes ?? 0} / {s.plannedMinutes} min</div>
                  </div>
                  <StatusBadge value={s.status} />
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>
    </div>
  );
}
