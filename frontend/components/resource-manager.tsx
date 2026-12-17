'use client';

import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Pencil, Plus, Search, Trash2 } from 'lucide-react';
import { del, errorMessage, post, put } from '@/lib/api';
import { useApi } from '@/lib/hooks';
import { fmtDate, fmtDateTime, fmtMoney, toLocalInput } from '@/lib/format';
import { useToast } from '@/lib/toast';
import { useConfirm } from '@/lib/confirm';
import { Card, Empty, ErrorBox, Modal, Skeleton, StatusBadge, humanize } from './ui';

export type FieldOption = { value: string | number; label: string };

export type FieldDef = {
  key: string;
  label: string;
  type?: 'text' | 'textarea' | 'number' | 'date' | 'time' | 'datetime' | 'select' | 'checkbox' | 'email' | 'month';
  options?: FieldOption[];
  required?: boolean;
  placeholder?: string;
  step?: string;
  help?: string;
  full?: boolean;
  default?: unknown;
  min?: number;
  max?: number;
  rows?: number;
};

export type ColumnDef<T> = {
  key: string;
  label: string;
  render?: (row: T) => React.ReactNode;
  className?: string;
};

type ResourceManagerProps<T extends Record<string, any>> = {
  resource: string;
  fields: FieldDef[];
  columns?: ColumnDef<T>[];
  title?: string;
  searchText?: (row: T) => string;
  searchPlaceholder?: string;
  defaultValues?: Record<string, unknown>;
  transform?: (payload: Record<string, unknown>, editing: T | null) => Record<string, unknown>;
  toForm?: (row: T) => Record<string, unknown>;
  onChanged?: () => void;
  refreshKey?: unknown;
  hideCreate?: boolean;
  hideEdit?: boolean;
  hideDelete?: boolean;
  createLabel?: string;
  emptyTitle?: string;
  emptyMessage?: string;
  rowActions?: (row: T, helpers: { reload: () => void }) => React.ReactNode;
  sort?: (a: T, b: T) => number;
  pageSize?: number;
  onData?: (rows: T[]) => void;
  deletePath?: (row: T) => string;
  formSize?: 'sm' | 'md' | 'lg' | 'xl';
  createLabelFor?: (label: string) => string;
};

function isBlank(v: unknown): boolean {
  return v === '' || v === undefined || v === null;
}

export function ResourceManager<T extends Record<string, any>>({
  resource,
  fields,
  columns,
  title,
  searchText,
  searchPlaceholder = 'Search…',
  defaultValues,
  transform,
  toForm,
  onChanged,
  refreshKey,
  hideCreate,
  hideEdit,
  hideDelete,
  createLabel = 'Add',
  emptyTitle = 'Nothing here yet',
  emptyMessage,
  rowActions,
  sort,
  pageSize = 25,
  onData,
  deletePath,
  formSize = 'lg',
  createLabelFor,
}: ResourceManagerProps<T>) {
  const { data, loading, error, reload, setData } = useApi<T[]>(`/api/v1/${resource}`);
  const toast = useToast();
  const confirm = useConfirm();
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(0);
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<T | null>(null);
  const [form, setForm] = useState<Record<string, unknown>>({});
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (refreshKey !== undefined) reload(true);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [refreshKey]);

  useEffect(() => {
    if (data && onData) onData(data);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [data]);

  const rows = useMemo(() => {
    let list = data ? [...data] : [];
    if (sort) list.sort(sort);
    if (query.trim() && searchText) {
      const q = query.trim().toLowerCase();
      list = list.filter((r) => searchText(r).toLowerCase().includes(q));
    }
    return list;
  }, [data, query, searchText, sort]);

  useEffect(() => setPage(0), [query]);
  const pageCount = Math.max(1, Math.ceil(rows.length / pageSize));
  const current = rows.slice(page * pageSize, page * pageSize + pageSize);

  const openCreate = () => {
    const initial: Record<string, unknown> = { ...(defaultValues || {}) };
    for (const f of fields) {
      if (initial[f.key] !== undefined) continue;
      if (f.default !== undefined) initial[f.key] = f.default;
      else if (f.type === 'checkbox') initial[f.key] = false;
      else initial[f.key] = '';
    }
    setEditing(null);
    setForm(initial);
    setFieldErrors({});
    setModalOpen(true);
  };

  const openEdit = (row: T) => {
    const initial: Record<string, unknown> = {};
    const custom = toForm ? toForm(row) : {};
    for (const f of fields) {
      const raw = custom[f.key] !== undefined ? custom[f.key] : (row as Record<string, unknown>)[f.key];
      if (f.type === 'checkbox') initial[f.key] = Boolean(raw);
      else if (f.type === 'datetime') initial[f.key] = toLocalInput(raw as string | null);
      else if (f.type === 'number') initial[f.key] = raw === null || raw === undefined ? '' : String(raw);
      else if (f.type === 'date' || f.type === 'time' || f.type === 'month') initial[f.key] = raw ? String(raw).slice(0, f.type === 'date' ? 10 : f.type === 'month' ? 7 : 5) : '';
      else initial[f.key] = raw === null || raw === undefined ? '' : String(raw);
    }
    setEditing(row);
    setForm(initial);
    setFieldErrors({});
    setModalOpen(true);
  };

  const convert = (f: FieldDef, value: unknown): unknown => {
    if (f.type === 'checkbox') return Boolean(value);
    if (isBlank(value)) return null;
    if (f.type === 'number') return Number(value);
    if (f.type === 'datetime') {
      const d = new Date(String(value));
      return isNaN(d.getTime()) ? null : d.toISOString();
    }
    if (f.type === 'time') {
      const s = String(value);
      return s.length === 5 ? `${s}:00` : s;
    }
    return value;
  };

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    const errs: Record<string, string> = {};
    for (const f of fields) {
      const v = form[f.key];
      if (f.required && (isBlank(v) || (f.type === 'checkbox' && !v))) errs[f.key] = 'Required';
    }
    if (Object.keys(errs).length) {
      setFieldErrors(errs);
      return;
    }
    let payload: Record<string, unknown> = editing ? { ...(editing as Record<string, unknown>) } : { ...(defaultValues || {}) };
    for (const f of fields) {
      const v = convert(f, form[f.key]);
      if (editing) {
        payload[f.key] = v;
      } else if (v !== null && v !== undefined && v !== '') {
        payload[f.key] = v;
      } else if (f.type === 'checkbox') {
        payload[f.key] = false;
      }
    }
    if (transform) payload = transform(payload, editing);
    setSaving(true);
    try {
      if (editing) {
        const saved = await put<T>(`/api/v1/${resource}/${editing.id}`, payload);
        setData((prev) => (prev ? prev.map((r) => (r.id === editing.id ? saved : r)) : prev));
        toast.success(`${title || createLabel.replace(/^Add\s+/i, '') || 'Record'} updated`);
      } else {
        const saved = await post<T>(`/api/v1/${resource}`, payload);
        setData((prev) => (prev ? [saved, ...prev] : [saved]));
        toast.success(`${title || createLabel.replace(/^Add\s+/i, '') || 'Record'} created`);
      }
      setModalOpen(false);
      reload(true);
      onChanged?.();
    } catch (err) {
      const fe = (err as { fieldErrors?: Record<string, string> }).fieldErrors;
      if (fe) setFieldErrors(fe);
      toast.error(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const remove = async (row: T) => {
    const label = (row as Record<string, unknown>).title || (row as Record<string, unknown>).name || (row as Record<string, unknown>).word || 'this record';
    const ok = await confirm({
      title: 'Delete this record?',
      message: `“${String(label)}” will be permanently deleted. This cannot be undone.`,
      confirmLabel: 'Delete',
      danger: true,
    });
    if (!ok) return;
    try {
      await del(deletePath ? deletePath(row) : `/api/v1/${resource}/${row.id}`);
      setData((prev) => (prev ? prev.filter((r) => r.id !== row.id) : prev));
      toast.success('Deleted');
      onChanged?.();
    } catch (err) {
      toast.error(errorMessage(err));
    }
  };

  const cols: ColumnDef<T>[] = columns || fields.filter((f) => f.type !== 'textarea').slice(0, 6).map((f) => ({ key: f.key, label: f.label }));

  const renderCell = (col: ColumnDef<T>, row: T): React.ReactNode => {
    if (col.render) return col.render(row);
    const raw = (row as Record<string, unknown>)[col.key];
    const f = fields.find((x) => x.key === col.key);
    if (raw === null || raw === undefined || raw === '') return <span className="text-subtle">—</span>;
    if (f?.type === 'checkbox' || typeof raw === 'boolean') return raw ? 'Yes' : 'No';
    if (f?.type === 'select') {
      const opt = f.options?.find((o) => String(o.value) === String(raw));
      return opt ? opt.label : <StatusBadge value={String(raw)} />;
    }
    if (f?.type === 'date') return fmtDate(String(raw));
    if (f?.type === 'datetime') return fmtDateTime(String(raw));
    if (f?.type === 'time') return String(raw).slice(0, 5);
    if (f?.type === 'number' && /amount|price|limit|target|current/i.test(col.key)) return fmtMoney(raw as number);
    if (typeof raw === 'object') return JSON.stringify(raw);
    const text = String(raw);
    return text.length > 90 ? <span title={text}>{text.slice(0, 88)}…</span> : text;
  };

  return (
    <div className="space-y-3">
      <Card bodyClassName="p-0">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-line px-3.5 py-2.5">
          <div className="flex flex-1 flex-wrap items-center gap-2">
            {title && <h2 className="section-title mr-1">{title}</h2>}
            {searchText && (
              <div className="relative min-w-[180px] max-w-xs flex-1">
                <Search size={14} className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-subtle" />
                <input
                  className="input h-8 pl-8 text-xs"
                  placeholder={searchPlaceholder}
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                  aria-label={searchPlaceholder}
                />
              </div>
            )}
          </div>
          <div className="flex items-center gap-2">
            {data && <span className="text-2xs tabular-nums text-subtle">{`${rows.length} ${rows.length === 1 ? 'record' : 'records'}`}</span>}
            {!hideCreate && (
              <button className="btn btn-primary btn-sm" onClick={openCreate}>
                <Plus size={14} /> {createLabelFor ? createLabelFor(createLabel) : createLabel}
              </button>
            )}
          </div>
        </div>

        {loading && !data ? (
          <div className="p-4">
            <Skeleton rows={4} />
          </div>
        ) : error && !data ? (
          <div className="p-4">
            <ErrorBox message={error} onRetry={() => reload()} />
          </div>
        ) : rows.length === 0 ? (
          <Empty
            title={query ? 'No matching records' : emptyTitle}
            message={query ? 'Try a different search term.' : emptyMessage}
            action={
              !hideCreate && !query ? (
                <button className="btn btn-secondary btn-sm" onClick={openCreate}>
                  <Plus size={14} /> {createLabel}
                </button>
              ) : undefined
            }
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="tbl">
              <thead>
                <tr>
                  {cols.map((c) => (
                    <th key={c.key} className={c.className}>
                      {c.label}
                    </th>
                  ))}
                  <th className="w-px text-right">Actions</th>
                </tr>
              </thead>
              <tbody>
                {current.map((row) => (
                  <tr key={row.id}>
                    {cols.map((c) => (
                      <td key={c.key} className={c.className}>
                        {renderCell(c, row)}
                      </td>
                    ))}
                    <td className="whitespace-nowrap text-right">
                      <div className="inline-flex items-center gap-1">
                        {rowActions?.(row, { reload: () => reload(true) })}
                        {!hideEdit && (
                          <button className="icon-btn h-7 w-7" onClick={() => openEdit(row)} title="Edit" aria-label="Edit">
                            <Pencil size={13} />
                          </button>
                        )}
                        {!hideDelete && (
                          <button className="icon-btn h-7 w-7 hover:text-danger" onClick={() => remove(row)} title="Delete" aria-label="Delete">
                            <Trash2 size={13} />
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {rows.length > pageSize && (
          <div className="flex items-center justify-between border-t border-line px-3.5 py-2 text-xs text-muted">
            <span>
              Page {page + 1} of {pageCount}
            </span>
            <div className="flex gap-1.5">
              <button className="btn btn-secondary btn-sm" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
                Previous
              </button>
              <button className="btn btn-secondary btn-sm" disabled={page >= pageCount - 1} onClick={() => setPage((p) => p + 1)}>
                Next
              </button>
            </div>
          </div>
        )}
      </Card>

      <Modal
        open={modalOpen}
        onClose={() => !saving && setModalOpen(false)}
        title={editing ? `Edit ${title || 'record'}` : createLabel}
        size={formSize}
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setModalOpen(false)} disabled={saving}>
              Cancel
            </button>
            <button type="submit" form="rm-form" className="btn btn-primary" disabled={saving}>
              {saving ? 'Saving…' : editing ? 'Save changes' : 'Create'}
            </button>
          </>
        }
      >
        <form id="rm-form" onSubmit={submit} className="grid grid-cols-1 gap-x-4 gap-y-3 sm:grid-cols-2" noValidate>
          {fields.map((f) => {
            const id = `rm-${f.key}`;
            const err = fieldErrors[f.key];
            const val = form[f.key];
            const span = f.full || f.type === 'textarea' || f.type === 'checkbox' ? 'sm:col-span-2' : '';
            return (
              <div key={f.key} className={span}>
                {f.type === 'checkbox' ? (
                  <label className="mt-1 flex cursor-pointer items-center gap-2 text-sm text-ink">
                    <input
                      id={id}
                      type="checkbox"
                      className="h-4 w-4 accent-[#0f5f57]"
                      checked={Boolean(val)}
                      onChange={(e) => setForm({ ...form, [f.key]: e.target.checked })}
                    />
                    {f.label}
                  </label>
                ) : (
                  <>
                    <label htmlFor={id} className="label">
                      {f.label} {f.required && <span className="text-danger">*</span>}
                    </label>
                    {f.type === 'textarea' ? (
                      <textarea
                        id={id}
                        className="input"
                        rows={f.rows || 3}
                        placeholder={f.placeholder}
                        value={String(val ?? '')}
                        onChange={(e) => setForm({ ...form, [f.key]: e.target.value })}
                      />
                    ) : f.type === 'select' ? (
                      <select
                        id={id}
                        className="input"
                        value={String(val ?? '')}
                        onChange={(e) => setForm({ ...form, [f.key]: e.target.value })}
                      >
                        <option value="">{f.required ? 'Select…' : '— None —'}</option>
                        {f.options?.map((o) => (
                          <option key={String(o.value)} value={String(o.value)}>
                            {o.label}
                          </option>
                        ))}
                      </select>
                    ) : (
                      <input
                        id={id}
                        className="input"
                        type={f.type === 'datetime' ? 'datetime-local' : f.type === 'number' ? 'number' : f.type === 'date' ? 'date' : f.type === 'time' ? 'time' : f.type === 'month' ? 'month' : f.type === 'email' ? 'email' : 'text'}
                        step={f.step ?? (f.type === 'number' ? 'any' : undefined)}
                        min={f.min}
                        max={f.max}
                        placeholder={f.placeholder}
                        value={String(val ?? '')}
                        onChange={(e) => setForm({ ...form, [f.key]: e.target.value })}
                      />
                    )}
                  </>
                )}
                {f.help && !err && <p className="mt-1 text-2xs text-muted">{f.help}</p>}
                {err && <p className="mt-1 text-2xs text-danger">{err}</p>}
              </div>
            );
          })}
        </form>
      </Modal>
    </div>
  );
}

export function humanizeOption(values: string[]): FieldOption[] {
  return values.map((v) => ({ value: v, label: humanize(v) }));
}
