'use client';

import React, { useEffect } from 'react';
import { AlertCircle, Inbox, Loader2, RefreshCw, X } from 'lucide-react';

export function PageHeader({ title, subtitle, actions }: { title: string; subtitle?: string; actions?: React.ReactNode }) {
  return (
    <div className="mb-5 flex flex-wrap items-start justify-between gap-3">
      <div className="min-w-0">
        <h1 className="text-xl font-semibold tracking-tight text-ink">{title}</h1>
        {subtitle && <p className="mt-0.5 max-w-3xl text-sm text-muted">{subtitle}</p>}
      </div>
      {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
    </div>
  );
}

export function Card({
  title,
  action,
  children,
  className = '',
  bodyClassName = 'p-4',
}: {
  title?: React.ReactNode;
  action?: React.ReactNode;
  children: React.ReactNode;
  className?: string;
  bodyClassName?: string;
}) {
  return (
    <section className={`card ${className}`}>
      {(title || action) && (
        <div className="card-head">
          <h2 className="section-title min-w-0 truncate">{title}</h2>
          {action && <div className="flex shrink-0 items-center gap-1.5">{action}</div>}
        </div>
      )}
      <div className={bodyClassName}>{children}</div>
    </section>
  );
}

export function Stat({
  label,
  value,
  hint,
  icon,
  tone = 'default',
}: {
  label: string;
  value: React.ReactNode;
  hint?: React.ReactNode;
  icon?: React.ReactNode;
  tone?: 'default' | 'accent' | 'warn' | 'danger';
}) {
  const toneCls =
    tone === 'accent' ? 'text-accent' : tone === 'warn' ? 'text-warn' : tone === 'danger' ? 'text-danger' : 'text-ink';
  return (
    <div className="card p-3.5">
      <div className="flex items-center justify-between gap-2">
        <span className="text-xs font-medium text-muted">{label}</span>
        {icon && <span className="text-subtle">{icon}</span>}
      </div>
      <div className={`mt-1 text-xl font-semibold tabular-nums tracking-tight ${toneCls}`}>{value}</div>
      {hint && <div className="mt-0.5 text-xs text-muted">{hint}</div>}
    </div>
  );
}

const BADGE_TONES: Record<string, string> = {
  // success / done
  DONE: 'bg-ok-soft text-ok',
  COMPLETED: 'bg-ok-soft text-ok',
  SUCCESS: 'bg-ok-soft text-ok',
  ACTIVE: 'bg-accent-soft text-accent-ink',
  PAID: 'bg-ok-soft text-ok',
  SUBMITTED: 'bg-accent-soft text-accent-ink',
  GRADED: 'bg-ok-soft text-ok',
  MASTERED: 'bg-ok-soft text-ok',
  PRESENT: 'bg-ok-soft text-ok',
  EXCELLENT: 'bg-ok-soft text-ok',
  // warning / in-progress
  IN_PROGRESS: 'bg-warn-soft text-warn',
  PENDING: 'bg-warn-soft text-warn',
  PENDING_CONFIRMATION: 'bg-warn-soft text-warn',
  TODO: 'bg-canvas text-muted',
  UPCOMING: 'bg-canvas text-muted',
  MEDIUM: 'bg-warn-soft text-warn',
  PLANNED: 'bg-canvas text-muted',
  PARTIAL: 'bg-warn-soft text-warn',
  ON_HOLD: 'bg-warn-soft text-warn',
  APPLIED: 'bg-accent-soft text-accent-ink',
  INTERVIEWING: 'bg-accent-soft text-accent-ink',
  OFFER: 'bg-ok-soft text-ok',
  READING: 'bg-accent-soft text-accent-ink',
  TO_READ: 'bg-canvas text-muted',
  // danger
  OVERDUE: 'bg-danger-soft text-danger',
  FAILED: 'bg-danger-soft text-danger',
  ERROR: 'bg-danger-soft text-danger',
  MISSED: 'bg-danger-soft text-danger',
  SKIPPED: 'bg-canvas text-muted',
  CANCELLED: 'bg-canvas text-muted',
  HIGH: 'bg-warn-soft text-warn',
  URGENT: 'bg-danger-soft text-danger',
  LOW: 'bg-canvas text-muted',
  NORMAL: 'bg-canvas text-muted',
  REJECTED: 'bg-danger-soft text-danger',
  DROPPED: 'bg-danger-soft text-danger',
  PAUSED: 'bg-warn-soft text-warn',
  EXPIRED: 'bg-danger-soft text-danger',
  // AI provider health
  AVAILABLE: 'bg-ok-soft text-ok',
  CONNECTED: 'bg-ok-soft text-ok',
  COOLDOWN: 'bg-warn-soft text-warn',
  QUOTA_EXHAUSTED: 'bg-danger-soft text-danger',
  KEY_INVALID: 'bg-danger-soft text-danger',
  DISABLED: 'bg-canvas text-muted',
  UNCONFIGURED: 'bg-canvas text-muted',
  NOT_SELECTED: 'bg-canvas text-muted',
  L0: 'bg-canvas text-muted',
  L1: 'bg-accent-soft text-accent-ink',
  L2: 'bg-accent-soft text-accent-ink',
  L3: 'bg-accent-soft text-accent-ink',
  L4: 'bg-danger-soft text-danger',
};

export function humanize(value?: string | null): string {
  if (!value) return '';
  return value
    .replace(/_/g, ' ')
    .toLowerCase()
    .replace(/\b\w/g, (c) => c.toUpperCase());
}

export function StatusBadge({ value, className = '' }: { value?: string | null; className?: string }) {
  if (!value) return null;
  const key = value.toUpperCase();
  return <span className={`badge ${BADGE_TONES[key] || 'bg-canvas text-muted'} ${className}`}>{humanize(value)}</span>;
}

export function Progress({ value, className = '', tone }: { value: number; className?: string; tone?: 'accent' | 'warn' | 'danger' }) {
  const pct = Math.max(0, Math.min(100, Number.isFinite(value) ? value : 0));
  const color = tone === 'danger' ? 'bg-danger' : tone === 'warn' ? 'bg-warn' : 'bg-accent';
  return (
    <div className={`h-1.5 w-full overflow-hidden rounded-full bg-line ${className}`} role="progressbar" aria-valuenow={Math.round(pct)} aria-valuemin={0} aria-valuemax={100}>
      <div className={`h-full rounded-full ${color} transition-[width]`} style={{ width: `${pct}%` }} />
    </div>
  );
}

export function Empty({ title, message, action, icon }: { title: string; message?: string; action?: React.ReactNode; icon?: React.ReactNode }) {
  return (
    <div className="flex flex-col items-center justify-center px-4 py-10 text-center">
      <div className="mb-2.5 flex h-10 w-10 items-center justify-center rounded-md border border-line bg-canvas text-subtle">{icon || <Inbox size={18} />}</div>
      <p className="text-sm font-medium text-ink">{title}</p>
      {message && <p className="mt-1 max-w-md text-sm text-muted">{message}</p>}
      {action && <div className="mt-3">{action}</div>}
    </div>
  );
}

export function ErrorBox({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div className="flex flex-wrap items-center gap-3 rounded-md border border-danger/25 bg-danger-soft px-3.5 py-3 text-sm text-danger">
      <AlertCircle size={16} className="shrink-0" />
      <span className="min-w-0 flex-1 break-words">{message}</span>
      {onRetry && (
        <button className="btn btn-secondary btn-sm" onClick={onRetry}>
          <RefreshCw size={12} /> Retry
        </button>
      )}
    </div>
  );
}

export function Loading({ label = 'Loading…' }: { label?: string }) {
  return (
    <div className="flex items-center justify-center gap-2 py-10 text-sm text-muted">
      <Loader2 size={16} className="animate-spin" /> {label}
    </div>
  );
}

export function Skeleton({ rows = 3 }: { rows?: number }) {
  return (
    <div className="space-y-2.5" aria-label="Loading">
      {Array.from({ length: rows }).map((_, i) => (
        <div key={i} className="h-9 animate-pulse rounded bg-canvas" />
      ))}
    </div>
  );
}

export function Modal({
  open,
  onClose,
  title,
  children,
  footer,
  size = 'md',
}: {
  open: boolean;
  onClose: () => void;
  title: React.ReactNode;
  children: React.ReactNode;
  footer?: React.ReactNode;
  size?: 'sm' | 'md' | 'lg' | 'xl';
}) {
  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    const prev = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => {
      window.removeEventListener('keydown', onKey);
      document.body.style.overflow = prev;
    };
  }, [open, onClose]);

  if (!open) return null;
  const width = size === 'sm' ? 'max-w-sm' : size === 'lg' ? 'max-w-2xl' : size === 'xl' ? 'max-w-4xl' : 'max-w-lg';
  return (
    <div
      className="fixed inset-0 z-[80] flex items-start justify-center overflow-y-auto bg-ink/40 p-4 sm:items-center"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className={`my-auto w-full ${width} rounded-lg border border-line bg-surface shadow-pop`} role="dialog" aria-modal="true">
        <div className="flex items-center justify-between gap-3 border-b border-line px-4 py-3">
          <h2 className="min-w-0 truncate text-sm font-semibold text-ink">{title}</h2>
          <button className="icon-btn h-7 w-7" onClick={onClose} aria-label="Close dialog">
            <X size={15} />
          </button>
        </div>
        <div className="max-h-[70vh] overflow-y-auto px-4 py-4">{children}</div>
        {footer && <div className="flex justify-end gap-2 border-t border-line px-4 py-3">{footer}</div>}
      </div>
    </div>
  );
}

export function Tabs<T extends string>({
  tabs,
  value,
  onChange,
}: {
  tabs: { value: T; label: string; count?: number }[];
  value: T;
  onChange: (v: T) => void;
}) {
  return (
    <div className="flex gap-0.5 overflow-x-auto border-b border-line" role="tablist">
      {tabs.map((tab) => {
        const active = tab.value === value;
        return (
          <button
            key={tab.value}
            role="tab"
            aria-selected={active}
            onClick={() => onChange(tab.value)}
            className={`relative -mb-px whitespace-nowrap px-3 py-2 text-sm font-medium transition-colors ${
              active ? 'border-b-2 border-accent text-accent' : 'border-b-2 border-transparent text-muted hover:text-ink'
            }`}
          >
            {tab.label}
            {tab.count !== undefined && <span className="ml-1.5 text-2xs text-subtle">{tab.count}</span>}
          </button>
        );
      })}
    </div>
  );
}

export function Switch({
  checked,
  onChange,
  label,
  disabled,
}: {
  checked: boolean;
  onChange: (v: boolean) => void;
  label?: React.ReactNode;
  disabled?: boolean;
}) {
  return (
    <label className={`inline-flex items-center gap-2 ${disabled ? 'opacity-60' : 'cursor-pointer'}`}>
      <button
        type="button"
        role="switch"
        aria-checked={checked}
        disabled={disabled}
        onClick={() => onChange(!checked)}
        className={`relative h-5 w-9 shrink-0 rounded-full border transition-colors ${checked ? 'border-accent bg-accent' : 'border-line-strong bg-line'}`}
      >
        <span className={`absolute top-0.5 h-3.5 w-3.5 rounded-full bg-white shadow-sm transition-all ${checked ? 'left-[18px]' : 'left-0.5'}`} />
      </button>
      {label && <span className="text-sm text-ink">{label}</span>}
    </label>
  );
}

export function BarChart({
  data,
  height = 120,
  format,
  tone = 'accent',
}: {
  data: { label: string; value: number }[];
  height?: number;
  format?: (v: number) => string;
  tone?: 'accent' | 'muted';
}) {
  const max = Math.max(1, ...data.map((d) => d.value));
  return (
    <div>
      <div className="flex items-end gap-1.5" style={{ height }}>
        {data.map((d, i) => (
          <div key={i} className="group flex h-full min-w-0 flex-1 flex-col items-center justify-end gap-1" title={`${d.label}: ${format ? format(d.value) : d.value}`}>
            <span className="text-[10px] tabular-nums text-subtle opacity-0 transition-opacity group-hover:opacity-100">{format ? format(d.value) : d.value}</span>
            <div
              className={`w-full max-w-[34px] rounded-t ${tone === 'accent' ? 'bg-accent/80 group-hover:bg-accent' : 'bg-line-strong group-hover:bg-muted'}`}
              style={{ height: `${Math.max(d.value > 0 ? 4 : 1, (d.value / max) * (height - 26))}px` }}
            />
          </div>
        ))}
      </div>
      <div className="mt-1.5 flex gap-1.5">
        {data.map((d, i) => (
          <div key={i} className="min-w-0 flex-1 truncate text-center text-[10px] text-muted">
            {d.label}
          </div>
        ))}
      </div>
    </div>
  );
}

function escapeHtml(s: string): string {
  return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
}

function inlineMd(s: string): string {
  let out = escapeHtml(s);
  out = out.replace(/`([^`]+)`/g, '<code>$1</code>');
  out = out.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>');
  out = out.replace(/(^|[\s(])\*([^*\n]+)\*/g, '$1<em>$2</em>');
  out = out.replace(/_([^_\n]+)_/g, '<em>$1</em>');
  out = out.replace(/\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/g, '<a href="$2" target="_blank" rel="noopener noreferrer">$1</a>');
  return out;
}

/** Minimal safe markdown renderer: escapes all HTML first, then applies a small supported subset. */
export function Markdown({ text, className = '' }: { text: string; className?: string }) {
  const lines = (text || '').replace(/\r\n/g, '\n').split('\n');
  const html: string[] = [];
  let inCode = false;
  let code: string[] = [];
  let listType: 'ul' | 'ol' | null = null;
  const closeList = () => {
    if (listType) {
      html.push(`</${listType}>`);
      listType = null;
    }
  };
  for (const raw of lines) {
    if (raw.trim().startsWith('```')) {
      closeList();
      if (inCode) {
        html.push(`<pre><code>${escapeHtml(code.join('\n'))}</code></pre>`);
        code = [];
        inCode = false;
      } else {
        inCode = true;
      }
      continue;
    }
    if (inCode) {
      code.push(raw);
      continue;
    }
    const line = raw;
    const h = line.match(/^(#{1,3})\s+(.*)$/);
    if (h) {
      closeList();
      const lvl = h[1].length;
      html.push(`<h${lvl}>${inlineMd(h[2])}</h${lvl}>`);
      continue;
    }
    if (/^\s*([-*])\s+/.test(line)) {
      if (listType !== 'ul') {
        closeList();
        html.push('<ul>');
        listType = 'ul';
      }
      html.push(`<li>${inlineMd(line.replace(/^\s*[-*]\s+/, ''))}</li>`);
      continue;
    }
    const ol = line.match(/^\s*(\d+)[.)]\s+(.*)$/);
    if (ol) {
      if (listType !== 'ol') {
        closeList();
        html.push('<ol>');
        listType = 'ol';
      }
      html.push(`<li>${inlineMd(ol[2])}</li>`);
      continue;
    }
    closeList();
    if (/^\s*---+\s*$/.test(line)) {
      html.push('<hr/>');
      continue;
    }
    if (line.startsWith('> ')) {
      html.push(`<blockquote>${inlineMd(line.slice(2))}</blockquote>`);
      continue;
    }
    if (line.trim() === '') {
      continue;
    }
    html.push(`<p>${inlineMd(line)}</p>`);
  }
  if (inCode) html.push(`<pre><code>${escapeHtml(code.join('\n'))}</code></pre>`);
  closeList();
  return <div className={`md ${className}`} dangerouslySetInnerHTML={{ __html: html.join('') }} />;
}
