'use client';

import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Bot, CheckCircle2, ExternalLink, KeyRound, RefreshCw, ShieldCheck, Trash2, Zap } from 'lucide-react';
import { del, errorMessage, get, post, put, qs } from '@/lib/api';
import { useConfirm } from '@/lib/confirm';
import { useToast } from '@/lib/toast';
import { Card, Empty, ErrorBox, Modal, Skeleton, StatusBadge, Switch } from '@/components/ui';

type AnyRec = Record<string, any>;

const PROVIDER_ICON: AnyRec = {
  gemini: '✦',
  groq: '⚡',
  openrouter: '⇄',
  nvidia: '▣',
  cloudflare: '☁',
  cohere: '◎',
};

/**
 * AI Provider Library, model selection, usage, and failover dashboard.
 * API keys are write-only here: the server returns only a masked value.
 */
export function AiProviderSettings() {
  const toast = useToast();
  const confirm = useConfirm();
  const [overview, setOverview] = useState<AnyRec | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      setOverview(await get<AnyRec>('/api/v1/ai/providers'));
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    }
  }, []);
  useEffect(() => {
    load();
  }, [load]);

  if (error) return <ErrorBox message={error} onRetry={load} />;
  if (!overview) return <Card title="AI Provider Library"><Skeleton rows={6} /></Card>;

  const providers: AnyRec[] = overview.providers || [];
  const settings: AnyRec = overview.settings || {};
  const active: AnyRec = overview.active || {};
  const configuredProviders = providers.filter((p) => p.configured);

  return (
    <div className="space-y-4">
      <ProviderLibrary providers={providers} onChanged={load} />
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <ModelSelection providers={configuredProviders} active={active} onChanged={load} />
        <ActiveConfiguration active={active} settings={settings} overview={overview} />
      </div>
      <UsageCard providers={configuredProviders} />
      <FailoverDashboard overview={overview} onChanged={load} />
    </div>
  );
}

/* ---------------------------------------------------------------- A. Library */

function ProviderLibrary({ providers, onChanged }: { providers: AnyRec[]; onChanged: () => void }) {
  const [editing, setEditing] = useState<AnyRec | null>(null);
  return (
    <Card title={<span className="flex items-center gap-1.5"><Bot size={15} /> AI Provider Library</span>}
      action={<span className="text-2xs text-subtle">Keys are encrypted with AES-256-GCM and never shown again</span>}>
      <div className="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-3">
        {providers.map((provider) => {
          const d = provider.definition || {};
          return (
            <div key={d.id} className="flex flex-col rounded-md border border-line bg-canvas/30 p-3">
              <div className="flex items-start gap-2">
                <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-md bg-accent-soft text-base font-semibold text-accent-ink">
                  {PROVIDER_ICON[d.id] || d.name?.charAt(0)}
                </span>
                <div className="min-w-0 flex-1">
                  <div className="flex items-center justify-between gap-2">
                    <span className="truncate text-sm font-semibold text-ink">{d.name}</span>
                    <StatusBadge value={provider.health} />
                  </div>
                  <p className="mt-0.5 line-clamp-2 text-xs text-muted">{d.description}</p>
                </div>
              </div>
              <p className="mt-2 line-clamp-2 text-2xs text-subtle">{d.freeTier}</p>
              <div className="mt-2 flex items-center justify-between gap-2 text-2xs">
                <span className={provider.configured ? 'text-ink' : 'text-subtle'}>
                  <KeyRound size={11} className="mr-1 inline" />
                  {provider.configured ? provider.keyMask || 'key saved' : 'No API key'}
                </span>
                <span className="text-subtle">{provider.freeModelCount}/{provider.modelCount} free</span>
              </div>
              <div className="mt-2.5 flex flex-wrap items-center gap-2">
                <button className="btn btn-secondary btn-sm" onClick={() => setEditing({ provider, config: (provider.configs || [])[0] || null })}>
                  Configure
                </button>
                {provider.configured && (
                  <button className="btn btn-secondary btn-sm" onClick={() => setEditing({ provider, config: null })}>
                    Add key
                  </button>
                )}
                <a href={d.docsUrl} target="_blank" rel="noopener noreferrer" className="text-2xs text-accent hover:underline">
                  Docs <ExternalLink size={10} className="inline" />
                </a>
              </div>
            </div>
          );
        })}
      </div>
      {editing && <ProviderConfigModal provider={editing.provider} existing={editing.config} onClose={() => setEditing(null)} onChanged={() => { setEditing(null); onChanged(); }} />}
    </Card>
  );
}

/* ---------------------------------------------------------------- B. Configuration */

function ProviderConfigModal({ provider, existing, onClose, onChanged }: { provider: AnyRec; existing: AnyRec | null; onClose: () => void; onChanged: () => void }) {
  const toast = useToast();
  const confirm = useConfirm();
  const definition = provider.definition || {};
  const fields: AnyRec[] = definition.configFields || [];
  const [apiKey, setApiKey] = useState('');
  const [label, setLabel] = useState<string>(existing?.label || '');
  const [priority, setPriority] = useState<string>(String(existing?.priority ?? ''));
  const [enabled, setEnabled] = useState<boolean>(existing?.enabled ?? true);
  const [configValues, setConfigValues] = useState<AnyRec>(existing?.config || {});
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const save = async () => {
    setBusy('save');
    setError(null);
    try {
      const payload = { apiKey: apiKey.trim() || undefined, label, enabled, priority: priority ? Number(priority) : undefined, config: configValues };
      if (existing) await put(`/api/v1/ai/providers/config/${existing.id}`, payload);
      else await post(`/api/v1/ai/providers/${definition.id}`, payload);
      toast.success(existing ? 'Provider configuration updated' : 'Provider configured');
      onChanged();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(null);
    }
  };

  const test = async () => {
    if (!existing) return setError('Save the API key first, then test the connection.');
    setBusy('test');
    try {
      const result = await post<AnyRec>(`/api/v1/ai/providers/config/${existing.id}/test`, {});
      if (result.ok) toast.success('Connection successful');
      else toast.error(`${result.kind || 'Error'}: ${result.message}`);
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(null);
    }
  };

  const refresh = async () => {
    if (!existing) return setError('Save the API key first, then refresh models.');
    setBusy('refresh');
    try {
      const result = await post<AnyRec>(`/api/v1/ai/providers/config/${existing.id}/refresh-models`, {});
      toast.success(`Models refreshed: ${result.saved} saved, ${result.free} free`);
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(null);
    }
  };

  const remove = async () => {
    if (!existing) return;
    const ok = await confirm({ title: 'Delete this provider configuration?', message: 'Its API key and discovered models will be removed. This cannot be undone.', confirmLabel: 'Delete configuration', danger: true });
    if (!ok) return;
    setBusy('delete');
    try {
      await del(`/api/v1/ai/providers/config/${existing.id}`);
      toast.success('Provider configuration deleted');
      onChanged();
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(null);
    }
  };

  const reset = async () => {
    if (!existing) return;
    setBusy('reset');
    try {
      await post(`/api/v1/ai/providers/config/${existing.id}/reset`, {});
      toast.success('Cooldown and quota state cleared');
      onChanged();
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(null);
    }
  };

  return (
    <Modal open onClose={onClose} title={`Configure ${definition.name}`} footer={
      <>
        <button className="btn btn-secondary" onClick={onClose} disabled={busy !== null}>Close</button>
        <button className="btn btn-primary" onClick={save} disabled={busy !== null || (!existing && !apiKey.trim())}>{busy === 'save' ? 'Saving…' : 'Save'}</button>
      </>
    }>
      <div className="space-y-3">
        {error && <div className="rounded border border-danger/25 bg-danger-soft px-3 py-2 text-sm text-danger">{error}</div>}
        <div>
          <label className="label" htmlFor="aip-key">API key {existing ? <span className="text-muted">(leave empty to keep {existing.keyMask})</span> : <span className="text-danger">*</span>}</label>
          <input id="aip-key" type="password" className="input" value={apiKey} onChange={(e) => setApiKey(e.target.value)} placeholder="Paste the provider API key" autoComplete="off" />
          <p className="mt-1 text-2xs text-muted">Stored encrypted server-side. It is never returned to the browser or written to logs.</p>
        </div>
        {fields.map((field) => (
          <div key={field.key}>
            <label className="label" htmlFor={`aip-${field.key}`}>{field.label}{field.required && <span className="text-danger"> *</span>}</label>
            <input id={`aip-${field.key}`} className="input" type={field.secret ? 'password' : 'text'} value={configValues[field.key] || ''} onChange={(e) => setConfigValues((v) => ({ ...v, [field.key]: e.target.value }))} placeholder={field.placeholder} />
          </div>
        ))}
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <div>
            <label className="label" htmlFor="aip-label">Label (optional)</label>
            <input id="aip-label" className="input" value={label} onChange={(e) => setLabel(e.target.value)} placeholder="e.g. Personal key" />
          </div>
          <div>
            <label className="label" htmlFor="aip-priority">Priority (lower is tried first)</label>
            <input id="aip-priority" type="number" min={1} max={1000} className="input" value={priority} onChange={(e) => setPriority(e.target.value)} placeholder="10" />
          </div>
        </div>
        <div className="flex items-center justify-between rounded-md border border-line px-3 py-2">
          <span className="text-sm text-ink">Enabled for automatic failover</span>
          <Switch checked={enabled} onChange={setEnabled} label={<span className="sr-only">Enable provider</span>} />
        </div>
        {(existing?.configs || []).length > 1 && <p className="text-2xs text-muted">Multiple keys for this provider are supported: close this dialog and use Configure on another key entry.</p>}
        {existing && (
          <div className="flex flex-wrap gap-2 border-t border-line pt-3">
            <button className="btn btn-secondary btn-sm" onClick={test} disabled={busy !== null}><CheckCircle2 size={13} /> {busy === 'test' ? 'Testing…' : 'Test connection'}</button>
            <button className="btn btn-secondary btn-sm" onClick={refresh} disabled={busy !== null}><RefreshCw size={13} /> {busy === 'refresh' ? 'Refreshing…' : 'Refresh models'}</button>
            <button className="btn btn-secondary btn-sm" onClick={reset} disabled={busy !== null}>Reset cooldown</button>
            <button className="btn btn-danger btn-sm ml-auto" onClick={remove} disabled={busy !== null}><Trash2 size={13} /> Delete</button>
          </div>
        )}
      </div>
    </Modal>
  );
}

/* ---------------------------------------------------------------- C. Models */

function ModelSelection({ providers, active, onChanged }: { providers: AnyRec[]; active: AnyRec; onChanged: () => void }) {
  const toast = useToast();
  const [providerId, setProviderId] = useState('');
  const [freeOnly, setFreeOnly] = useState(true);
  const [search, setSearch] = useState('');
  const [models, setModels] = useState<AnyRec[] | null>(null);
  const [selected, setSelected] = useState<AnyRec | null>(null);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!providerId && providers.length) setProviderId(providers[0].definition.id);
  }, [providers, providerId]);

  const load = useCallback(async () => {
    if (!providerId) return;
    setLoading(true);
    try {
      setModels(await get<AnyRec[]>(`/api/v1/ai/models${qs({ provider: providerId, freeOnly, search })}`));
    } catch {
      setModels([]);
    } finally {
      setLoading(false);
    }
  }, [providerId, freeOnly, search]);
  useEffect(() => {
    load();
  }, [load]);

  const activate = async () => {
    if (!selected) return;
    try {
      await post('/api/v1/ai/models/activate', { providerConfigId: selected.providerConfigId, modelId: selected.modelId });
      toast.success(`Activated ${selected.modelId}`);
      onChanged();
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  return (
    <Card title={<span className="flex items-center gap-1.5"><Zap size={15} /> Model selection</span>}>
      {providers.length === 0 ? (
        <Empty title="No provider configured" message="Add an API key in the provider library first." />
      ) : (
        <div className="space-y-3">
          <div className="flex flex-wrap gap-2">
            <select className="input h-8 w-[170px] text-xs" value={providerId} onChange={(e) => { setProviderId(e.target.value); setSelected(null); }} aria-label="Provider">
              {providers.map((p) => <option key={p.definition.id} value={p.definition.id}>{p.definition.name}</option>)}
            </select>
            <input className="input h-8 flex-1 text-xs" value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Search models…" aria-label="Search models" />
          </div>
          <label className="flex items-center gap-2 text-xs text-muted">
            <input type="checkbox" checked disabled /> Free models only (enforced)
          </label>
          {loading && !models ? <Skeleton rows={3} /> : !models || models.length === 0 ? (
            <Empty title="No models" message="Refresh the provider's model catalog from Configure." />
          ) : (
            <ul className="max-h-[260px] divide-y divide-line overflow-y-auto rounded-md border border-line">
              {models.map((m) => (
                <li key={m.id}>
                  <button className={`flex w-full items-center gap-2 px-3 py-2 text-left text-sm hover:bg-canvas ${selected?.id === m.id ? 'bg-accent-soft/40' : ''}`} onClick={() => setSelected(m)}>
                    <span className="min-w-0 flex-1 truncate font-medium text-ink">{m.displayName || m.modelId}</span>
                    {m.free === true && <span className="badge bg-ok-soft text-ok">VERIFIED FREE</span>}
                    {m.free === false && <span className="badge bg-danger-soft text-danger">PAID</span>}
                    {m.free === null && <span className="badge bg-canvas text-muted">UNKNOWN</span>}
                  </button>
                </li>
              ))}
            </ul>
          )}
          {selected && (
            <div className="rounded-md border border-line bg-canvas/40 p-3 text-xs">
              <div className="font-mono text-ink">{selected.modelId}</div>
              <div className="mt-1 grid grid-cols-2 gap-1 text-muted">
                <span>Context: {selected.contextWindow ? `${Math.round(selected.contextWindow / 1000)}k tokens` : 'not reported'}</span>
                <span>Tools: {selected.supportsTools ? 'yes' : 'no'}</span>
                <span>Reasoning: {selected.supportsReasoning ? 'yes' : 'no'}</span>
                <span>Multimodal: {selected.multimodal ? 'yes' : 'no'}</span>
                <span>Free: {String(selected.free)}</span>
                <span>Catalog source: {selected.source}</span>
              </div>
              <div className="mt-2 flex items-center gap-2">
                <button className="btn btn-primary btn-sm" onClick={activate} disabled={selected.free !== true}>Activate</button>
                {selected.free !== true && <span className="text-2xs text-warn">Only models verified as zero-cost can be activated.</span>}
              </div>
            </div>
          )}
          {active?.model && <p className="text-2xs text-subtle">Active model: <span className="font-mono text-ink">{active.model}</span> ({active.provider || 'no provider'})</p>}
        </div>
      )}
    </Card>
  );
}

/* ---------------------------------------------------------------- D. Active configuration */

function ActiveConfiguration({ active, settings, overview }: { active: AnyRec; settings: AnyRec; overview: AnyRec }) {
  return (
    <Card title={<span className="flex items-center gap-1.5"><ShieldCheck size={15} /> Active AI configuration</span>}>
      <dl className="space-y-2.5 text-sm">
        <Row label="Active provider" value={active.provider || 'Not selected'} />
        <Row label="Active model" value={active.model || 'Not selected'} mono />
        <Row label="Provider health" badge={active.health} />
        <Row label="Free-only mode" value={settings.freeOnly ? 'ON' : 'OFF'} />
        <Row label="Automatic provider switching" value={settings.autoProviderSwitch ? 'ON' : 'OFF'} />
        <Row label="Automatic model switching" value={settings.autoModelSwitch ? 'ON' : 'OFF'} />
        <Row label="Local engine fallback" value={settings.localFallback ? 'ON' : 'OFF'} />
        <Row label="Preferred primary" value={settings.preferredProvider || 'Highest priority'} />
        <Row label="Models in catalog" value={`${overview.modelCounts?.total || 0} (${overview.modelCounts?.free || 0} free, ${overview.modelCounts?.unknown || 0} unknown)`} />
        <Row label="Curated free catalog" value={`reviewed ${overview.catalogReviewedOn}`} />
      </dl>
      <p className="mt-3 border-t border-line pt-3 text-2xs text-muted">
        Provider billing is partly outside LIFORA&apos;s control. Free-only mode never selects a model outside the verified free catalog and never adds billing methods.
      </p>
    </Card>
  );
}

function Row({ label, value, badge, mono }: { label: string; value?: string; badge?: string; mono?: boolean }) {
  return (
    <div className="flex items-center justify-between gap-2">
      <dt className="text-muted">{label}</dt>
      <dd className={mono ? 'truncate font-mono text-xs text-ink' : 'text-right font-medium text-ink'}>
        {badge ? <StatusBadge value={badge} /> : value}
      </dd>
    </div>
  );
}

/* ---------------------------------------------------------------- E. Usage */

function UsageCard({ providers }: { providers: AnyRec[] }) {
  const configs = providers.flatMap((p) => (p.configs || []).map((c: AnyRec) => ({ ...c, providerName: p.definition.name })));
  return (
    <Card title="Usage & limits">
      {configs.length === 0 ? (
        <Empty title="No usage yet" message="Configure a provider to start tracking requests." />
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-line text-left text-xs text-muted">
                <th className="py-2 pr-3">Provider</th>
                <th className="py-2 pr-3">Health</th>
                <th className="py-2 pr-3">Requests</th>
                <th className="py-2 pr-3">Failures</th>
                <th className="py-2 pr-3">429s</th>
                <th className="py-2 pr-3">Quota until</th>
                <th className="py-2">Last success</th>
              </tr>
            </thead>
            <tbody>
              {configs.map((c) => (
                <tr key={c.id} className="border-b border-line/60">
                  <td className="py-2 pr-3">{c.providerName}{c.label ? ` · ${c.label}` : ''}</td>
                  <td className="py-2 pr-3"><StatusBadge value={c.health} /></td>
                  <td className="py-2 pr-3 tabular-nums">{c.requestCount}</td>
                  <td className="py-2 pr-3 tabular-nums">{c.failureCount}</td>
                  <td className="py-2 pr-3 tabular-nums">{c.rateLimitCount}</td>
                  <td className="py-2 pr-3 text-xs">{c.quotaExhaustedUntil ? new Date(c.quotaExhaustedUntil).toLocaleString() : '—'}</td>
                  <td className="py-2 text-xs">{c.lastSuccessAt ? new Date(c.lastSuccessAt).toLocaleString() : 'Never'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <p className="mt-3 text-2xs text-muted">
        Remaining quota is not shown because the providers do not expose a reliable remaining-quota API. LIFORA records only real 402/429 responses and never fabricates quota values.
      </p>
    </Card>
  );
}

/* ---------------------------------------------------------------- F. Failover */

function FailoverDashboard({ overview, onChanged }: { overview: AnyRec; onChanged: () => void }) {
  const toast = useToast();
  const [data, setData] = useState<AnyRec | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [draft, setDraft] = useState<AnyRec>(overview.settings || {});

  const load = useCallback(async () => {
    try {
      setData(await get<AnyRec>('/api/v1/ai/failover'));
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    }
  }, []);
  useEffect(() => {
    load();
  }, [load]);
  useEffect(() => {
    setDraft(overview.settings || {});
  }, [overview.settings]);

  const save = async () => {
    setSaving(true);
    try {
      await put('/api/v1/ai/failover/settings', {
        autoProviderSwitch: draft.autoProviderSwitch,
        autoModelSwitch: draft.autoModelSwitch,
        freeOnly: draft.freeOnly,
        localFallback: draft.localFallback,
        maxRetries: Number(draft.maxRetries || 0),
        cooldownSeconds: Number(draft.cooldownSeconds || 60),
        preferredProvider: draft.preferredProvider || '',
      });
      toast.success('Failover settings saved');
      await load();
      onChanged();
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  const providers: AnyRec[] = data?.providers || [];
  const events: AnyRec[] = data?.events || [];

  return (
    <Card title="Automatic failover" action={<button className="btn btn-secondary btn-sm" onClick={load}><RefreshCw size={13} /> Refresh</button>}>
      {error && <ErrorBox message={error} onRetry={load} />}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <div className="space-y-2.5">
          {[
            ['autoProviderSwitch', 'Automatic provider switching'],
            ['autoModelSwitch', 'Automatic model switching'],
            ['freeOnly', 'Free-only mode (always enforced)'],
            ['localFallback', 'Local AI fallback'],
          ].map(([key, label]) => {
            const locked = key === 'freeOnly';
            return (
              <div key={key} className="flex items-center justify-between gap-2 rounded-md border border-line px-3 py-2">
                <span className="text-sm text-ink">{label}</span>
                <Switch checked={locked ? true : Boolean(draft[key])} disabled={locked} onChange={(v) => { if (!locked) setDraft((d) => ({ ...d, [key]: v })); }} label={<span className="sr-only">{label}</span>} />
              </div>
            );
          })}
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className="label" htmlFor="aif-retries">Max retries</label>
              <input id="aif-retries" className="input" type="number" min={0} max={10} value={draft.maxRetries ?? 2} onChange={(e) => setDraft((d) => ({ ...d, maxRetries: e.target.value }))} />
            </div>
            <div>
              <label className="label" htmlFor="aif-cooldown">Cooldown (seconds)</label>
              <input id="aif-cooldown" className="input" type="number" min={5} max={3600} value={draft.cooldownSeconds ?? 60} onChange={(e) => setDraft((d) => ({ ...d, cooldownSeconds: e.target.value }))} />
            </div>
          </div>
          <div>
            <label className="label" htmlFor="aif-primary">Preferred primary provider</label>
            <select id="aif-primary" className="input" value={draft.preferredProvider || ''} onChange={(e) => setDraft((d) => ({ ...d, preferredProvider: e.target.value }))}>
              <option value="">Highest priority</option>
              {(overview.providers || []).map((p: AnyRec) => <option key={p.definition.id} value={p.definition.id}>{p.definition.name}</option>)}
            </select>
          </div>
          <button className="btn btn-primary btn-sm" onClick={save} disabled={saving}>{saving ? 'Saving…' : 'Save failover settings'}</button>
        </div>

        <div className="space-y-3">
          <div className="rounded-md border border-line">
            <div className="border-b border-line px-3 py-2 text-xs font-semibold uppercase tracking-wide text-subtle">Provider health & priority</div>
            {providers.length === 0 ? <p className="px-3 py-3 text-sm text-muted">No provider configured.</p> : (
              <ul className="divide-y divide-line">
                {providers.map((p) => (
                  <li key={p.id} className="flex items-center justify-between gap-2 px-3 py-2 text-sm">
                    <span className="min-w-0 truncate"><span className="text-subtle">#{p.priority}</span> {p.provider}{p.label ? ` · ${p.label}` : ''}</span>
                    <StatusBadge value={p.health} />
                  </li>
                ))}
              </ul>
            )}
          </div>
          <div className="rounded-md border border-line">
            <div className="border-b border-line px-3 py-2 text-xs font-semibold uppercase tracking-wide text-subtle">Recent automatic switches</div>
            {events.length === 0 ? <p className="px-3 py-3 text-sm text-muted">No switches recorded yet.</p> : (
              <ul className="divide-y divide-line">
                {events.slice(0, 8).map((e) => (
                  <li key={e.id} className="px-3 py-2 text-xs">
                    <span className="font-medium text-ink">{e.fromProvider || 'provider'}{e.fromModel ? ` / ${e.fromModel}` : ''}</span>
                    {' → '}
                    <span className="font-medium text-ink">{e.toProvider === 'local' ? 'Local AI Engine' : `${e.toProvider}${e.toModel ? ` / ${e.toModel}` : ''}`}</span>
                    <div className="mt-0.5 flex items-center justify-between gap-2 text-2xs text-muted">
                      <span>{e.reason}{e.detail ? ` · ${e.detail}` : ''}</span>
                      <span>{e.createdAt ? new Date(e.createdAt).toLocaleString() : ''}</span>
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </div>
          <p className="text-2xs text-muted">Recovery: a provider becomes eligible again when its cooldown or quota window expires, or immediately after a successful request or a manual reset.</p>
        </div>
      </div>
    </Card>
  );
}
