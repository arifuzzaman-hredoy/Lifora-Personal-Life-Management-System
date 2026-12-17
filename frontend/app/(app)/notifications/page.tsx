'use client';

import React, { useCallback, useEffect, useMemo, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import {
  Bell,
  BellRing,
  Check,
  CheckCheck,
  Clock,
  ExternalLink,
  Globe,
  Mail,
  MessageCircle,
  Monitor,
  Search,
  Send,
  Smartphone,
  Trash2,
  Volume2,
  VolumeX,
} from 'lucide-react';
import { del, errorMessage, get, patch, post } from '@/lib/api';
import { useToast } from '@/lib/toast';
import { useConfirm } from '@/lib/confirm';
import { fmtDateTime, relativeTime } from '@/lib/format';
import { Card, Empty, ErrorBox, Modal, PageHeader, Skeleton, StatusBadge, Tabs } from '@/components/ui';
import { NotificationSoundToggle, NotificationTypeIcon, notificationTypeLabel } from '@/components/notifications-bell';

type AnyRec = Record<string, any>;
type TabKey = 'inbox' | 'channels';

type NotificationItem = {
  id: number;
  title: string;
  message: string;
  type?: string;
  priority?: string;
  actionUrl?: string | null;
  read: boolean;
  readAt?: string | null;
  scheduledAt?: string | null;
  deliveredAt?: string | null;
  snoozedUntil?: string | null;
  source?: string;
  createdAt?: string;
  webPushSentAt?: string | null;
  desktopDeliveredAt?: string | null;
  telegramSentAt?: string | null;
  emailSentAt?: string | null;
};

function urlBase64ToUint8Array(base64String: string): Uint8Array {
  const padding = '='.repeat((4 - (base64String.length % 4)) % 4);
  const base64 = (base64String + padding).replace(/-/g, '+').replace(/_/g, '/');
  const rawData = window.atob(base64);
  const output = new Uint8Array(rawData.length);
  for (let i = 0; i < rawData.length; i += 1) output[i] = rawData.charCodeAt(i);
  return output;
}

function bufToBase64Url(buf: ArrayBuffer | null): string {
  if (!buf) return '';
  const bytes = new Uint8Array(buf);
  let binary = '';
  for (let i = 0; i < bytes.length; i += 1) binary += String.fromCharCode(bytes[i]);
  return window.btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

export default function NotificationsPage() {
  const [tab, setTab] = useState<TabKey>('inbox');
  const toast = useToast();
  const confirm = useConfirm();
  const router = useRouter();
  const [items, setItems] = useState<NotificationItem[] | null>(null);
  const [unreadCount, setUnreadCount] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [filter, setFilter] = useState<'all' | 'unread'>('all');
  const [priorityFilter, setPriorityFilter] = useState('all');
  const [query, setQuery] = useState('');
  const [busyId, setBusyId] = useState<number | null>(null);
  const [snoozeTarget, setSnoozeTarget] = useState<NotificationItem | null>(null);
  const [customUntil, setCustomUntil] = useState('');
  const [snoozing, setSnoozing] = useState(false);
  const [testing, setTesting] = useState(false);
  const [channels, setChannels] = useState<AnyRec | null>(null);
  const [channelsError, setChannelsError] = useState<string | null>(null);
  const [pushKey, setPushKey] = useState<{ enabled: boolean; publicKey?: string | null } | null>(null);
  const [pushBusy, setPushBusy] = useState(false);
  const [subscribed, setSubscribed] = useState(false);

  const announce = () => window.dispatchEvent(new CustomEvent('lifora:notifications-changed'));

  const load = useCallback(async (silent = false) => {
    if (!silent) setLoading(true);
    try {
      const res = await get<{ items: NotificationItem[]; unreadCount: number }>('/api/v1/notifications?unreadOnly=false');
      setItems(res.items || []);
      setUnreadCount(res.unreadCount || 0);
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setLoading(false);
    }
  }, []);

  const loadChannels = useCallback(async () => {
    setChannelsError(null);
    try {
      const [status, key] = await Promise.all([
        get<AnyRec>('/api/v1/notifications/channels/status'),
        get<{ enabled: boolean; publicKey?: string | null }>('/api/v1/notifications/push/public-key'),
      ]);
      setChannels(status);
      setPushKey(key);
      if (typeof navigator !== 'undefined' && 'serviceWorker' in navigator) {
        try {
          const reg = await navigator.serviceWorker.getRegistration();
          const sub = await reg?.pushManager.getSubscription();
          setSubscribed(Boolean(sub));
        } catch {
          /* ignore */
        }
      }
    } catch (e) {
      setChannelsError(errorMessage(e));
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    if (tab === 'channels') loadChannels();
  }, [tab, loadChannels]);

  useEffect(() => {
    const onChange = () => load(true);
    window.addEventListener('lifora:notifications-changed', onChange);
    return () => window.removeEventListener('lifora:notifications-changed', onChange);
  }, [load]);

  useEffect(() => {
    if (typeof navigator === 'undefined' || !('serviceWorker' in navigator)) return;
    const onPush = (event: MessageEvent) => {
      if (event.data?.type !== 'lifora:push-received') return;
      window.dispatchEvent(new CustomEvent('lifora:push-received', { detail: event.data.payload }));
      load(true);
      announce();
    };
    navigator.serviceWorker.addEventListener('message', onPush);
    return () => navigator.serviceWorker.removeEventListener('message', onPush);
  }, [load]);

  const setRead = async (n: NotificationItem, read: boolean) => {
    setBusyId(n.id);
    try {
      await patch(`/api/v1/notifications/${n.id}/read`, { read });
      setItems((prev) => (prev ? prev.map((x) => (x.id === n.id ? { ...x, read } : x)) : prev));
      setUnreadCount((c) => Math.max(0, c + (read ? -1 : 1)));
      announce();
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusyId(null);
    }
  };

  const markAllRead = async () => {
    try {
      await post('/api/v1/notifications/read-all', {});
      toast.success('All notifications marked as read');
      await load(true);
      announce();
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  const remove = async (n: NotificationItem) => {
    const ok = await confirm({
      title: 'Delete notification?',
      message: `“${n.title}” will be permanently removed from your notification center.`,
      confirmLabel: 'Delete',
      danger: true,
    });
    if (!ok) return;
    setBusyId(n.id);
    try {
      await del(`/api/v1/notifications/${n.id}`);
      setItems((prev) => (prev ? prev.filter((x) => x.id !== n.id) : prev));
      if (!n.read) setUnreadCount((c) => Math.max(0, c - 1));
      toast.success('Notification deleted');
      announce();
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusyId(null);
    }
  };

  const snooze = async (payload: { minutes?: number; until?: string }) => {
    if (!snoozeTarget) return;
    setSnoozing(true);
    try {
      await post(`/api/v1/notifications/${snoozeTarget.id}/snooze`, payload);
      toast.success('Notification snoozed');
      setSnoozeTarget(null);
      setCustomUntil('');
      await load(true);
      announce();
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setSnoozing(false);
    }
  };

  const sendTest = async () => {
    setTesting(true);
    try {
      await post('/api/v1/notifications/test', {});
      toast.success('Test notification sent');
      await load(true);
      announce();
      setFilter('all');
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setTesting(false);
    }
  };

  const openNotification = async (n: NotificationItem) => {
    if (!n.read) await setRead(n, true);
    if (n.actionUrl) router.push(n.actionUrl);
  };

  const enablePush = async () => {
    if (!pushKey?.enabled || !pushKey.publicKey) {
      toast.error('Web Push is not configured on the server (VAPID keys missing).');
      return;
    }
    if (typeof window === 'undefined' || !('serviceWorker' in navigator) || !('PushManager' in window)) {
      toast.error('This browser does not support Web Push notifications.');
      return;
    }
    setPushBusy(true);
    try {
      const permission = await Notification.requestPermission();
      if (permission !== 'granted') {
        toast.error('Notification permission was not granted by the browser.');
        return;
      }
      const reg = await navigator.serviceWorker.register('/sw.js');
      await navigator.serviceWorker.ready;
      const existing = await reg.pushManager.getSubscription();
      const sub =
        existing ||
        (await reg.pushManager.subscribe({
          userVisibleOnly: true,
          applicationServerKey: urlBase64ToUint8Array(pushKey.publicKey) as unknown as BufferSource,
        }));
      const p256dh = sub.toJSON().keys?.p256dh || bufToBase64Url(sub.getKey('p256dh'));
      const auth = sub.toJSON().keys?.auth || bufToBase64Url(sub.getKey('auth'));
      await post('/api/v1/notifications/push/subscribe', {
        endpoint: sub.endpoint,
        p256dh,
        auth,
        userAgent: navigator.userAgent.slice(0, 280),
      });
      window.localStorage.setItem('lifora_push_endpoint', sub.endpoint);
      setSubscribed(true);
      toast.success('Web Push enabled for this browser');
      loadChannels();
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setPushBusy(false);
    }
  };

  const disablePush = async () => {
    if (!('serviceWorker' in navigator)) return;
    setPushBusy(true);
    try {
      const reg = await navigator.serviceWorker.getRegistration();
      const sub = await reg?.pushManager.getSubscription();
      if (sub) {
        try {
          await post('/api/v1/notifications/push/unsubscribe', { endpoint: sub.endpoint });
        } catch {
          /* still unsubscribe locally */
        }
        await sub.unsubscribe();
      }
      window.localStorage.removeItem('lifora_push_endpoint');
      setSubscribed(false);
      toast.success('Web Push disabled for this browser');
      loadChannels();
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setPushBusy(false);
    }
  };

  const priorities = useMemo(() => {
    const set = new Set<string>();
    (items || []).forEach((n) => n.priority && set.add(n.priority));
    return Array.from(set).sort();
  }, [items]);

  const filtered = useMemo(() => {
    let list = items || [];
    if (filter === 'unread') list = list.filter((n) => !n.read);
    if (priorityFilter !== 'all') list = list.filter((n) => (n.priority || 'NORMAL') === priorityFilter);
    if (query.trim()) {
      const q = query.trim().toLowerCase();
      list = list.filter((n) => `${n.title} ${n.message} ${n.type || ''} ${n.source || ''}`.toLowerCase().includes(q));
    }
    return list;
  }, [items, filter, priorityFilter, query]);

  return (
    <div className="space-y-4">
      <PageHeader
        title="Notification Center"
        subtitle="Every reminder, alert and automation message in one place — with read/unread state, priority, snoozing and delivery across in-app, Web Push and the Windows desktop app."
        actions={
          <>
            <button className="btn btn-secondary" onClick={sendTest} disabled={testing}>
              <Send size={14} /> {testing ? 'Sending…' : 'Send test'}
            </button>
            <button className="btn btn-primary" onClick={markAllRead} disabled={unreadCount === 0}>
              <CheckCheck size={15} /> Mark all read
            </button>
          </>
        }
      />

      <Tabs<TabKey>
        value={tab}
        onChange={setTab}
        tabs={[
          { value: 'inbox', label: 'Inbox', count: unreadCount || undefined },
          { value: 'channels', label: 'Channels & delivery' },
        ]}
      />

      {tab === 'inbox' && (
        <Card bodyClassName="p-0">
          <div className="flex flex-wrap items-center gap-2 border-b border-line px-3.5 py-2.5">
            <div className="flex gap-1">
              {(
                [
                  ['all', 'All'],
                  ['unread', `Unread${unreadCount ? ` (${unreadCount})` : ''}`],
                ] as ['all' | 'unread', string][]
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
              <NotificationSoundToggle />
              <select className="input h-8 w-[130px] text-xs" value={priorityFilter} onChange={(e) => setPriorityFilter(e.target.value)} aria-label="Filter by priority">
                <option value="all">All priorities</option>
                {priorities.map((p) => (
                  <option key={p} value={p}>{p.charAt(0) + p.slice(1).toLowerCase()}</option>
                ))}
              </select>
              <div className="relative w-[200px]">
                <Search size={14} className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-subtle" />
                <input className="input h-8 pl-8 text-xs" placeholder="Search notifications…" value={query} onChange={(e) => setQuery(e.target.value)} aria-label="Search notifications" />
              </div>
            </div>
          </div>

          {loading && !items ? (
            <div className="p-4"><Skeleton rows={6} /></div>
          ) : error && !items ? (
            <div className="p-4"><ErrorBox message={error} onRetry={() => load()} /></div>
          ) : filtered.length === 0 ? (
            <Empty
              title={query || filter === 'unread' || priorityFilter !== 'all' ? 'No notifications match these filters' : 'No notifications yet'}
              message={
                query || filter === 'unread' || priorityFilter !== 'all'
                  ? 'Try adjusting the filters or search term.'
                  : 'Reminders, automation results and test messages will appear here. You can also send yourself a test notification.'
              }
              icon={<Bell size={18} />}
              action={
                !query && filter === 'all' && priorityFilter === 'all' ? (
                  <button className="btn btn-secondary btn-sm" onClick={sendTest} disabled={testing}>
                    <Send size={13} /> Send test notification
                  </button>
                ) : undefined
              }
            />
          ) : (
            <ul className="divide-y divide-line">
              {filtered.map((n) => {
                const priority = n.priority || 'NORMAL';
                const overdueSnooze = n.snoozedUntil && new Date(n.snoozedUntil).getTime() > Date.now();
                return (
                  <li key={n.id} className={`group flex gap-3.5 px-5 py-4 transition-colors ${n.read ? '' : 'bg-accent-soft/25'}`}>
                    <NotificationTypeIcon type={n.type} size={16} />
                    <button
                      onClick={() => setRead(n, !n.read)}
                      disabled={busyId === n.id}
                      className={`mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center rounded-full border ${
                        n.read ? 'border-line text-transparent hover:border-line-strong' : 'border-accent bg-accent text-white'
                      }`}
                      title={n.read ? 'Mark as unread' : 'Mark as read'}
                      aria-label={n.read ? `Mark ${n.title} as unread` : `Mark ${n.title} as read`}
                      aria-pressed={n.read}
                    >
                      <Check size={12} />
                    </button>
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <span className={`text-[15px] leading-6 ${n.read ? 'text-muted' : 'font-semibold text-ink'}`}>{n.title}</span>
                        {priority !== 'NORMAL' && <StatusBadge value={priority} />}
                        {n.type && n.type !== 'REMINDER' && <span className="badge bg-canvas text-muted">{notificationTypeLabel(n.type)}</span>}
                        {overdueSnooze && (
                          <span className="badge bg-canvas text-muted">
                            <Clock size={10} className="mr-1" /> snoozed until {fmtDateTime(n.snoozedUntil)}
                          </span>
                        )}
                      </div>
                      <p className={`mt-1 whitespace-pre-wrap text-sm leading-6 ${n.read ? 'text-muted' : 'text-ink'}`}>{n.message}</p>
                      <div className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-subtle">
                        <span title={n.createdAt ? fmtDateTime(n.createdAt) : ''}>{relativeTime(n.createdAt)}</span>
                        {n.source && n.source !== 'SYSTEM' && <span>via {String(n.source).replace(/_/g, ' ').toLowerCase()}</span>}
                        {n.webPushSentAt && <span className="text-accent">Web Push ✓</span>}
                        {n.desktopDeliveredAt && <span className="text-accent">Desktop ✓</span>}
                        {n.telegramSentAt && <span className="text-accent">Telegram ✓</span>}
                        {n.emailSentAt && <span className="text-accent">Email ✓</span>}
                      </div>
                    </div>
                    <div className="flex shrink-0 items-start gap-0.5">
                      {n.actionUrl && (
                        <button className="icon-btn h-7 w-7" onClick={() => openNotification(n)} title={`Open ${n.actionUrl}`} aria-label={`Open ${n.title}`}>
                          <ExternalLink size={14} />
                        </button>
                      )}
                      <button
                        className="icon-btn h-7 w-7"
                        onClick={() => {
                          setSnoozeTarget(n);
                          setCustomUntil('');
                        }}
                        title="Snooze"
                        aria-label={`Snooze ${n.title}`}
                      >
                        <Clock size={14} />
                      </button>
                      <button className="icon-btn h-7 w-7 hover:text-danger" onClick={() => remove(n)} disabled={busyId === n.id} title="Delete" aria-label={`Delete ${n.title}`}>
                        <Trash2 size={14} />
                      </button>
                    </div>
                  </li>
                );
              })}
            </ul>
          )}
          {items && items.length > 0 && (
            <div className="border-t border-line px-3.5 py-2 text-2xs text-subtle">
              Showing {filtered.length} of {items.length} notifications · {unreadCount} unread
            </div>
          )}
        </Card>
      )}

      {tab === 'channels' && (
        <div className="space-y-4">
          {channelsError && <ErrorBox message={channelsError} onRetry={loadChannels} />}
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
            <Card title={<span className="flex items-center gap-1.5"><Bell size={15} /> In-app</span>} action={<StatusBadge value="ACTIVE" />}>
              <p className="text-sm text-muted">Always on. Notifications appear in the topbar bell and in this Notification Center with read/unread state, priority and snooze.</p>
            </Card>

            <Card
              title={<span className="flex items-center gap-1.5"><Globe size={15} /> Web Push</span>}
              action={<StatusBadge value={!channels ? 'LOADING' : !channels.webPushConfigured ? 'DISABLED' : subscribed ? 'ACTIVE' : 'AVAILABLE'} />}
            >
              <p className="text-sm text-muted">
                Browser push notifications through a service worker, even when LIFORA is in a background tab.
              </p>
              {channels && !channels.webPushConfigured ? (
                <p className="mt-2 rounded border border-line bg-canvas/60 px-3 py-2 text-xs text-muted">
                  Web Push is not configured on the server yet. Add VAPID keys (<code>LIFORA_VAPID_PUBLIC_KEY</code>, <code>LIFORA_VAPID_PRIVATE_KEY</code>) to enable it.
                </p>
              ) : channels ? (
                <>
                  <p className="mt-2 text-xs text-muted">Subscribed browsers: <strong className="text-ink">{channels.webPushSubscriptions ?? 0}</strong></p>
                  <div className="mt-3 flex flex-wrap gap-2">
                    {subscribed ? (
                      <button className="btn btn-secondary btn-sm" onClick={disablePush} disabled={pushBusy}>
                        {pushBusy ? 'Working…' : 'Disable Web Push on this browser'}
                      </button>
                    ) : (
                      <button className="btn btn-primary btn-sm" onClick={enablePush} disabled={pushBusy || !channels.webPushConfigured}>
                        <BellRing size={13} /> {pushBusy ? 'Enabling…' : 'Enable Web Push'}
                      </button>
                    )}
                  </div>
                  <p className="mt-2 text-2xs text-muted">Browsers require HTTPS (or localhost) and explicit notification permission.</p>
                </>
              ) : (
                <Skeleton rows={2} />
              )}
            </Card>

            <Card
              title={<span className="flex items-center gap-1.5"><Monitor size={15} /> Windows desktop app</span>}
              action={<StatusBadge value={channels ? (channels.desktopConfigured ? 'READY' : 'DISABLED') : 'LOADING'} />}
            >
              <p className="text-sm text-muted">
                The LIFORA desktop app polls for pending notifications and shows native Windows notifications, even when the browser is closed. Enable it in Settings → Notification preferences.
              </p>
              <p className="mt-2 text-2xs text-muted">Desktop notifications are delivered once per notification and acknowledged automatically.</p>
            </Card>

            <Card
              title={<span className="flex items-center gap-1.5"><MessageCircle size={15} /> Telegram</span>}
              action={<StatusBadge value={channels ? (channels.telegramConfigured ? 'CONFIGURED' : 'DISABLED') : 'LOADING'} />}
            >
              <p className="text-sm text-muted">
                {channels?.telegramConfigured
                  ? 'Telegram delivery is configured on the server. Enable it in Settings and save your Telegram chat ID.'
                  : 'Telegram delivery is disabled because the server has no bot token configured (LIFORA_TELEGRAM_BOT_TOKEN).'}
              </p>
              <Link href="/settings" className="link mt-2 inline-block text-xs">Open notification preferences →</Link>
            </Card>

            <Card
              title={<span className="flex items-center gap-1.5"><Mail size={15} /> Email</span>}
              action={<StatusBadge value={channels ? (channels.emailConfigured ? 'CONFIGURED' : 'DISABLED') : 'LOADING'} />}
            >
              <p className="text-sm text-muted">
                {channels?.emailConfigured
                  ? 'Email delivery is configured on the server. Enable it in Settings to receive important notifications by email.'
                  : 'Email delivery is disabled because no SMTP mail settings are configured on the server.'}
              </p>
              <Link href="/settings" className="link mt-2 inline-block text-xs">Open notification preferences →</Link>
            </Card>

            <Card
              title={<span className="flex items-center gap-1.5"><Smartphone size={15} /> Quiet hours</span>}
              action={
                <span className="flex items-center gap-1 text-xs text-muted">
                  {channels?.quietHoursEnabled ? <VolumeX size={13} /> : <Volume2 size={13} />}
                  {channels ? (channels.quietHoursEnabled ? 'On' : 'Off') : ''}
                </span>
              }
            >
              <p className="text-sm text-muted">
                Non-urgent notifications are held during your quiet hours so they never disturb you. Configure the window and channel preferences in Settings.
              </p>
              <Link href="/settings" className="link mt-2 inline-block text-xs">Manage quiet hours →</Link>
            </Card>
          </div>

          <Card title="How delivery works">
            <ul className="list-disc space-y-1.5 pl-5 text-sm text-muted">
              <li>Notifications are created by the backend automation engine, reminders, or manually (including the test button).</li>
              <li>Each channel is only used when both the server is configured for it <em>and</em> you have enabled it in your preferences.</li>
              <li>Quiet hours delay non-urgent notifications until the quiet period ends; urgent notifications still follow your preferences.</li>
              <li>The Notification Center keeps full history — read, unread, snoozed and deleted states are stored in the database.</li>
            </ul>
          </Card>
        </div>
      )}

      <Modal
        open={Boolean(snoozeTarget)}
        onClose={() => !snoozing && setSnoozeTarget(null)}
        title={snoozeTarget ? `Snooze — ${snoozeTarget.title}` : 'Snooze'}
        size="sm"
      >
        <div className="space-y-3">
          <p className="text-sm text-muted">Choose when this notification should remind you again.</p>
          <div className="grid grid-cols-2 gap-2">
            {[
              { label: 'In 15 minutes', minutes: 15 },
              { label: 'In 1 hour', minutes: 60 },
              { label: 'In 3 hours', minutes: 180 },
              { label: 'Tomorrow at 9:00', until: (() => { const d = new Date(); d.setDate(d.getDate() + 1); d.setHours(9, 0, 0, 0); return d.toISOString(); })() },
            ].map((opt) => (
              <button
                key={opt.label}
                className="btn btn-secondary justify-center"
                disabled={snoozing}
                onClick={() => snooze(opt.minutes ? { minutes: opt.minutes } : { until: opt.until })}
              >
                {opt.label}
              </button>
            ))}
          </div>
          <div className="border-t border-line pt-3">
            <label className="label" htmlFor="snooze-custom">Custom date &amp; time</label>
            <div className="flex gap-2">
              <input id="snooze-custom" type="datetime-local" className="input" value={customUntil} onChange={(e) => setCustomUntil(e.target.value)} />
              <button
                className="btn btn-primary shrink-0"
                disabled={snoozing || !customUntil || new Date(customUntil).getTime() <= Date.now()}
                onClick={() => snooze({ until: new Date(customUntil).toISOString() })}
              >
                Snooze
              </button>
            </div>
            <p className="mt-1 text-2xs text-muted">Pick a future date and time.</p>
          </div>
        </div>
      </Modal>
    </div>
  );
}
