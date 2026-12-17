'use client';

import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { AlertTriangle, History, Pencil, Play, Plus, ShieldCheck, Trash2, Workflow } from 'lucide-react';
import { del, errorMessage, get, post, put } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { useToast } from '@/lib/toast';
import { useConfirm } from '@/lib/confirm';
import { fmtDateTime, relativeTime } from '@/lib/format';
import { Card, Empty, ErrorBox, Modal, PageHeader, Skeleton, Stat, StatusBadge, Switch, Tabs } from '@/components/ui';

type AnyRec = Record<string, any>;
type TabKey = 'rules' | 'executions';

type RuleForm = {
  name: string;
  description: string;
  triggerType: string;
  actionType: string;
  scheduleCron: string;
  timezone: string;
  permissionLevel: string;
  enabled: boolean;
  actionTitle: string;
  actionMessage: string;
  actionUrl: string;
  actionPriority: string;
  taskTitle: string;
  taskPriority: string;
  taskCategory: string;
  taskDueInDays: string;
  actionConfigJson: string;
  triggerConfigJson: string;
};

const EMPTY_FORM: RuleForm = {
  name: '',
  description: '',
  triggerType: 'SCHEDULED',
  actionType: 'CREATE_NOTIFICATION',
  scheduleCron: '0 0 8 * * *',
  timezone: 'Asia/Dhaka',
  permissionLevel: 'L2',
  enabled: true,
  actionTitle: '',
  actionMessage: '',
  actionUrl: '/dashboard',
  actionPriority: 'NORMAL',
  taskTitle: '',
  taskPriority: 'MEDIUM',
  taskCategory: 'Automation',
  taskDueInDays: '0',
  actionConfigJson: '{}',
  triggerConfigJson: '{}',
};

const FRIENDLY: Record<string, string> = {
  CREATE_NOTIFICATION: 'Create notification',
  CREATE_TASK: 'Create task',
  MARK_MISSED: 'Mark missed',
  DAILY_BRIEFING: 'Daily briefing',
  OVERDUE_TASK_ALERT: 'Overdue task alert',
  DEADLINE_ALERT: 'Deadline alert',
  CONFLICT_ALERT: 'Conflict alert',
  DAILY_SUMMARY: 'Daily summary',
  WEEKLY_REPORT: 'Weekly report',
  SCHEDULED: 'Scheduled (cron)',
  OVERDUE_TASKS: 'Overdue tasks check',
  DEADLINE_ALERTS: 'Deadline alerts',
  CONFLICT_CHECK: 'Schedule conflict check',
  DAILY_SUMMARY_TRIGGER: 'Daily summary',
  WEEKLY_REPORT_TRIGGER: 'Weekly report',
  TASK_COMPLETED: 'When a task is completed',
};

function parseConfig(text: string, label: string): Record<string, unknown> {
  const trimmed = text.trim();
  if (!trimmed) return {};
  let parsed: unknown;
  try {
    parsed = JSON.parse(trimmed);
  } catch {
    throw new Error(`${label} must be valid JSON.`);
  }
  if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
    throw new Error(`${label} must be a JSON object like {"key":"value"}.`);
  }
  return parsed as Record<string, unknown>;
}

export default function AutomationsPage() {
  const toast = useToast();
  const confirm = useConfirm();
  const { prefs } = useAuth();
  const [tab, setTab] = useState<TabKey>('rules');
  const [rules, setRules] = useState<AnyRec[] | null>(null);
  const [executions, setExecutions] = useState<AnyRec[] | null>(null);
  const [summary, setSummary] = useState<AnyRec | null>(null);
  const [meta, setMeta] = useState<AnyRec | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<number | null>(null);
  const [execFilter, setExecFilter] = useState<number | 'all'>('all');
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<AnyRec | null>(null);
  const [form, setForm] = useState<RuleForm>(EMPTY_FORM);
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [confirmRun, setConfirmRun] = useState<AnyRec | null>(null);

  const loadAll = useCallback(async () => {
    setError(null);
    try {
      const [r, e, s, m] = await Promise.all([
        get<AnyRec[]>('/api/v1/automations'),
        get<AnyRec[]>('/api/v1/automations/executions'),
        get<AnyRec>('/api/v1/automations/summary'),
        get<AnyRec>('/api/v1/automations/meta'),
      ]);
      setRules(r || []);
      setExecutions(e || []);
      setSummary(s);
      setMeta(m);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const reloadExecutions = useCallback(async (ruleId?: number | 'all') => {
    try {
      const id = ruleId ?? execFilter;
      const e = await get<AnyRec[]>(id === 'all' ? '/api/v1/automations/executions' : `/api/v1/automations/executions?ruleId=${id}`);
      setExecutions(e || []);
    } catch (err) {
      toast.error(errorMessage(err));
    }
  }, [execFilter, toast]);

  const ruleName = (id?: number | null) => (rules || []).find((r) => r.id === id)?.name || `Rule #${id}`;

  const triggerLabel = (value?: string) => {
    const found = (meta?.triggerTypes || []).find((t: AnyRec) => t.value === value);
    return found?.label || FRIENDLY[String(value || '')] || String(value || '').replace(/_/g, ' ').toLowerCase();
  };
  const actionLabel = (value?: string) => {
    const found = (meta?.actionTypes || []).find((t: AnyRec) => t.value === value);
    return found?.label || FRIENDLY[String(value || '')] || String(value || '').replace(/_/g, ' ').toLowerCase();
  };

  const openCreate = () => {
    setEditing(null);
    setForm({ ...EMPTY_FORM, timezone: prefs?.timezone || 'Asia/Dhaka' });
    setFormError(null);
    setModalOpen(true);
  };

  const openEdit = (rule: AnyRec) => {
    const action = rule.actionConfig || {};
    const isNotification = rule.actionType === 'CREATE_NOTIFICATION';
    const isTask = rule.actionType === 'CREATE_TASK';
    setEditing(rule);
    setForm({
      ...EMPTY_FORM,
      name: rule.name || '',
      description: rule.description || '',
      triggerType: rule.triggerType || 'SCHEDULED',
      actionType: rule.actionType || 'CREATE_NOTIFICATION',
      scheduleCron: rule.scheduleCron || '',
      timezone: rule.timezone || prefs?.timezone || 'Asia/Dhaka',
      permissionLevel: rule.permissionLevel || 'L2',
      enabled: Boolean(rule.enabled),
      actionTitle: isNotification ? String(action.title || '') : '',
      actionMessage: isNotification ? String(action.message || '') : '',
      actionUrl: isNotification ? String(action.actionUrl || '') : '',
      actionPriority: isNotification ? String(action.priority || 'NORMAL') : 'NORMAL',
      taskTitle: isTask ? String(action.title || '') : '',
      taskPriority: isTask ? String(action.priority || 'MEDIUM') : 'MEDIUM',
      taskCategory: isTask ? String(action.category || '') : '',
      taskDueInDays: isTask && action.dueInDays !== undefined && action.dueInDays !== null ? String(action.dueInDays) : '0',
      actionConfigJson: JSON.stringify(rule.actionConfig || {}, null, 2),
      triggerConfigJson: JSON.stringify(rule.triggerConfig || {}, null, 2),
    });
    setFormError(null);
    setModalOpen(true);
  };

  const isScheduledTrigger = form.triggerType !== 'TASK_COMPLETED';

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!form.name.trim()) {
      setFormError('Rule name is required.');
      return;
    }
    if (isScheduledTrigger && !form.scheduleCron.trim()) {
      setFormError('A cron schedule is required for this trigger. Example: 0 0 8 * * * (daily at 08:00).');
      return;
    }
    let actionConfig: Record<string, unknown>;
    let triggerConfig: Record<string, unknown>;
    try {
      if (form.actionType === 'CREATE_NOTIFICATION') {
        actionConfig = {
          title: form.actionTitle.trim() || form.name.trim(),
          message: form.actionMessage.trim() || form.name.trim(),
          actionUrl: form.actionUrl.trim() || null,
          priority: form.actionPriority,
        };
      } else if (form.actionType === 'CREATE_TASK') {
        actionConfig = {
          title: form.taskTitle.trim() || form.name.trim(),
          priority: form.taskPriority,
          category: form.taskCategory.trim() || null,
          dueInDays: Number(form.taskDueInDays || 0),
        };
      } else {
        actionConfig = parseConfig(form.actionConfigJson, 'Action config');
      }
      triggerConfig = parseConfig(form.triggerConfigJson, 'Trigger config');
    } catch (err) {
      setFormError(err instanceof Error ? err.message : 'Invalid configuration.');
      return;
    }
    const payload = {
      name: form.name.trim(),
      description: form.description.trim() || null,
      triggerType: form.triggerType,
      triggerConfig,
      actionType: form.actionType,
      actionConfig,
      scheduleCron: isScheduledTrigger ? form.scheduleCron.trim() : null,
      timezone: form.timezone.trim() || prefs?.timezone || 'Asia/Dhaka',
      permissionLevel: form.permissionLevel,
      enabled: form.enabled,
    };
    setSaving(true);
    setFormError(null);
    try {
      if (editing) {
        await put(`/api/v1/automations/${editing.id}`, payload);
        toast.success('Automation rule updated');
      } else {
        await post('/api/v1/automations', payload);
        toast.success('Automation rule created');
      }
      setModalOpen(false);
      await loadAll();
    } catch (err) {
      setFormError(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const toggle = async (rule: AnyRec) => {
    setBusyId(rule.id);
    try {
      const updated = await post<AnyRec>(`/api/v1/automations/${rule.id}/toggle`, { enabled: !rule.enabled });
      toast.success(updated.enabled ? `“${rule.name}” enabled` : `“${rule.name}” paused`);
      await loadAll();
    } catch (err) {
      toast.error(errorMessage(err));
    } finally {
      setBusyId(null);
    }
  };

  const executeRun = async (rule: AnyRec, confirmed: boolean) => {
    setBusyId(rule.id);
    try {
      const exec = await post<AnyRec>(`/api/v1/automations/${rule.id}/run?confirm=${confirmed ? 'true' : 'false'}`, {});
      if (exec?.status === 'SUCCESS') toast.success(`“${rule.name}” ran successfully`);
      else if (exec?.status === 'PENDING_CONFIRMATION') toast.info('This rule requires explicit confirmation (L4).');
      else if (exec?.status === 'SKIPPED') toast.info(exec.resultMessage || 'Run skipped by automation policy');
      else if (exec?.status === 'FAILED') toast.error(exec.resultMessage || 'Automation run failed');
      else toast.success('Automation executed');
      await loadAll();
      if (exec?.status === 'PENDING_CONFIRMATION' && !confirmed) {
        setConfirmRun(rule);
      }
    } catch (err) {
      const message = errorMessage(err);
      if (!confirmed && /confirmation/i.test(message)) {
        setConfirmRun(rule);
      } else {
        toast.error(message);
      }
    } finally {
      setBusyId(null);
    }
  };

  const runNow = (rule: AnyRec) => {
    if (rule.permissionLevel === 'L4') {
      setConfirmRun(rule);
      return;
    }
    executeRun(rule, false);
  };

  const confirmAndRun = async () => {
    if (!confirmRun) return;
    const rule = confirmRun;
    setConfirmRun(null);
    await executeRun(rule, true);
  };

  const remove = async (rule: AnyRec) => {
    const ok = await confirm({
      title: 'Delete automation rule?',
      message: `“${rule.name}” will stop running and be permanently deleted. Past execution history may remain.`,
      confirmLabel: 'Delete rule',
      danger: true,
    });
    if (!ok) return;
    try {
      await del(`/api/v1/automations/${rule.id}`);
      toast.success('Automation rule deleted');
      if (execFilter === rule.id) setExecFilter('all');
      await loadAll();
    } catch (err) {
      toast.error(errorMessage(err));
    }
  };

  const shownExecutions = useMemo(() => {
    const list = executions || [];
    return execFilter === 'all' ? list : list.filter((e) => e.ruleId === execFilter);
  }, [executions, execFilter]);

  const permissionLevels: AnyRec[] = meta?.permissionLevels || [];

  return (
    <div className="space-y-4">
      <PageHeader
        title="Automation Center"
        subtitle="Persistent backend rules that run on a schedule or when something happens — with duplicate prevention, safe permission levels and a complete execution history."
        actions={
          <button className="btn btn-primary" onClick={openCreate}>
            <Plus size={15} /> New rule
          </button>
        }
      />

      <div className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-6">
        <Stat label="Total rules" value={summary?.totalRules ?? 0} icon={<Workflow size={15} />} />
        <Stat label="Enabled" value={summary?.enabledRules ?? 0} tone="accent" />
        <Stat label="Executions" value={summary?.totalExecutions ?? 0} icon={<History size={15} />} />
        <Stat label="Successful" value={summary?.successful ?? 0} />
        <Stat label="Skipped" value={summary?.skipped ?? 0} />
        <Stat label="Pending confirmation" value={summary?.pendingConfirmation ?? 0} tone={summary?.pendingConfirmation ? 'warn' : 'default'} />
      </div>

      {!loading && permissionLevels.length > 0 && (
        <details className="card px-4 py-3">
          <summary className="flex cursor-pointer items-center gap-2 text-sm font-medium text-ink">
            <ShieldCheck size={15} className="text-accent" /> Permission levels — automations never silently exceed what you allow
          </summary>
          <ul className="mt-3 grid grid-cols-1 gap-2 text-xs md:grid-cols-2 xl:grid-cols-3">
            {permissionLevels.map((p) => (
              <li key={p.value} className="rounded border border-line bg-canvas/50 px-3 py-2">
                <div className="font-semibold text-ink">{p.label}</div>
                <div className="mt-0.5 text-muted">{p.description}</div>
              </li>
            ))}
          </ul>
        </details>
      )}

      <Tabs<TabKey>
        value={tab}
        onChange={setTab}
        tabs={[
          { value: 'rules', label: 'Rules', count: rules?.length },
          { value: 'executions', label: 'Execution history', count: executions?.length },
        ]}
      />

      {tab === 'rules' && (
        <Card bodyClassName="p-0">
          {loading && !rules ? (
            <div className="p-4"><Skeleton rows={4} /></div>
          ) : error && !rules ? (
            <div className="p-4"><ErrorBox message={error} onRetry={loadAll} /></div>
          ) : !rules || rules.length === 0 ? (
            <Empty
              title="No automation rules yet"
              message="Create a rule such as a daily morning briefing, an overdue-task alert, or a weekly report — running on your schedule."
              icon={<Workflow size={18} />}
              action={<button className="btn btn-secondary btn-sm" onClick={openCreate}><Plus size={14} /> New rule</button>}
            />
          ) : (
            <div className="overflow-x-auto">
              <table className="tbl">
                <thead>
                  <tr>
                    <th>Rule</th>
                    <th>Trigger</th>
                    <th>Action</th>
                    <th>Level</th>
                    <th>Last / next run</th>
                    <th>Enabled</th>
                    <th className="text-right">Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {rules.map((r) => (
                    <tr key={r.id}>
                      <td className="max-w-[260px]">
                        <div className="font-medium text-ink">{r.name}</div>
                        {r.description && <div className="line-clamp-2 text-xs text-muted">{r.description}</div>}
                      </td>
                      <td className="text-xs">
                        <div>{triggerLabel(r.triggerType)}</div>
                        {r.scheduleCron && <div className="mt-0.5 font-mono text-2xs text-muted">{r.scheduleCron} · {r.timezone}</div>}
                      </td>
                      <td className="text-xs">{actionLabel(r.actionType)}</td>
                      <td>
                        <span
                          className={`badge ${
                            r.permissionLevel === 'L4'
                              ? 'bg-warn-soft text-warn'
                              : r.permissionLevel === 'L0'
                                ? 'bg-danger-soft text-danger'
                                : 'bg-accent-soft text-accent-ink'
                          }`}
                          title={permissionLevels.find((p) => p.value === r.permissionLevel)?.description || ''}
                        >
                          {r.permissionLevel}
                        </span>
                      </td>
                      <td className="whitespace-nowrap text-xs text-muted">
                        <div>Last: {r.lastRunAt ? relativeTime(r.lastRunAt) : 'never'}</div>
                        <div>Next: {r.nextRunAt ? fmtDateTime(r.nextRunAt) : '—'}</div>
                      </td>
                      <td>
                        <Switch checked={Boolean(r.enabled)} onChange={() => toggle(r)} disabled={busyId === r.id} label={<span className="sr-only">{`Enable ${r.name}`}</span>} />
                      </td>
                      <td className="whitespace-nowrap text-right">
                        <div className="inline-flex items-center gap-0.5">
                          <button
                            className="btn btn-secondary btn-sm"
                            onClick={() => runNow(r)}
                            disabled={busyId === r.id}
                            title={r.permissionLevel === 'L4' ? 'Run with explicit confirmation' : 'Run now'}
                          >
                            <Play size={12} /> {busyId === r.id ? 'Running…' : 'Run'}
                          </button>
                          <button
                            className="icon-btn h-7 w-7"
                            title="View executions"
                            aria-label={`View executions for ${r.name}`}
                            onClick={() => {
                              setExecFilter(r.id);
                              setTab('executions');
                            }}
                          >
                            <History size={14} />
                          </button>
                          <button className="icon-btn h-7 w-7" title="Edit" aria-label={`Edit ${r.name}`} onClick={() => openEdit(r)}>
                            <Pencil size={13} />
                          </button>
                          <button className="icon-btn h-7 w-7 hover:text-danger" title="Delete" aria-label={`Delete ${r.name}`} onClick={() => remove(r)}>
                            <Trash2 size={13} />
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </Card>
      )}

      {tab === 'executions' && (
        <Card
          title="Execution history (latest 100)"
          action={
            <select
              className="input h-8 w-[200px] text-xs"
              value={String(execFilter)}
              onChange={(e) => {
                const value = e.target.value === 'all' ? 'all' : Number(e.target.value);
                setExecFilter(value);
                reloadExecutions(value);
              }}
              aria-label="Filter executions by rule"
            >
              <option value="all">All rules</option>
              {(rules || []).map((r) => (
                <option key={r.id} value={String(r.id)}>{r.name}</option>
              ))}
            </select>
          }
          bodyClassName="p-0"
        >
          {loading && !executions ? (
            <div className="p-4"><Skeleton rows={5} /></div>
          ) : error && !executions ? (
            <div className="p-4"><ErrorBox message={error} onRetry={loadAll} /></div>
          ) : shownExecutions.length === 0 ? (
            <Empty title="No executions yet" message="Run a rule manually with the Run button, or wait for its schedule or trigger to fire." icon={<History size={18} />} />
          ) : (
            <div className="overflow-x-auto">
              <table className="tbl">
                <thead>
                  <tr>
                    <th>When</th>
                    <th>Rule</th>
                    <th>Trigger source</th>
                    <th>Status</th>
                    <th>Result</th>
                  </tr>
                </thead>
                <tbody>
                  {shownExecutions.map((ex) => (
                    <tr key={ex.id}>
                      <td className="whitespace-nowrap text-xs text-muted">{fmtDateTime(ex.executedAt)}</td>
                      <td className="font-medium">{ruleName(ex.ruleId)}</td>
                      <td className="text-xs text-muted">{String(ex.triggerSource || '').replace(/_/g, ' ').toLowerCase()}</td>
                      <td><StatusBadge value={ex.status} /></td>
                      <td className="max-w-[420px] text-xs text-muted">{ex.resultMessage || '—'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </Card>
      )}

      <Modal
        open={modalOpen}
        onClose={() => !saving && setModalOpen(false)}
        title={editing ? 'Edit automation rule' : 'New automation rule'}
        size="lg"
        footer={
          <>
            <button className="btn btn-secondary" onClick={() => setModalOpen(false)} disabled={saving}>Cancel</button>
            <button type="submit" form="automation-form" className="btn btn-primary" disabled={saving}>
              {saving ? 'Saving…' : editing ? 'Save changes' : 'Create rule'}
            </button>
          </>
        }
      >
        <form id="automation-form" onSubmit={submit} className="grid grid-cols-1 gap-x-4 gap-y-3 sm:grid-cols-2" noValidate>
          {formError && <div className="rounded border border-danger/25 bg-danger-soft px-3 py-2 text-sm text-danger sm:col-span-2">{formError}</div>}
          <div className="sm:col-span-2">
            <label className="label" htmlFor="au-name">Rule name <span className="text-danger">*</span></label>
            <input id="au-name" className="input" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} maxLength={160} placeholder="e.g. Morning briefing at 7 AM" autoFocus />
          </div>
          <div className="sm:col-span-2">
            <label className="label" htmlFor="au-desc">Description</label>
            <input id="au-desc" className="input" value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} maxLength={400} placeholder="What should this automation do?" />
          </div>
          <div>
            <label className="label" htmlFor="au-trigger">Trigger</label>
            <select id="au-trigger" className="input" value={form.triggerType} onChange={(e) => setForm({ ...form, triggerType: e.target.value })}>
              {(meta?.triggerTypes || []).map((t: AnyRec) => (
                <option key={t.value} value={t.value}>{t.label}</option>
              ))}
            </select>
          </div>
          <div>
            <label className="label" htmlFor="au-action">Action</label>
            <select id="au-action" className="input" value={form.actionType} onChange={(e) => setForm({ ...form, actionType: e.target.value })}>
              {(meta?.actionTypes || []).map((a: AnyRec) => (
                <option key={a.value} value={a.value}>{a.label}</option>
              ))}
              {!(meta?.actionTypes || []).some((a: AnyRec) => a.value === 'MARK_MISSED') && (
                <option value="MARK_MISSED">Mark missed</option>
              )}
            </select>
          </div>
          {isScheduledTrigger && (
            <>
              <div>
                <label className="label" htmlFor="au-cron">Cron schedule <span className="text-danger">*</span></label>
                <input id="au-cron" className="input font-mono" value={form.scheduleCron} onChange={(e) => setForm({ ...form, scheduleCron: e.target.value })} placeholder="0 0 8 * * *" />
                <p className="mt-1 text-2xs text-muted">6 fields: second minute hour day month weekday. <code>0 0 8 * * *</code> = daily at 08:00.</p>
              </div>
              <div>
                <label className="label" htmlFor="au-tz">Timezone</label>
                <input id="au-tz" className="input" value={form.timezone} onChange={(e) => setForm({ ...form, timezone: e.target.value })} placeholder="Asia/Dhaka" />
              </div>
            </>
          )}
          <div>
            <label className="label" htmlFor="au-level">Permission level</label>
            <select id="au-level" className="input" value={form.permissionLevel} onChange={(e) => setForm({ ...form, permissionLevel: e.target.value })}>
              {['L0', 'L1', 'L2', 'L3', 'L4'].map((lvl) => {
                const info = permissionLevels.find((p) => p.value === lvl);
                return (
                  <option key={lvl} value={lvl}>{info ? info.label : lvl}</option>
                );
              })}
            </select>
            <p className="mt-1 text-2xs text-muted">
              {permissionLevels.find((p) => p.value === form.permissionLevel)?.description || 'L0 is blocked, L1 can only report/recommend, L2–L3 can create notifications/tasks, L4 must be confirmed manually every run.'}
            </p>
          </div>
          <div className="flex items-end pb-1.5">
            <Switch checked={form.enabled} onChange={(v) => setForm({ ...form, enabled: v })} label={<span className="text-sm">Enabled</span>} />
          </div>

          <div className="sm:col-span-2 border-t border-line pt-3">
            <div className="mb-2 text-xs font-semibold uppercase tracking-wide text-subtle">Action options</div>
            {form.actionType === 'CREATE_NOTIFICATION' && (
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <div>
                  <label className="label" htmlFor="au-n-title">Notification title</label>
                  <input id="au-n-title" className="input" value={form.actionTitle} onChange={(e) => setForm({ ...form, actionTitle: e.target.value })} maxLength={180} placeholder="Defaults to rule name" />
                </div>
                <div>
                  <label className="label" htmlFor="au-n-prio">Priority</label>
                  <select id="au-n-prio" className="input" value={form.actionPriority} onChange={(e) => setForm({ ...form, actionPriority: e.target.value })}>
                    <option value="LOW">Low</option>
                    <option value="NORMAL">Normal</option>
                    <option value="HIGH">High</option>
                    <option value="URGENT">Urgent</option>
                  </select>
                </div>
                <div className="sm:col-span-2">
                  <label className="label" htmlFor="au-n-msg">Notification message</label>
                  <textarea id="au-n-msg" className="input" rows={2} value={form.actionMessage} onChange={(e) => setForm({ ...form, actionMessage: e.target.value })} maxLength={600} placeholder="Defaults to rule name" />
                </div>
                <div className="sm:col-span-2">
                  <label className="label" htmlFor="au-n-url">Action link (path in LIFORA)</label>
                  <input id="au-n-url" className="input" value={form.actionUrl} onChange={(e) => setForm({ ...form, actionUrl: e.target.value })} maxLength={300} placeholder="/tasks" />
                </div>
              </div>
            )}
            {form.actionType === 'CREATE_TASK' && (
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <div className="sm:col-span-2">
                  <label className="label" htmlFor="au-t-title">Task title</label>
                  <input id="au-t-title" className="input" value={form.taskTitle} onChange={(e) => setForm({ ...form, taskTitle: e.target.value })} maxLength={200} placeholder="Defaults to rule name" />
                </div>
                <div>
                  <label className="label" htmlFor="au-t-prio">Priority</label>
                  <select id="au-t-prio" className="input" value={form.taskPriority} onChange={(e) => setForm({ ...form, taskPriority: e.target.value })}>
                    <option value="LOW">Low</option>
                    <option value="MEDIUM">Medium</option>
                    <option value="HIGH">High</option>
                    <option value="URGENT">Urgent</option>
                  </select>
                </div>
                <div>
                  <label className="label" htmlFor="au-t-cat">Category</label>
                  <input id="au-t-cat" className="input" value={form.taskCategory} onChange={(e) => setForm({ ...form, taskCategory: e.target.value })} maxLength={40} />
                </div>
                <div>
                  <label className="label" htmlFor="au-t-due">Due in (days from run)</label>
                  <input id="au-t-due" type="number" min={0} max={365} className="input" value={form.taskDueInDays} onChange={(e) => setForm({ ...form, taskDueInDays: e.target.value })} />
                </div>
              </div>
            )}
            {form.actionType !== 'CREATE_NOTIFICATION' && form.actionType !== 'CREATE_TASK' && (
              <div>
                <label className="label" htmlFor="au-action-json">Action config (JSON object)</label>
                <textarea id="au-action-json" className="input font-mono text-xs" rows={4} value={form.actionConfigJson} onChange={(e) => setForm({ ...form, actionConfigJson: e.target.value })} spellCheck={false} />
                <p className="mt-1 text-2xs text-muted">Optional settings for this action. Leave as {'{}'} if unsure.</p>
              </div>
            )}
          </div>

          <div className="sm:col-span-2">
            <label className="label" htmlFor="au-trigger-json">Trigger config (optional JSON object)</label>
            <textarea id="au-trigger-json" className="input font-mono text-xs" rows={2} value={form.triggerConfigJson} onChange={(e) => setForm({ ...form, triggerConfigJson: e.target.value })} spellCheck={false} />
            <p className="mt-1 text-2xs text-muted">{meta?.examples?.scheduledCron || 'Trigger filters and options, usually left as {}.'}</p>
          </div>
        </form>
      </Modal>

      <Modal
        open={Boolean(confirmRun)}
        onClose={() => setConfirmRun(null)}
        title="Confirm sensitive automation run"
        size="sm"
        footer={
          <>
            <button className="btn btn-secondary" onClick={() => setConfirmRun(null)}>Cancel</button>
            <button className="btn btn-primary" onClick={confirmAndRun}>
              <ShieldCheck size={14} /> Confirm & run
            </button>
          </>
        }
      >
        <div className="flex gap-3">
          <AlertTriangle size={20} className="mt-0.5 shrink-0 text-warn" />
          <div className="space-y-2 text-sm text-ink">
            <p>
              <strong>{confirmRun?.name}</strong> is a level <strong>{confirmRun?.permissionLevel}</strong> automation. It will not run automatically —
              you must explicitly confirm each run.
            </p>
            <p className="text-xs text-muted">
              Trigger: {confirmRun ? triggerLabel(confirmRun.triggerType) : ''} · Action: {confirmRun ? actionLabel(confirmRun.actionType) : ''}. Choose “Confirm &amp; run” to execute it now.
            </p>
          </div>
        </div>
      </Modal>
    </div>
  );
}
