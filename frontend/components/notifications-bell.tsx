'use client';

import React, { useCallback, useEffect, useRef, useState } from 'react';
import { useRouter } from 'next/navigation';
import {
  Bell,
  BellRing,
  Bot,
  CalendarClock,
  CheckCheck,
  CheckSquare,
  ExternalLink,
  GraduationCap,
  HeartPulse,
  ListChecks,
  Wallet,
  Workflow,
  Volume2,
  VolumeX,
  type LucideIcon,
} from 'lucide-react';
import { api, errorMessage, patch, post } from '@/lib/api';
import { relativeTime } from '@/lib/format';
import { getSoundSettings, onSoundSettingsChange, playNotificationSound, setSoundSettings } from '@/lib/notification-sound';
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

const TYPE_META: Record<string, { icon: LucideIcon; tone: string; label: string }> = {
  TASK: { icon: CheckSquare, tone: 'bg-accent-soft text-accent', label: 'Task' },
  HABIT: { icon: ListChecks, tone: 'bg-accent-soft text-accent', label: 'Habit' },
  ROUTINE: { icon: CalendarClock, tone: 'bg-accent-soft text-accent', label: 'Routine' },
  EXAM: { icon: GraduationCap, tone: 'bg-accent-soft text-accent', label: 'Academics' },
  ACADEMIC: { icon: GraduationCap, tone: 'bg-accent-soft text-accent', label: 'Academics' },
  FINANCE: { icon: Wallet, tone: 'bg-accent-soft text-accent', label: 'Finance' },
  HEALTH: { icon: HeartPulse, tone: 'bg-accent-soft text-accent', label: 'Health' },
  AUTOMATION: { icon: Workflow, tone: 'bg-accent-soft text-accent', label: 'Automation' },
  AI: { icon: Bot, tone: 'bg-accent-soft text-accent', label: 'Assistant' },
  REMINDER: { icon: BellRing, tone: 'bg-accent-soft text-accent', label: 'Reminder' },
  SYSTEM: { icon: Bell, tone: 'bg-canvas text-muted', label: 'System' },
};

function metaFor(type?: string) {
  return TYPE_META[(type || '').toUpperCase()] || TYPE_META.REMINDER;
}

export function NotificationTypeIcon({ type, size = 15 }: { type?: string; size?: number }) {
  const meta = metaFor(type);
  const Icon = meta.icon;
  return (
    <span className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-md ${meta.tone}`} aria-hidden="true">
      <Icon size={size} />
    </span>
  );
}

export function notificationTypeLabel(type?: string) {
  return metaFor(type).label;
}

export function NotificationSoundToggle({ className = '' }: { className?: string }) {
  const [enabled, setEnabled] = useState(true);
  const [volume, setVolume] = useState(0.4);

  useEffect(() => {
    const sync = () => {
      const s = getSoundSettings();
      setEnabled(s.enabled);
      setVolume(s.volume);
    };
    sync();
    return onSoundSettingsChange((s) => {
      setEnabled(s.enabled);
      setVolume(s.volume);
    });
  }, []);

  const toggle = () => {
    setSoundSettings({ enabled: !enabled });
    if (!enabled) playNotificationSound();
  };

  return (
    <button
      type="button"
      onClick={toggle}
      className={`icon-btn ${className}`}
      aria-label={enabled ? `Mute notification sound (volume ${Math.round(volume * 100)}%)` : 'Enable notification sound'}
      title={enabled ? 'Notification sound on' : 'Notification sound off'}
    >
      {enabled ? <Volume2 size={15} /> : <VolumeX size={15} />}
    </button>
  );
}

export function NotificationsBell() {
  const router = useRouter();
  const toast = useToast();
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState<NotificationItem[]>([]);
  const [unread, setUnread] = useState(0);
  const [loading, setLoading] = useState(false);
  const wrapRef = useRef<HTMLDivElement>(null);
  const prevUnread = useRef<number | null>(null);

  const load = useCallback(async (silent = false) => {
    if (!silent) setLoading(true);
    try {
      const res = await api<{ items: NotificationItem[]; unreadCount: number }>('/api/v1/notifications');
      setItems((res.items || []).slice(0, 10));
      const count = res.unreadCount || 0;
      if (prevUnread.current !== null && count > prevUnread.current) playNotificationSound();
      prevUnread.current = count;
      setUnread(count);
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
        <div className="absolute right-0 top-10 z-50 w-[min(94vw,420px)] overflow-hidden rounded-lg border border-line bg-surface shadow-pop">
          <div className="flex items-center justify-between gap-2 border-b border-line px-4 py-3">
            <span className="flex items-center gap-2 text-[15px] font-semibold text-ink">
              Notifications
              {unread > 0 && (
                <span className="rounded-full bg-accent-soft px-2 py-0.5 text-[11px] font-semibold text-accent-ink">{unread} new</span>
              )}
            </span>
            <span className="flex items-center gap-1">
              <NotificationSoundToggle />
              <button
                className="inline-flex items-center gap-1 rounded px-1.5 py-1 text-xs font-medium text-accent hover:bg-canvas disabled:opacity-50"
                onClick={markAll}
                disabled={unread === 0}
              >
                <CheckCheck size={13} /> Mark all read
              </button>
            </span>
          </div>
          <div className="max-h-[440px] overflow-y-auto">
            {loading && items.length === 0 && <p className="px-4 py-8 text-center text-sm text-muted">Loading notifications…</p>}
            {!loading && items.length === 0 && (
              <div className="flex flex-col items-center gap-1 px-4 py-10 text-center">
                <Bell size={20} className="text-subtle" />
                <p className="text-sm font-medium text-ink">No notifications yet</p>
                <p className="text-xs text-muted">Reminders and automation alerts will appear here.</p>
              </div>
            )}
            {items.map((n) => (
              <button
                key={n.id}
                onClick={() => openItem(n)}
                className={`flex w-full items-start gap-3 border-b border-line/70 px-4 py-3 text-left transition-colors last:border-b-0 hover:bg-canvas ${
                  n.read ? '' : 'bg-accent-soft/30'
                }`}
              >
                <NotificationTypeIcon type={n.type} />
                <span className="min-w-0 flex-1">
                  <span className="flex items-start justify-between gap-2">
                    <span className={`truncate text-[13.5px] leading-5 ${n.read ? 'text-muted' : 'font-semibold text-ink'}`}>{n.title}</span>
                    {(n.priority === 'HIGH' || n.priority === 'URGENT') && <StatusBadge value={n.priority} />}
                  </span>
                  <span className="mt-0.5 line-clamp-2 block text-[13px] leading-5 text-muted">{n.message}</span>
                  <span className="mt-1.5 flex items-center gap-2 text-2xs text-subtle">
                    <span>{relativeTime(n.createdAt)}</span>
                    <span aria-hidden="true">·</span>
                    <span>{notificationTypeLabel(n.type)}</span>
                  </span>
                </span>
                {!n.read && <span className="mt-2 h-2 w-2 shrink-0 rounded-full bg-accent" aria-label="Unread" />}
              </button>
            ))}
          </div>
          <button
            className="flex w-full items-center justify-center gap-1.5 border-t border-line px-3 py-3 text-xs font-medium text-accent hover:bg-canvas"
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
