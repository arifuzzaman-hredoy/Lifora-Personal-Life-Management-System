'use client';

import React, { useCallback, useEffect, useState } from 'react';
import { Mail, Send, Unplug } from 'lucide-react';
import { del, errorMessage, get, post, put } from '@/lib/api';
import { useConfirm } from '@/lib/confirm';
import { useToast } from '@/lib/toast';
import { Card, ErrorBox, Skeleton, StatusBadge, Switch } from '@/components/ui';

type AnyRec = Record<string, any>;

const SECURITY_OPTIONS = ['STARTTLS', 'SSL', 'TLS', 'NONE'];

/**
 * Settings → Integrations: the owner's own Gmail SMTP and Telegram credentials.
 * Secrets are write-only: the server returns only a mask.
 */
export function IntegrationSettings() {
  const toast = useToast();
  const confirm = useConfirm();
  const [data, setData] = useState<AnyRec | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      setData(await get<AnyRec>('/api/v1/integrations'));
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    }
  }, []);
  useEffect(() => {
    load();
  }, [load]);

  if (error) return <ErrorBox message={error} onRetry={load} />;
  if (!data) return <Card title="Integrations"><Skeleton rows={5} /></Card>;

  return (
    <div className="space-y-4">
      <GmailCard integration={data.gmail} defaults={data.gmailDefaults} onChanged={load} toast={toast} confirm={confirm} />
      <TelegramCard integration={data.telegram} onChanged={load} toast={toast} confirm={confirm} />
    </div>
  );
}

function StatusLine({ integration }: { integration: AnyRec }) {
  return (
    <div className="flex flex-wrap items-center gap-2 text-xs text-muted">
      <StatusBadge value={integration.status} />
      {integration.secretMask && <span>Saved secret: <span className="font-mono text-ink">{integration.secretMask}</span></span>}
      {integration.lastTestedAt && <span>· last tested {new Date(integration.lastTestedAt).toLocaleString()}</span>}
      {integration.lastError && <span className="text-danger">· {integration.lastError}</span>}
    </div>
  );
}

function GmailCard({ integration, defaults, onChanged, toast, confirm }: AnyRec & { onChanged: () => void }) {
  const config = integration.config || {};
  const [host, setHost] = useState(config.host || defaults?.host || 'smtp.gmail.com');
  const [port, setPort] = useState(String(config.port || defaults?.port || 587));
  const [username, setUsername] = useState(config.username || '');
  const [password, setPassword] = useState('');
  const [security, setSecurity] = useState(config.security || defaults?.security || 'STARTTLS');
  const [senderName, setSenderName] = useState(config.senderName || 'LIFORA');
  const [senderEmail, setSenderEmail] = useState(config.senderEmail || '');
  const [busy, setBusy] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const run = async (action: string, fn: () => Promise<AnyRec | void>) => {
    setBusy(action);
    setMessage(null);
    try {
      const result = await fn();
      if (result && typeof result === 'object') {
        const ok = (result as AnyRec).ok;
        const text = (result as AnyRec).message;
        if (text) setMessage(text);
        if (ok === true) toast.success(text || 'Done');
        else if (ok === false) toast.error(text || 'Failed');
      } else {
        toast.success('Saved');
      }
      onChanged();
    } catch (e) {
      const text = errorMessage(e);
      setMessage(text);
      toast.error(text);
    } finally {
      setBusy(null);
    }
  };

  const save = () => run('save', () => put('/api/v1/integrations/gmail', {
    host, port: Number(port), username, password: password || undefined, security, senderName, senderEmail,
  }) as Promise<AnyRec>);
  const test = () => run('test', () => post<AnyRec>('/api/v1/integrations/gmail/test', {}));
  const sendTest = () => run('send', () => post<AnyRec>('/api/v1/integrations/gmail/test-email', {}));
  const disconnect = async () => {
    const ok = await confirm({ title: 'Disconnect Gmail SMTP?', message: 'The saved SMTP credentials will be deleted.', confirmLabel: 'Disconnect', danger: true });
    if (!ok) return;
    await del('/api/v1/integrations/gmail').then(() => { toast.success('Gmail SMTP disconnected'); onChanged(); }).catch((e) => toast.error(errorMessage(e)));
  };

  return (
    <Card title={<span className="flex items-center gap-1.5"><Mail size={15} /> Gmail SMTP</span>}
      action={<StatusLine integration={integration} />}>
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        <div>
          <label className="label" htmlFor="smtp-host">SMTP host</label>
          <input id="smtp-host" className="input" value={host} onChange={(e) => setHost(e.target.value)} placeholder="smtp.gmail.com" />
        </div>
        <div>
          <label className="label" htmlFor="smtp-port">SMTP port</label>
          <input id="smtp-port" className="input" type="number" min={1} max={65535} value={port} onChange={(e) => setPort(e.target.value)} placeholder="587" />
        </div>
        <div>
          <label className="label" htmlFor="smtp-user">SMTP username (Gmail address)</label>
          <input id="smtp-user" className="input" type="email" value={username} onChange={(e) => setUsername(e.target.value)} placeholder="you@gmail.com" />
        </div>
        <div>
          <label className="label" htmlFor="smtp-pass">Password / App Password</label>
          <input id="smtp-pass" className="input" type="password" value={password} onChange={(e) => setPassword(e.target.value)}
            placeholder={integration.configured ? `Saved (${integration.secretMask}) - leave empty to keep` : '16-character Google App Password'} autoComplete="new-password" />
        </div>
        <div>
          <label className="label" htmlFor="smtp-security">Security</label>
          <select id="smtp-security" className="input" value={security} onChange={(e) => setSecurity(e.target.value)}>
            {SECURITY_OPTIONS.map((option) => <option key={option} value={option}>{option}</option>)}
          </select>
        </div>
        <div>
          <label className="label" htmlFor="smtp-name">Sender name</label>
          <input id="smtp-name" className="input" value={senderName} onChange={(e) => setSenderName(e.target.value)} placeholder="LIFORA" />
        </div>
        <div className="sm:col-span-2">
          <label className="label" htmlFor="smtp-from">Sender email</label>
          <input id="smtp-from" className="input" type="email" value={senderEmail} onChange={(e) => setSenderEmail(e.target.value)} placeholder="you@gmail.com" />
        </div>
      </div>
      <p className="mt-2 text-2xs text-muted">
        Use a Google App Password (Google Account → Security → 2-Step Verification → App passwords). Your normal Google password is never requested or stored.
      </p>
      {message && <div className="mt-3 rounded border border-line bg-canvas/50 px-3 py-2 text-sm text-ink">{message}</div>}
      <div className="mt-3 flex flex-wrap gap-2">
        <button className="btn btn-primary btn-sm" onClick={save} disabled={busy !== null}>{busy === 'save' ? 'Saving…' : 'Save configuration'}</button>
        <button className="btn btn-secondary btn-sm" onClick={test} disabled={busy !== null || !integration.configured}>{busy === 'test' ? 'Testing connection…' : 'Test connection'}</button>
        <button className="btn btn-secondary btn-sm" onClick={sendTest} disabled={busy !== null || !integration.configured}>{busy === 'send' ? 'Sending…' : 'Send test email'}</button>
        {integration.configured && <button className="btn btn-danger btn-sm ml-auto" onClick={disconnect} disabled={busy !== null}><Unplug size={13} /> Disconnect</button>}
      </div>
    </Card>
  );
}

function TelegramCard({ integration, onChanged, toast, confirm }: AnyRec & { onChanged: () => void }) {
  const config = integration.config || {};
  const [botToken, setBotToken] = useState('');
  const [chatId, setChatId] = useState(config.chatId || '');
  const [botUsername, setBotUsername] = useState(config.botUsername || '');
  const [notificationsEnabled, setNotificationsEnabled] = useState(Boolean(config.notificationsEnabled));
  const [busy, setBusy] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const run = async (action: string, fn: () => Promise<AnyRec | void>) => {
    setBusy(action);
    setMessage(null);
    try {
      const result = await fn();
      if (result && typeof result === 'object') {
        const ok = (result as AnyRec).ok;
        const text = (result as AnyRec).message;
        if (text) setMessage(text);
        if (ok === true) toast.success(text || 'Done');
        else if (ok === false) toast.error(text || 'Failed');
      } else {
        toast.success('Saved');
      }
      onChanged();
    } catch (e) {
      const text = errorMessage(e);
      setMessage(text);
      toast.error(text);
    } finally {
      setBusy(null);
    }
  };

  const save = () => run('save', () => put('/api/v1/integrations/telegram', {
    botToken: botToken || undefined, chatId, botUsername, notificationsEnabled,
  }) as Promise<AnyRec>);
  const test = () => run('test', () => post<AnyRec>('/api/v1/integrations/telegram/test', {}));
  const sendTest = () => run('send', () => post<AnyRec>('/api/v1/integrations/telegram/test-message', {}));
  const disconnect = async () => {
    const ok = await confirm({ title: 'Disconnect Telegram?', message: 'The saved bot token will be deleted.', confirmLabel: 'Disconnect', danger: true });
    if (!ok) return;
    await del('/api/v1/integrations/telegram').then(() => { toast.success('Telegram disconnected'); onChanged(); }).catch((e) => toast.error(errorMessage(e)));
  };

  return (
    <Card title={<span className="flex items-center gap-1.5"><Send size={15} /> Telegram</span>}
      action={<StatusLine integration={integration} />}>
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        <div>
          <label className="label" htmlFor="tg-token">Bot token</label>
          <input id="tg-token" className="input" type="password" value={botToken} onChange={(e) => setBotToken(e.target.value)}
            placeholder={integration.configured ? `Saved (${integration.secretMask}) - leave empty to keep` : '123456789:AA…'} autoComplete="new-password" />
        </div>
        <div>
          <label className="label" htmlFor="tg-chat">Chat ID</label>
          <input id="tg-chat" className="input" value={chatId} onChange={(e) => setChatId(e.target.value)} placeholder="e.g. 123456789" />
        </div>
        <div>
          <label className="label" htmlFor="tg-bot">Bot username (optional)</label>
          <input id="tg-bot" className="input" value={botUsername} onChange={(e) => setBotUsername(e.target.value)} placeholder="@my_lifora_bot" />
        </div>
        <div className="flex items-end">
          <div className="flex w-full items-center justify-between rounded-md border border-line px-3 py-2">
            <span className="text-sm text-ink">Send notifications</span>
            <Switch checked={notificationsEnabled} onChange={setNotificationsEnabled} label={<span className="sr-only">Send Telegram notifications</span>} />
          </div>
        </div>
      </div>
      <p className="mt-2 text-2xs text-muted">
        Create a bot with @BotFather, then start a chat with it so the chat ID is reachable. Notifications are only sent when this toggle is on and your notification preferences allow Telegram - connecting a bot alone never sends anything.
      </p>
      {message && <div className="mt-3 rounded border border-line bg-canvas/50 px-3 py-2 text-sm text-ink">{message}</div>}
      <div className="mt-3 flex flex-wrap gap-2">
        <button className="btn btn-primary btn-sm" onClick={save} disabled={busy !== null}>{busy === 'save' ? 'Saving…' : 'Save configuration'}</button>
        <button className="btn btn-secondary btn-sm" onClick={test} disabled={busy !== null || !integration.configured}>{busy === 'test' ? 'Testing connection…' : 'Test connection'}</button>
        <button className="btn btn-secondary btn-sm" onClick={sendTest} disabled={busy !== null || !integration.configured}>{busy === 'send' ? 'Sending…' : 'Send test message'}</button>
        {integration.configured && <button className="btn btn-danger btn-sm ml-auto" onClick={disconnect} disabled={busy !== null}><Unplug size={13} /> Disconnect</button>}
      </div>
    </Card>
  );
}
