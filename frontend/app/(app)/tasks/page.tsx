'use client';

import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Check, CheckCircle2, GitBranch, ListTree, Pencil, Plus, RotateCcw, Search, Trash2, X } from 'lucide-react';
import { del, errorMessage, get, post, put } from '@/lib/api';
import { useApi } from '@/lib/hooks';
import { useToast } from '@/lib/toast';
import { useConfirm } from '@/lib/confirm';
import { fmtDate, fmtTime, fmtTime12, isoDate } from '@/lib/format';
import { Card, Empty, ErrorBox, Modal, PageHeader, Skeleton, Stat, StatusBadge } from '@/components/ui';

type AnyRec = Record<string, any>;

type TaskForm = {
  title: string;
  description: string;
  priority: string;
  status: string;
  dueDate: string;
  dueTime: string;
  category: string;
  recurrence: string;
  reminderMinutes: string;
  parentTaskId: string;
};

const EMPTY_FORM: TaskForm = {
  title: '',
  description: '',
  priority: 'MEDIUM',
  status: 'TODO',
  dueDate: isoDate(),
  dueTime: '',
  category: 'Personal',
  recurrence: 'NONE',
  reminderMinutes: '15',
  parentTaskId: '',
};

type FilterKey = 'all' | 'today' | 'overdue' | 'todo' | 'in_progress' | 'done';

export default function TasksPage() {
  const toast = useToast();
  const confirm = useConfirm();
  const { data: tasks, loading, error, reload, setData } = useApi<AnyRec[]>('/api/v1/tasks');
  const [summary, setSummary] = useState<AnyRec | null>(null);
  const [filter, setFilter] = useState<FilterKey>('all');
  const [query, setQuery] = useState('');
  const [category, setCategory] = useState('all');
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<AnyRec | null>(null);
  const [form, setForm] = useState<TaskForm>(EMPTY_FORM);
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [busy, setBusy] = useState<number | null>(null);
  const [detailTask, setDetailTask] = useState<AnyRec | null>(null);

  const loadSummary = useCallback(async () => {
    try {
      setSummary(await get<AnyRec>('/api/v1/tasks/summary'));
    } catch {
      /* summary is non-critical */
    }
  }, []);

  useEffect(() => {
    loadSummary();
  }, [loadSummary, tasks]);

  const today = isoDate();
  const isOpen = (t: AnyRec) => t.status !== 'DONE' && t.status !== 'CANCELLED';

  const categories = useMemo(() => {
    const set = new Set<string>();
    (tasks || []).forEach((t) => t.category && set.add(t.category));
    return Array.from(set).sort();
  }, [tasks]);

  const filtered = useMemo(() => {
    let list = tasks ? [...tasks] : [];
    if (filter === 'today') list = list.filter((t) => isOpen(t) && t.dueDate === today);
    else if (filter === 'overdue') list = list.filter((t) => isOpen(t) && t.dueDate && t.dueDate < today);
    else if (filter === 'todo') list = list.filter((t) => t.status === 'TODO');
    else if (filter === 'in_progress') list = list.filter((t) => t.status === 'IN_PROGRESS');
    else if (filter === 'done') list = list.filter((t) => t.status === 'DONE');
    if (category !== 'all') list = list.filter((t) => (t.category || '') === category);
    if (query.trim()) {
      const q = query.trim().toLowerCase();
      list = list.filter((t) => `${t.title} ${t.description || ''} ${t.category || ''}`.toLowerCase().includes(q));
    }
    const priorityRank: Record<string, number> = { URGENT: 0, HIGH: 1, MEDIUM: 2, LOW: 3 };
    list.sort((a, b) => {
      const aOpen = isOpen(a) ? 0 : 1;
      const bOpen = isOpen(b) ? 0 : 1;
      if (aOpen !== bOpen) return aOpen - bOpen;
      if (a.dueDate && b.dueDate && a.dueDate !== b.dueDate) return a.dueDate < b.dueDate ? -1 : 1;
      if (a.dueDate && !b.dueDate) return -1;
      if (!a.dueDate && b.dueDate) return 1;
      return (priorityRank[a.priority] ?? 2) - (priorityRank[b.priority] ?? 2);
    });
    return list;
  }, [tasks, filter, category, query, today]);

  const openCreate = (parentTaskId?: number) => {
    setEditing(null);
    setForm({ ...EMPTY_FORM, parentTaskId: parentTaskId ? String(parentTaskId) : '' });
    setFormError(null);
    setModalOpen(true);
  };

  const openEdit = (t: AnyRec) => {
    setEditing(t);
    setForm({
      title: t.title || '',
      description: t.description || '',
      priority: t.priority || 'MEDIUM',
      status: t.status || 'TODO',
      dueDate: t.dueDate || '',
      dueTime: t.dueTime ? String(t.dueTime).slice(0, 5) : '',
      category: t.category || '',
      recurrence: t.recurrence || 'NONE',
      reminderMinutes: t.reminderMinutes === null || t.reminderMinutes === undefined ? '' : String(t.reminderMinutes),
      parentTaskId: t.parentTaskId ? String(t.parentTaskId) : '',
    });
    setFormError(null);
    setModalOpen(true);
  };

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!form.title.trim()) {
      setFormError('Task title is required.');
      return;
    }
    const payload: AnyRec = {
      title: form.title.trim(),
      description: form.description.trim() || null,
      priority: form.priority,
      status: form.status,
      dueDate: form.dueDate || null,
      dueTime: form.dueTime ? `${form.dueTime}:00` : null,
      category: form.category.trim() || null,
      recurrence: form.recurrence,
      reminderMinutes: form.reminderMinutes === '' ? null : Number(form.reminderMinutes),
      parentTaskId: form.parentTaskId ? Number(form.parentTaskId) : null,
    };
    setSaving(true);
    setFormError(null);
    try {
      if (editing) {
        await put(`/api/v1/tasks/${editing.id}`, payload);
        toast.success('Task updated');
      } else {
        await post('/api/v1/tasks', payload);
        toast.success('Task created');
      }
      setModalOpen(false);
      await reload(true);
      window.dispatchEvent(new CustomEvent('lifora:data-changed'));
    } catch (err) {
      setFormError(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const complete = async (t: AnyRec) => {
    setBusy(t.id);
    try {
      const res = await post<{ nextOccurrence?: AnyRec | null }>(`/api/v1/tasks/${t.id}/complete`, {});
      toast.success(res?.nextOccurrence ? `Completed — next occurrence due ${fmtDate(res.nextOccurrence.dueDate)}` : 'Task completed');
      await reload(true);
      window.dispatchEvent(new CustomEvent('lifora:notifications-changed'));
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(null);
    }
  };

  const reopen = async (t: AnyRec) => {
    setBusy(t.id);
    try {
      await post(`/api/v1/tasks/${t.id}/reopen`, {});
      toast.success('Task reopened');
      await reload(true);
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(null);
    }
  };

  const remove = async (t: AnyRec) => {
    const subs = (tasks || []).filter((x) => x.parentTaskId === t.id);
    const ok = await confirm({
      title: 'Delete this task?',
      message: `“${t.title}”${subs.length ? ` and its ${subs.length} subtask(s)` : ''} will be permanently deleted. This cannot be undone.`,
      confirmLabel: 'Delete task',
      danger: true,
    });
    if (!ok) return;
    try {
      await del(`/api/v1/tasks/${t.id}`);
      setData((prev) => (prev ? prev.filter((x) => x.id !== t.id) : prev));
      toast.success('Task deleted');
      if (detailTask?.id === t.id) setDetailTask(null);
      await reload(true);
      window.dispatchEvent(new CustomEvent('lifora:data-changed'));
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  const parentTitle = (id?: number | null) => (id ? tasks?.find((t) => t.id === id)?.title : null);
  const activeTasks = (tasks || []).filter((t) => !t.parentTaskId);

  return (
    <div className="space-y-4">
      <PageHeader
        title="Task Management"
        subtitle="Capture tasks with priorities, due dates, recurrence, subtasks and dependencies. Completing a recurring task schedules the next one automatically."
        actions={
          <button className="btn btn-primary" onClick={() => openCreate()}>
            <Plus size={15} /> Add task
          </button>
        }
      />

      <div className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-6">
        <Stat label="Open now" value={(summary?.todo ?? 0) + (summary?.inProgress ?? 0)} hint={`${summary?.total ?? 0} tasks total`} />
        <Stat label="Due today" value={summary?.dueToday ?? 0} />
        <Stat label="Overdue" value={summary?.overdue ?? 0} tone={summary?.overdue ? 'danger' : 'default'} />
        <Stat label="Completed today" value={summary?.completedToday ?? 0} tone="accent" />
        <Stat label="To do" value={summary?.todo ?? 0} />
        <Stat label="In progress" value={summary?.inProgress ?? 0} />
      </div>

      <Card bodyClassName="p-0">
        <div className="flex flex-wrap items-center gap-2 border-b border-line px-3.5 py-2.5">
          <div className="flex flex-wrap gap-1">
            {(
              [
                ['all', 'All'],
                ['today', 'Today'],
                ['overdue', 'Overdue'],
                ['todo', 'To do'],
                ['in_progress', 'In progress'],
                ['done', 'Done'],
              ] as [FilterKey, string][]
            ).map(([key, label]) => (
              <button
                key={key}
                onClick={() => setFilter(key)}
                className={`rounded px-2.5 py-1 text-xs font-medium transition-colors ${
                  filter === key ? 'bg-accent-soft text-accent-ink' : 'text-muted hover:bg-canvas hover:text-ink'
                }`}
              >
                {label}
              </button>
            ))}
          </div>
          <div className="ml-auto flex flex-wrap items-center gap-2">
            <select className="input h-8 w-[140px] text-xs" value={category} onChange={(e) => setCategory(e.target.value)} aria-label="Filter by category">
              <option value="all">All categories</option>
              {categories.map((c) => (
                <option key={c} value={c}>
                  {c}
                </option>
              ))}
            </select>
            <div className="relative w-[200px]">
              <Search size={14} className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-subtle" />
              <input className="input h-8 pl-8 text-xs" placeholder="Search tasks…" value={query} onChange={(e) => setQuery(e.target.value)} aria-label="Search tasks" />
            </div>
          </div>
        </div>

        {loading && !tasks ? (
          <div className="p-4"><Skeleton rows={5} /></div>
        ) : error && !tasks ? (
          <div className="p-4"><ErrorBox message={error} onRetry={() => reload()} /></div>
        ) : filtered.length === 0 ? (
          <Empty
            title={query || filter !== 'all' ? 'No tasks match these filters' : 'No tasks yet'}
            message={query || filter !== 'all' ? 'Try changing the filter or search term.' : 'Add your first task to start organizing your work.'}
            action={<button className="btn btn-secondary btn-sm" onClick={() => openCreate()}><Plus size={14} /> Add task</button>}
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="tbl">
              <thead>
                <tr>
                  <th className="w-8" />
                  <th>Task</th>
                  <th>Due</th>
                  <th>Priority</th>
                  <th>Category</th>
                  <th>Recurrence</th>
                  <th>Status</th>
                  <th className="text-right">Actions</th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((t) => {
                  const open = isOpen(t);
                  const overdue = open && t.dueDate && t.dueDate < today;
                  const subs = (tasks || []).filter((x) => x.parentTaskId === t.id);
                  const subDone = subs.filter((x) => x.status === 'DONE').length;
                  return (
                    <tr key={t.id} className={t.status === 'DONE' ? 'opacity-70' : ''}>
                      <td>
                        {open ? (
                          <button
                            onClick={() => complete(t)}
                            disabled={busy === t.id}
                            className="flex h-5 w-5 items-center justify-center rounded-full border border-line-strong text-transparent hover:border-accent hover:text-accent disabled:opacity-40"
                            title="Mark complete"
                            aria-label={`Complete ${t.title}`}
                          >
                            <Check size={13} />
                          </button>
                        ) : (
                          <CheckCircle2 size={18} className={t.status === 'DONE' ? 'text-accent' : 'text-subtle'} />
                        )}
                      </td>
                      <td className="max-w-[320px]">
                        <div className={`truncate font-medium ${t.status === 'DONE' ? 'text-muted line-through' : 'text-ink'}`}>{t.title}</div>
                        {t.description && <div className="truncate text-xs text-muted">{t.description}</div>}
                        <div className="mt-0.5 flex flex-wrap items-center gap-1.5">
                          {t.parentTaskId && <span className="text-2xs text-subtle">Subtask of: {parentTitle(t.parentTaskId) || `#${t.parentTaskId}`}</span>}
                          {subs.length > 0 && (
                            <span className="text-2xs text-subtle">
                              {subDone}/{subs.length} subtasks
                            </span>
                          )}
                        </div>
                      </td>
                      <td className={`whitespace-nowrap text-xs ${overdue ? 'font-medium text-danger' : 'text-ink'}`}>
                        {t.dueDate ? (
                          <>
                            {fmtDate(t.dueDate, { withYear: t.dueDate.slice(0, 4) !== today.slice(0, 4) })}
                            {t.dueTime ? ` · ${fmtTime12(t.dueTime)}` : ''}
                            {overdue && <div className="text-2xs">Overdue</div>}
                          </>
                        ) : (
                          <span className="text-subtle">—</span>
                        )}
                      </td>
                      <td><StatusBadge value={t.priority} /></td>
                      <td className="text-xs text-muted">{t.category || '—'}</td>
                      <td className="text-xs text-muted">{t.recurrence && t.recurrence !== 'NONE' ? t.recurrence.charAt(0) + t.recurrence.slice(1).toLowerCase() : '—'}</td>
                      <td><StatusBadge value={t.status} /></td>
                      <td className="whitespace-nowrap text-right">
                        <div className="inline-flex items-center gap-0.5">
                          {t.status === 'DONE' && (
                            <button className="icon-btn h-7 w-7" onClick={() => reopen(t)} disabled={busy === t.id} title="Reopen task" aria-label="Reopen task">
                              <RotateCcw size={13} />
                            </button>
                          )}
                          <button className="icon-btn h-7 w-7" onClick={() => setDetailTask(t)} title="Subtasks & dependencies" aria-label="Subtasks and dependencies">
                            <ListTree size={14} />
                          </button>
                          <button className="icon-btn h-7 w-7" onClick={() => openEdit(t)} title="Edit" aria-label="Edit task">
                            <Pencil size={13} />
                          </button>
                          <button className="icon-btn h-7 w-7 hover:text-danger" onClick={() => remove(t)} title="Delete" aria-label="Delete task">
                            <Trash2 size={13} />
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
        {filtered.length > 0 && (
          <div className="border-t border-line px-3.5 py-2 text-2xs text-subtle">
            Showing {filtered.length} of {(tasks || []).length} tasks · {activeTasks.length} top-level
          </div>
        )}
      </Card>

      {/* Create / edit modal */}
      <Modal
        open={modalOpen}
        onClose={() => !saving && setModalOpen(false)}
        title={editing ? 'Edit task' : 'Add task'}
        size="lg"
        footer={
          <>
            <button className="btn btn-secondary" onClick={() => setModalOpen(false)} disabled={saving}>Cancel</button>
            <button type="submit" form="task-form" className="btn btn-primary" disabled={saving}>{saving ? 'Saving…' : editing ? 'Save changes' : 'Create task'}</button>
          </>
        }
      >
        <form id="task-form" onSubmit={submit} className="grid grid-cols-1 gap-x-4 gap-y-3 sm:grid-cols-2" noValidate>
          {formError && <div className="rounded border border-danger/25 bg-danger-soft px-3 py-2 text-sm text-danger sm:col-span-2">{formError}</div>}
          <div className="sm:col-span-2">
            <label className="label" htmlFor="tf-title">Title <span className="text-danger">*</span></label>
            <input id="tf-title" className="input" value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} maxLength={200} placeholder="e.g. Finish assignment chapter 3" autoFocus />
          </div>
          <div className="sm:col-span-2">
            <label className="label" htmlFor="tf-desc">Description</label>
            <textarea id="tf-desc" className="input" rows={2} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} placeholder="Optional details" />
          </div>
          <div>
            <label className="label" htmlFor="tf-priority">Priority</label>
            <select id="tf-priority" className="input" value={form.priority} onChange={(e) => setForm({ ...form, priority: e.target.value })}>
              <option value="LOW">Low</option>
              <option value="MEDIUM">Medium</option>
              <option value="HIGH">High</option>
              <option value="URGENT">Urgent</option>
            </select>
          </div>
          <div>
            <label className="label" htmlFor="tf-status">Status</label>
            <select id="tf-status" className="input" value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value })}>
              <option value="TODO">To do</option>
              <option value="IN_PROGRESS">In progress</option>
              <option value="DONE">Done</option>
              <option value="CANCELLED">Cancelled</option>
            </select>
          </div>
          <div>
            <label className="label" htmlFor="tf-due">Due date</label>
            <input id="tf-due" type="date" className="input" value={form.dueDate} onChange={(e) => setForm({ ...form, dueDate: e.target.value })} />
          </div>
          <div>
            <label className="label" htmlFor="tf-time">Due time</label>
            <input id="tf-time" type="time" className="input" value={form.dueTime} onChange={(e) => setForm({ ...form, dueTime: e.target.value })} />
          </div>
          <div>
            <label className="label" htmlFor="tf-cat">Category</label>
            <input id="tf-cat" className="input" value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })} maxLength={40} placeholder="Personal, Study, Work…" list="task-cat-list" />
            <datalist id="task-cat-list">
              {categories.map((c) => (
                <option key={c} value={c} />
              ))}
            </datalist>
          </div>
          <div>
            <label className="label" htmlFor="tf-rec">Recurrence</label>
            <select id="tf-rec" className="input" value={form.recurrence} onChange={(e) => setForm({ ...form, recurrence: e.target.value })}>
              <option value="NONE">Does not repeat</option>
              <option value="DAILY">Daily</option>
              <option value="WEEKLY">Weekly</option>
              <option value="MONTHLY">Monthly</option>
            </select>
            <p className="mt-1 text-2xs text-muted">When completed, the next occurrence is created automatically.</p>
          </div>
          <div>
            <label className="label" htmlFor="tf-rem">Reminder (minutes before due)</label>
            <input id="tf-rem" type="number" min={0} max={10080} className="input" value={form.reminderMinutes} onChange={(e) => setForm({ ...form, reminderMinutes: e.target.value })} placeholder="e.g. 15" />
          </div>
          <div>
            <label className="label" htmlFor="tf-parent">Parent task (optional)</label>
            <select id="tf-parent" className="input" value={form.parentTaskId} onChange={(e) => setForm({ ...form, parentTaskId: e.target.value })} disabled={Boolean(editing?.parentTaskId && false)}>
              <option value="">— None (top-level task) —</option>
              {(tasks || [])
                .filter((t) => !t.parentTaskId && t.id !== editing?.id)
                .map((t) => (
                  <option key={t.id} value={String(t.id)}>
                    {t.title}
                  </option>
                ))}
            </select>
          </div>
        </form>
      </Modal>

      {detailTask && (
        <TaskDetailModal
          task={detailTask}
          allTasks={tasks || []}
          onClose={() => setDetailTask(null)}
          onChanged={() => {
            reload(true);
            window.dispatchEvent(new CustomEvent('lifora:data-changed'));
          }}
          onAddSubtask={(taskId) => {
            setDetailTask(null);
            openCreate(taskId);
          }}
        />
      )}
    </div>
  );
}

function TaskDetailModal({
  task,
  allTasks,
  onClose,
  onChanged,
  onAddSubtask,
}: {
  task: AnyRec;
  allTasks: AnyRec[];
  onClose: () => void;
  onChanged: () => void;
  onAddSubtask: (taskId: number) => void;
}) {
  const toast = useToast();
  const [subtasks, setSubtasks] = useState<AnyRec[]>([]);
  const [deps, setDeps] = useState<AnyRec[]>([]);
  const [loading, setLoading] = useState(true);
  const [subTitle, setSubTitle] = useState('');
  const [depId, setDepId] = useState('');
  const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [s, d] = await Promise.all([
        get<AnyRec[]>(`/api/v1/tasks/${task.id}/subtasks`),
        get<AnyRec[]>(`/api/v1/tasks/${task.id}/dependencies`),
      ]);
      setSubtasks(s || []);
      setDeps(d || []);
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setLoading(false);
    }
  }, [task.id, toast]);

  useEffect(() => {
    load();
  }, [load]);

  const addSubtask = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!subTitle.trim()) return;
    setSaving(true);
    try {
      await post('/api/v1/tasks', { title: subTitle.trim(), parentTaskId: task.id, priority: 'MEDIUM', status: 'TODO', recurrence: 'NONE', category: task.category || 'Personal', dueDate: task.dueDate || null });
      setSubTitle('');
      toast.success('Subtask added');
      await load();
      onChanged();
    } catch (err) {
      toast.error(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const completeSubtask = async (sub: AnyRec) => {
    try {
      await post(`/api/v1/tasks/${sub.id}/complete`, {});
      toast.success('Subtask completed');
      await load();
      onChanged();
    } catch (err) {
      toast.error(errorMessage(err));
    }
  };

  const addDep = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!depId) return;
    setSaving(true);
    try {
      await post(`/api/v1/tasks/${task.id}/dependencies`, { dependsOnTaskId: Number(depId) });
      setDepId('');
      toast.success('Dependency added');
      await load();
      onChanged();
    } catch (err) {
      toast.error(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const removeDep = async (dep: AnyRec) => {
    try {
      await del(`/api/v1/tasks/${task.id}/dependencies/${dep.id}`);
      toast.success('Dependency removed');
      await load();
      onChanged();
    } catch (err) {
      toast.error(errorMessage(err));
    }
  };

  const existingDepIds = new Set(deps.map((d) => d.dependsOnTaskId));
  const candidates = allTasks.filter((t) => t.id !== task.id && !t.parentTaskId && !existingDepIds.has(t.id));

  return (
    <Modal open onClose={onClose} title={`Subtasks & dependencies — ${task.title}`} size="lg">
      <div className="space-y-5">
        <section>
          <div className="mb-2 flex items-center justify-between gap-2">
            <h3 className="flex items-center gap-1.5 text-sm font-semibold text-ink"><ListTree size={15} /> Subtasks</h3>
            <button className="btn btn-secondary btn-sm" onClick={() => onAddSubtask(task.id)}><Plus size={13} /> Add subtask</button>
          </div>
          {loading ? (
            <Skeleton rows={2} />
          ) : subtasks.length === 0 ? (
            <p className="rounded border border-dashed border-line px-3 py-3 text-xs text-muted">No subtasks yet. Add one below or use the button above for full options.</p>
          ) : (
            <ul className="divide-y divide-line rounded-md border border-line">
              {subtasks.map((s) => (
                <li key={s.id} className="flex items-center gap-2.5 px-3 py-2">
                  {s.status === 'DONE' ? (
                    <CheckCircle2 size={16} className="shrink-0 text-accent" />
                  ) : (
                    <button onClick={() => completeSubtask(s)} className="flex h-5 w-5 shrink-0 items-center justify-center rounded-full border border-line-strong text-transparent hover:border-accent hover:text-accent" title="Complete subtask" aria-label={`Complete ${s.title}`}>
                      <Check size={12} />
                    </button>
                  )}
                  <span className={`min-w-0 flex-1 truncate text-sm ${s.status === 'DONE' ? 'text-muted line-through' : 'text-ink'}`}>{s.title}</span>
                  <StatusBadge value={s.status} />
                </li>
              ))}
            </ul>
          )}
          <form onSubmit={addSubtask} className="mt-2 flex gap-2">
            <input className="input h-8 text-xs" value={subTitle} onChange={(e) => setSubTitle(e.target.value)} placeholder="Quick subtask title…" maxLength={200} aria-label="New subtask title" />
            <button type="submit" className="btn btn-secondary btn-sm shrink-0" disabled={saving || !subTitle.trim()}>
              <Plus size={13} /> Add
            </button>
          </form>
        </section>

        <section className="border-t border-line pt-4">
          <h3 className="mb-2 flex items-center gap-1.5 text-sm font-semibold text-ink"><GitBranch size={15} /> Depends on</h3>
          <p className="mb-2 text-xs text-muted">This task cannot be completed while any dependency is still open. Circular dependencies are rejected.</p>
          {loading ? (
            <Skeleton rows={2} />
          ) : deps.length === 0 ? (
            <p className="rounded border border-dashed border-line px-3 py-3 text-xs text-muted">No dependencies.</p>
          ) : (
            <ul className="divide-y divide-line rounded-md border border-line">
              {deps.map((d) => (
                <li key={d.id} className="flex items-center gap-2 px-3 py-2 text-sm">
                  <span className="min-w-0 flex-1 truncate">{d.dependsOnTitle}</span>
                  <StatusBadge value={d.dependsOnStatus} />
                  <button className="icon-btn h-7 w-7 hover:text-danger" onClick={() => removeDep(d)} title="Remove dependency" aria-label="Remove dependency">
                    <X size={14} />
                  </button>
                </li>
              ))}
            </ul>
          )}
          <form onSubmit={addDep} className="mt-2 flex gap-2">
            <select className="input h-8 text-xs" value={depId} onChange={(e) => setDepId(e.target.value)} aria-label="Select task to depend on">
              <option value="">Select a task…</option>
              {candidates.map((t) => (
                <option key={t.id} value={String(t.id)}>
                  {t.title} ({t.status})
                </option>
              ))}
            </select>
            <button type="submit" className="btn btn-secondary btn-sm shrink-0" disabled={saving || !depId}>
              <Plus size={13} /> Add
            </button>
          </form>
        </section>
      </div>
    </Modal>
  );
}
