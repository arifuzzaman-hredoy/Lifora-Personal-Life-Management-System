'use client';

import React, { useState } from 'react';
import { CheckCircle2, Circle, ShowerHead } from 'lucide-react';
import { errorMessage, post } from '@/lib/api';
import { useApi } from '@/lib/hooks';
import { useToast } from '@/lib/toast';
import { addDays, fmtDate, fmtTime12, isoDate } from '@/lib/format';
import { Card, Empty, ErrorBox, PageHeader, Progress, Skeleton, StatusBadge } from '@/components/ui';
import { ResourceManager } from '@/components/resource-manager';

type AnyRec = Record<string, any>;

export default function CarePage() {
  const [version, setVersion] = useState(0);
  return (
    <div className="space-y-5">
      <PageHeader
        title="Personal Care"
        subtitle="Keep up with grooming, hygiene and self-care routines — daily essentials and weekly tasks in one checklist."
      />
      <CareToday version={version} />
      <ResourceManager<AnyRec>
        resource="personal-care"
        title="Self-care tasks"
        createLabel="Add care task"
        emptyTitle="No self-care tasks yet"
        emptyMessage="Add tasks such as brushing teeth, skincare, hair care or nail trimming."
        searchText={(t) => `${t.title} ${t.category || ''} ${t.notes || ''}`}
        searchPlaceholder="Search tasks…"
        defaultValues={{ active: true, frequency: 'DAILY' }}
        onChanged={() => setVersion((v) => v + 1)}
        fields={[
          { key: 'title', label: 'Task', required: true, placeholder: 'e.g. Brush teeth' },
          { key: 'category', label: 'Category', placeholder: 'Hygiene, Grooming, Skincare…' },
          {
            key: 'frequency',
            label: 'Frequency',
            type: 'select',
            options: [
              { value: 'DAILY', label: 'Daily' },
              { value: 'WEEKLY', label: 'Weekly (on selected days)' },
            ],
            default: 'DAILY',
          },
          { key: 'preferredTime', label: 'Preferred time', type: 'time' },
          { key: 'daysOfWeek', label: 'Days (for weekly tasks)', placeholder: 'MON,WED,FRI', help: 'Comma-separated day codes: MON,TUE,WED,THU,FRI,SAT,SUN', full: true },
          { key: 'active', label: 'Active', type: 'checkbox', default: true },
          { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
        ]}
        columns={[
          { key: 'title', label: 'Task' },
          { key: 'category', label: 'Category' },
          { key: 'frequency', label: 'Frequency', render: (t) => <StatusBadge value={t.frequency || 'DAILY'} /> },
          { key: 'preferredTime', label: 'Time', render: (t) => (t.preferredTime ? fmtTime12(t.preferredTime) : '—') },
          { key: 'daysOfWeek', label: 'Days', render: (t) => (t.frequency === 'WEEKLY' ? t.daysOfWeek || '—' : 'Every day') },
          { key: 'active', label: 'Status', render: (t) => <StatusBadge value={t.active ? 'ACTIVE' : 'PAUSED'} /> },
        ]}
      />
    </div>
  );
}

function CareToday({ version }: { version: number }) {
  const toast = useToast();
  const [date, setDate] = useState(isoDate());
  const { data, loading, error, reload } = useApi<AnyRec[]>(`/api/v1/personal-care/today?date=${date}`, [date, version]);
  const [busy, setBusy] = useState<number | null>(null);

  const toggle = async (task: AnyRec) => {
    setBusy(task.task.id);
    try {
      const target = task.completed ? false : true;
      await post(`/api/v1/personal-care/${task.task.id}/log`, { date, completed: target });
      toast.success(target ? `${task.task.title} done` : `${task.task.title} unchecked`);
      reload(true);
      window.dispatchEvent(new CustomEvent('lifora:data-changed'));
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(null);
    }
  };

  const done = (data || []).filter((t) => t.completed).length;
  const pct = data && data.length ? Math.round((done / data.length) * 100) : 0;

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="section-title">Today&apos;s care checklist</h2>
        <div className="flex items-center gap-1.5">
          <button className="btn btn-secondary btn-sm" onClick={() => setDate(addDays(date, -1))}>←</button>
          <input type="date" className="input h-8 w-[150px] text-xs" value={date} onChange={(e) => setDate(e.target.value || isoDate())} aria-label="Care checklist date" />
          <button className="btn btn-secondary btn-sm" onClick={() => setDate(addDays(date, 1))}>→</button>
          <button className="btn btn-ghost btn-sm" onClick={() => setDate(isoDate())}>Today</button>
        </div>
      </div>
      <Card bodyClassName="p-0">
        {loading && !data ? (
          <div className="p-4"><Skeleton rows={4} /></div>
        ) : error && !data ? (
          <div className="p-4"><ErrorBox message={error} onRetry={() => reload()} /></div>
        ) : !data || data.length === 0 ? (
          <Empty title="No care tasks scheduled" message="Add self-care tasks below to build your daily checklist." icon={<ShowerHead size={18} />} />
        ) : (
          <>
            <div className="flex items-center gap-3 border-b border-line px-4 py-3">
              <div className="min-w-0 flex-1">
                <div className="flex items-center justify-between text-xs">
                  <span className="text-muted">{done} of {data.length} completed on {fmtDate(date)}</span>
                  <span className="font-medium tabular-nums text-ink">{pct}%</span>
                </div>
                <Progress value={pct} className="mt-1.5" />
              </div>
            </div>
            <ul className="divide-y divide-line">
              {data.map((item) => {
                const task = item.task;
                return (
                  <li key={task.id} className="flex items-center gap-3 px-4 py-2.5">
                    <button
                      onClick={() => toggle(item)}
                      disabled={busy === task.id}
                      className="flex h-5 w-5 shrink-0 items-center justify-center text-subtle hover:text-accent disabled:opacity-40"
                      aria-pressed={item.completed}
                      aria-label={item.completed ? `Uncheck ${task.title}` : `Complete ${task.title}`}
                    >
                      {item.completed ? <CheckCircle2 size={19} className="text-accent" /> : <Circle size={19} />}
                    </button>
                    <div className="min-w-0 flex-1">
                      <div className={`text-sm ${item.completed ? 'text-muted line-through' : 'font-medium text-ink'}`}>{task.title}</div>
                      <div className="text-xs text-muted">
                        {task.category || 'General'}
                        {task.preferredTime ? ` · ${fmtTime12(task.preferredTime)}` : ''}
                        {item.completedAt ? ` · done ${new Date(item.completedAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}` : ''}
                      </div>
                    </div>
                    <StatusBadge value={item.completed ? 'COMPLETED' : 'PENDING'} />
                  </li>
                );
              })}
            </ul>
          </>
        )}
      </Card>
    </div>
  );
}
