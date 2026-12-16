'use client';

import React, { useEffect, useRef, useState } from 'react';
import { useRouter } from 'next/navigation';
import { Loader2, Search, X } from 'lucide-react';
import { api, errorMessage } from '@/lib/api';
import { useDebounced } from '@/lib/hooks';

type Item = { id: number; title: string; subtitle?: string | null; url: string; meta?: string | null };
type Group = { type: string; label: string; items: Item[] };
type SearchResponse = { query: string; groups: Group[]; total: number; hint?: string };

export function SearchDialog({ open, onClose }: { open: boolean; onClose: () => void }) {
  const router = useRouter();
  const [q, setQ] = useState('');
  const debounced = useDebounced(q, 220);
  const [res, setRes] = useState<SearchResponse | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (open) {
      setQ('');
      setRes(null);
      setError(null);
      setTimeout(() => inputRef.current?.focus(), 30);
    }
  }, [open]);

  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, onClose]);

  useEffect(() => {
    if (!open) return;
    const term = debounced.trim();
    if (term.length < 2) {
      setRes(null);
      setLoading(false);
      return;
    }
    let cancelled = false;
    setLoading(true);
    api<SearchResponse>(`/api/v1/search?q=${encodeURIComponent(term)}`)
      .then((r) => {
        if (!cancelled) {
          setRes(r);
          setError(null);
        }
      })
      .catch((e) => {
        if (!cancelled) setError(errorMessage(e));
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [debounced, open]);

  if (!open) return null;

  const go = (url: string) => {
    onClose();
    router.push(url);
  };

  return (
    <div className="fixed inset-0 z-[90] flex items-start justify-center bg-ink/40 p-4 pt-[10vh]" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className="w-full max-w-xl overflow-hidden rounded-lg border border-line bg-surface shadow-pop" role="dialog" aria-modal="true" aria-label="Global search">
        <div className="flex items-center gap-2 border-b border-line px-3.5 py-2.5">
          <Search size={16} className="shrink-0 text-subtle" />
          <input
            ref={inputRef}
            className="flex-1 bg-transparent text-sm text-ink outline-none placeholder:text-subtle"
            placeholder="Search tasks, habits, goals, subjects, notes, events…"
            value={q}
            onChange={(e) => setQ(e.target.value)}
            aria-label="Search query"
          />
          {loading && <Loader2 size={15} className="animate-spin text-subtle" />}
          <button className="icon-btn h-7 w-7" onClick={onClose} aria-label="Close search">
            <X size={15} />
          </button>
        </div>
        <div className="max-h-[60vh] overflow-y-auto p-2">
          {error && <p className="px-2 py-3 text-sm text-danger">{error}</p>}
          {!error && q.trim().length < 2 && <p className="px-2 py-6 text-center text-sm text-muted">Type at least 2 characters to search across every LIFORA module.</p>}
          {!error && q.trim().length >= 2 && !loading && res && res.total === 0 && (
            <p className="px-2 py-6 text-center text-sm text-muted">No results for “{q.trim()}”.</p>
          )}
          {res?.groups?.map((g) => (
            <div key={g.type} className="mb-1.5">
              <div className="px-2 py-1 text-2xs font-semibold uppercase tracking-wide text-subtle">{g.label}</div>
              {g.items.map((item) => (
                <button
                  key={`${g.type}-${item.id}`}
                  onClick={() => go(item.url)}
                  className="flex w-full items-start justify-between gap-3 rounded px-2 py-2 text-left hover:bg-canvas"
                >
                  <span className="min-w-0">
                    <span className="block truncate text-sm font-medium text-ink">{item.title}</span>
                    {item.subtitle && <span className="block truncate text-xs text-muted">{item.subtitle}</span>}
                  </span>
                  {item.meta && <span className="shrink-0 whitespace-nowrap pt-0.5 text-2xs text-subtle">{item.meta}</span>}
                </button>
              ))}
            </div>
          ))}
        </div>
        <div className="flex items-center justify-between border-t border-line bg-canvas/50 px-3.5 py-2 text-2xs text-subtle">
          <span>Real-time search across your LIFORA data</span>
          <span>Esc to close</span>
        </div>
      </div>
    </div>
  );
}
