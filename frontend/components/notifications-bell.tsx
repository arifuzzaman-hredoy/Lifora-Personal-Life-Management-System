'use client';

import React, { useCallback, useEffect, useRef, useState } from 'react';
import { useRouter } from 'next/navigation';
import { Bell, CheckCheck, ExternalLink } from 'lucide-react';
import { api, errorMessage, patch, post } from '@/lib/api';
import { relativeTime } from '@/lib/format';
import { useToast } from '@/lib/toast';
import { StatusBadge } from './ui';

type NotificationItem = {
  id: number;
  title: string;
  message: string;
  priority: string;
  type: string;
  actionUrl?: string | null;
  read: boolean;
  createdAt?: string;
  deliveredAt?: string | null;
};

export function NotificationsBell() {
  const router = useRouter();
  const toast = useToast();
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState<NotificationItem[]>([]);
  const [unread, setUnread] = useState(0);
  const [loading, setLoading] = useState(false);
  const wrapRef = useRef<HTMLDivElement>(null);

  const load = useCallback(async (silent = false) => {
    if (!silent) setLoading(true);
    try {
      const res = await api<{ items: NotificationItem[]; unreadCount: number }>('/api/v1/notifications');
      setItems((res.items || []).slice(0, 8));
      setUnread(res.unreadCount || 0);
    } catch {
      /* silent poll failure */
    } finally {
      if (!silent) setLoading(false);
    }
  }, []);

  useEffect(() => {
    load(true);
    const t = setInterval(() => load(true), 60000);
    const onChange = () => load(true);
    window.addEventListener('lifora:notifications-changed', onChange);
    return () => {
      clearInterval(t);
      window.removeEventListener('lifora:notifications-changed', onChange);
    };
  }, [load]);

  useEffect(() => {
    if (!open) return;
    load();
    const onDoc = (e: MouseEvent) => {
      if (wrapRef.current && !wrapRef.current.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener('mousedown', onDoc);
    return () => document.removeEventListener('mousedown', onDoc);
  }, [open, load]);

  const openItem = async (n: NotificationItem) => {
    try {
      if (!n.read) {
        await patch(`/api/v1/notifications/${n.id}/read`, { read: true });
        setItems((prev) => prev.map((x) => (x.id === n.id ? { ...x, read: true } : x)));
        setUnread((u) => Math.max(0, u - 1));
      }
    } catch (e) {
      toast.error(errorMessage(e));
    }
    setOpen(false);
    if (n.actionUrl) router.push(n.actionUrl);
    else router.push('/notifications');
  };

  const markAll = async () => {
    try {
      await post('/api/v1/notifications/read-all');
      setItems((prev) => prev.map((x) => ({ ...x, read: true })));
      setUnread(0);
      toast.success('All notifications marked as read');
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  return (
    <div className="relative" ref={wrapRef}>
      <button
        className="icon-btn relative"
        onClick={() => setOpen((o) => !o)}
        aria-label={`Notifications${unread ? `, ${unread} unread` : ''}`}
        aria-expanded={open}
      >
        <Bell size={17} />
        {unread > 0 && (
          <span className="absolute -right-0.5 -top-0.5 flex h-4 min-w-[16px] items-center justify-center rounded-full bg-accent px-1 text-[10px] font-semibold leading-none text-white">
            {unread > 99 ? '99+' : unread}
          </span>
        )}
      </button>
      {open && (
        <div className="absolute right-0 top-10 z-50 w-[min(92vw,370px)] overflow-hidden rounded-lg border border-line bg-surface shadow-pop">
          <div className="flex items-center justify-between border-b border-line px-3.5 py-2.5">
            <span className="text-sm font-semibold text-ink">Notifications</span>
            <button className="inline-flex items-center gap-1 text-xs text-accent hover:underline disabled:opacity-50" onClick={markAll} disabled={unread === 0}>
              <CheckCheck size={13} /> Mark all read
            </button>
          </div>
          <div className="max-h-[360px] overflow-y-auto">
            {loading && items.length === 0 && <p className="px-3.5 py-5 text-center text-sm text-muted">Loading…</p>}
            {!loading && items.length === 0 && <p className="px-3.5 py-6 text-center text-sm text-muted">No notifications yet</p>}
            {items.map((n) => (
              <button
                key={n.id}
                onClick={() => openItem(n)}
                className={`flex w-full items-start gap-2.5 border-b border-line/70 px-3.5 py-2.5 text-left last:border-b-0 hover:bg-canvas ${n.read ? '' : 'bg-accent-soft/40'}`}
              >
                <span className={`mt-1.5 h-1.5 w-1.5 shrink-0 rounded-full ${n.read ? 'bg-line-strong' : 'bg-accent'}`} />
                <span className="min-w-0 flex-1">
                  <span className="flex items-center justify-between gap-2">
                    <span className={`truncate text-sm ${n.read ? 'text-muted' : 'font-medium text-ink'}`}>{n.title}</span>
                    {(n.priority === 'HIGH' || n.priority === 'URGENT') && <StatusBadge value={n.priority} />}
                  </span>
                  <span className="mt-0.5 line-clamp-2 block text-xs text-muted">{n.message}</span>
                  <span className="mt-1 block text-2xs text-subtle">{relativeTime(n.createdAt)}</span>
                </span>
              </button>
            ))}
          </div>
          <button
            className="flex w-full items-center justify-center gap-1.5 border-t border-line px-3 py-2.5 text-xs font-medium text-accent hover:bg-canvas"
            onClick={() => {
              setOpen(false);
              router.push('/notifications');
            }}
          >
            Open Notification Center <ExternalLink size={12} />
          </button>
        </div>
      )}
    </div>
  );
}
