'use client';

import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Bot, MessageSquarePlus, Pencil, Send, Sparkles, Trash2, User, AlertTriangle } from 'lucide-react';
import { del, errorMessage, get, patch, post } from '@/lib/api';
import { useToast } from '@/lib/toast';
import { useConfirm } from '@/lib/confirm';
import { fmtDateTime, relativeTime } from '@/lib/format';
import { Card, Empty, ErrorBox, Markdown, Modal, PageHeader, Skeleton, StatusBadge } from '@/components/ui';

type AnyRec = Record<string, any>;
type Conversation = { id: number; title: string; createdAt?: string; updatedAt?: string; messageCount?: number };
type Message = { id?: number; role: string; content: string; provider?: string | null; createdAt?: string };

export default function AiPage() {
  const toast = useToast();
  const confirm = useConfirm();
  const [status, setStatus] = useState<AnyRec | null>(null);
  const [conversations, setConversations] = useState<Conversation[]>([]);
  const [listLoading, setListLoading] = useState(true);
  const [listError, setListError] = useState<string | null>(null);
  const [activeId, setActiveId] = useState<number | null>(null);
  const [messages, setMessages] = useState<Message[]>([]);
  const [threadLoading, setThreadLoading] = useState(false);
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);
  const [pendingActions, setPendingActions] = useState<AnyRec[]>([]);
  const [renaming, setRenaming] = useState<Conversation | null>(null);
  const [renameValue, setRenameValue] = useState('');
  const [savingRename, setSavingRename] = useState(false);
  const scrollRef = useRef<HTMLDivElement | null>(null);
  const inputRef = useRef<HTMLTextAreaElement | null>(null);

  const loadList = useCallback(async () => {
    try {
      const list = await get<Conversation[]>('/api/v1/ai/conversations');
      setConversations(list || []);
      setListError(null);
      return list || [];
    } catch (e) {
      setListError(errorMessage(e));
      return [];
    } finally {
      setListLoading(false);
    }
  }, []);

  const loadPending = useCallback(async () => {
    try {
      setPendingActions(await get<AnyRec[]>('/api/v1/ai/actions?status=PENDING'));
    } catch {
      /* non-critical */
    }
  }, []);

  useEffect(() => {
    get<AnyRec>('/api/v1/ai/status').then(setStatus).catch(() => undefined);
    loadList();
    loadPending();
  }, [loadList, loadPending]);

  useEffect(() => {
    if (scrollRef.current) scrollRef.current.scrollTop = scrollRef.current.scrollHeight;
  }, [messages, sending]);

  const openConversation = async (id: number) => {
    setActiveId(id);
    setThreadLoading(true);
    try {
      const res = await get<{ conversation: Conversation; messages: Message[] }>(`/api/v1/ai/conversations/${id}`);
      setMessages(res.messages || []);
    } catch (e) {
      toast.error(errorMessage(e));
      setMessages([]);
    } finally {
      setThreadLoading(false);
    }
  };

  const newConversation = () => {
    setActiveId(null);
    setMessages([]);
    setInput('');
    inputRef.current?.focus();
  };

  const send = async (text?: string) => {
    const content = (text ?? input).trim();
    if (!content || sending) return;
    setSending(true);
    setInput('');
    const optimistic: Message = { role: 'USER', content };
    setMessages((prev) => [...prev, optimistic]);
    try {
      const res = activeId
        ? await post<{ conversation: Conversation; userMessage: Message; assistantMessage: Message }>(
            `/api/v1/ai/conversations/${activeId}/messages`,
            { content },
          )
        : await post<{ conversation: Conversation; userMessage: Message; assistantMessage: Message }>('/api/v1/ai/chat', {
            content,
          });
      setActiveId(res.conversation.id);
      setMessages((prev) => {
        const base = prev.filter((m) => m !== optimistic);
        return [...base, res.userMessage, res.assistantMessage];
      });
      await loadList();
      await loadPending();
    } catch (e) {
      setMessages((prev) => prev.filter((m) => m !== optimistic));
      setInput(content);
      toast.error(errorMessage(e));
    } finally {
      setSending(false);
      inputRef.current?.focus();
    }
  };

  const resolvePending = async (action: AnyRec, verb: 'confirm' | 'cancel') => {
    try {
      const res = await post<AnyRec>(`/api/v1/ai/actions/${action.id}/${verb}`);
      toast.success(verb === 'confirm' ? res.resultMessage || 'Action completed' : 'Action cancelled');
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      loadPending();
    }
  };

  const removeConversation = async (c: Conversation) => {
    const ok = await confirm({
      title: 'Delete conversation?',
      message: `“${c.title}” and all its messages will be permanently deleted.`,
      confirmLabel: 'Delete',
      danger: true,
    });
    if (!ok) return;
    try {
      await del(`/api/v1/ai/conversations/${c.id}`);
      toast.success('Conversation deleted');
      if (activeId === c.id) {
        setActiveId(null);
        setMessages([]);
      }
      await loadList();
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  const saveRename = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!renaming || !renameValue.trim()) return;
    setSavingRename(true);
    try {
      await patch(`/api/v1/ai/conversations/${renaming.id}`, { title: renameValue.trim() });
      toast.success('Conversation renamed');
      setRenaming(null);
      await loadList();
    } catch (err) {
      toast.error(errorMessage(err));
    } finally {
      setSavingRename(false);
    }
  };

  const prompts: string[] = status?.suggestedPrompts || [];
  const capabilities: string[] = status?.capabilities || [];
  const mode = String(status?.mode || '').toLowerCase();

  return (
    <div className="space-y-4">
      <PageHeader
        title="AI Personal Assistant"
        subtitle="Ask about your real LIFORA data — tasks, routines, habits, finances, health and more. Built-in local engine works with no external API; an optional free AI provider can add general conversation."
        actions={
          status ? (
            <div className="flex items-center gap-2 text-xs text-muted">
              <StatusBadge value={mode === 'hybrid' ? 'AI ENHANCED' : 'LOCAL ENGINE'} />
              <span>{status.providerModel ? `Model: ${status.providerModel}` : ''}</span>
            </div>
          ) : undefined
        }
      />

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-[270px_1fr]">
        <Card bodyClassName="p-0" className="h-fit">
          <div className="border-b border-line p-2.5">
            <button className="btn btn-primary w-full" onClick={newConversation}>
              <MessageSquarePlus size={15} /> New conversation
            </button>
          </div>
          {listLoading ? (
            <div className="p-3"><Skeleton rows={4} /></div>
          ) : listError ? (
            <div className="p-3"><ErrorBox message={listError} onRetry={loadList} /></div>
          ) : conversations.length === 0 ? (
            <p className="px-3.5 py-4 text-xs text-muted">No conversations yet. Start one with a question or a suggested prompt.</p>
          ) : (
            <ul className="max-h-[420px] divide-y divide-line overflow-y-auto">
              {conversations.map((c) => {
                const active = c.id === activeId;
                return (
                  <li key={c.id} className={`group flex items-center gap-1 px-2 py-1.5 ${active ? 'bg-accent-soft' : 'hover:bg-canvas'}`}>
                    <button
                      className="min-w-0 flex-1 rounded px-1.5 py-1 text-left"
                      onClick={() => openConversation(c.id)}
                      aria-current={active ? 'true' : undefined}
                    >
                      <div className={`truncate text-sm ${active ? 'font-medium text-accent-ink' : 'text-ink'}`}>{c.title}</div>
                      <div className="text-2xs text-muted">
                        {c.messageCount ?? 0} message{c.messageCount === 1 ? '' : 's'} · {relativeTime(c.updatedAt || c.createdAt)}
                      </div>
                    </button>
                    <button
                      className="icon-btn h-7 w-7 opacity-0 group-hover:opacity-100 focus:opacity-100"
                      onClick={() => {
                        setRenaming(c);
                        setRenameValue(c.title);
                      }}
                      title="Rename conversation"
                      aria-label={`Rename ${c.title}`}
                    >
                      <Pencil size={12} />
                    </button>
                    <button
                      className="icon-btn h-7 w-7 opacity-0 hover:text-danger group-hover:opacity-100 focus:opacity-100"
                      onClick={() => removeConversation(c)}
                      title="Delete conversation"
                      aria-label={`Delete ${c.title}`}
                    >
                      <Trash2 size={12} />
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
          {status && (
            <div className="border-t border-line px-3.5 py-2.5 text-2xs text-muted">
              <div className="font-medium text-ink">Mode: {String(status.mode || 'local')}</div>
              <div className="mt-0.5">
                {status.externalProviderEnabledByUser && status.externalProviderAvailable
                  ? 'Your real LIFORA data is summarised and sent to the configured free AI provider for general questions.'
                  : 'Using the private on-device engine. No data leaves LIFORA servers.'}
              </div>
            </div>
          )}
        </Card>

        <Card bodyClassName="flex h-[640px] max-h-[75vh] flex-col p-0">
          {activeId && (
            <div className="flex items-center justify-between gap-2 border-b border-line px-4 py-2.5">
              <div className="truncate text-sm font-medium text-ink">
                {conversations.find((c) => c.id === activeId)?.title || 'Conversation'}
              </div>
              <button className="btn btn-secondary btn-sm" onClick={newConversation}>
                <MessageSquarePlus size={13} /> New
              </button>
            </div>
          )}

          <div ref={scrollRef} className="min-h-0 flex-1 overflow-y-auto px-4 py-4">
            {threadLoading ? (
              <Skeleton rows={5} />
            ) : messages.length === 0 ? (
              <div className="mx-auto max-w-2xl">
                <div className="flex items-center gap-2 text-sm font-semibold text-ink">
                  <Sparkles size={16} className="text-accent" /> How can I help you today?
                </div>
                <p className="mt-1 text-xs text-muted">
                  I can answer using your live LIFORA data. Try one of the suggestions below, or type your own question.
                </p>
                {prompts.length > 0 ? (
                  <div className="mt-4 grid grid-cols-1 gap-2 sm:grid-cols-2">
                    {prompts.map((p) => (
                      <button
                        key={p}
                        onClick={() => send(p)}
                        disabled={sending}
                        className="rounded-md border border-line bg-surface px-3 py-2.5 text-left text-xs text-ink transition-colors hover:border-accent/40 hover:bg-accent-soft/40 disabled:opacity-50"
                      >
                        {p}
                      </button>
                    ))}
                  </div>
                ) : capabilities.length > 0 ? (
                  <ul className="mt-4 list-disc space-y-1 pl-5 text-xs text-muted">
                    {capabilities.map((c) => (
                      <li key={c}>{c}</li>
                    ))}
                  </ul>
                ) : null}
                {capabilities.length > 0 && prompts.length > 0 && (
                  <details className="mt-4 text-xs text-muted">
                    <summary className="cursor-pointer font-medium text-ink">What can the assistant do?</summary>
                    <ul className="mt-2 list-disc space-y-1 pl-5">
                      {capabilities.map((c) => (
                        <li key={c}>{c}</li>
                      ))}
                    </ul>
                  </details>
                )}
              </div>
            ) : (
              <div className="space-y-4">
                {messages.map((m, idx) => {
                  const isUser = m.role === 'USER';
                  return (
                    <div key={m.id ?? idx} className={`flex gap-2.5 ${isUser ? 'justify-end' : 'justify-start'}`}>
                      {!isUser && (
                        <div className="mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-full border border-accent/25 bg-accent-soft text-accent">
                          <Bot size={15} />
                        </div>
                      )}
                      <div className={`max-w-[85%] ${isUser ? 'order-1' : ''}`}>
                        <div
                          className={`rounded-md px-3.5 py-2.5 text-sm ${
                            isUser
                              ? 'order-1 rounded-br-sm bg-accent text-white'
                              : 'rounded-bl-sm border border-line bg-canvas/60 text-ink'
                          }`}
                        >
                          {isUser ? (
                            <div className="whitespace-pre-wrap break-words">{m.content}</div>
                          ) : (
                            <Markdown text={m.content} />
                          )}
                        </div>
                        {!isUser && (
                          <div className="mt-1 flex items-center gap-2 pl-1 text-2xs text-subtle">
                            {m.provider && <span>via {m.provider}</span>}
                            {m.createdAt && <span>{fmtDateTime(m.createdAt)}</span>}
                          </div>
                        )}
                      </div>
                      {isUser && (
                        <div className="order-2 mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-full border border-line bg-canvas text-muted">
                          <User size={14} />
                        </div>
                      )}
                    </div>
                  );
                })}
                {sending && (
                  <div className="flex gap-2.5">
                    <div className="mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-full border border-accent/25 bg-accent-soft text-accent">
                      <Bot size={15} />
                    </div>
                    <div className="rounded-md rounded-bl-sm border border-line bg-canvas/60 px-3.5 py-2.5 text-sm text-muted">
                      Thinking…
                    </div>
                  </div>
                )}
              </div>
            )}
          </div>

          {pendingActions.length > 0 && (
            <div className="border-t border-line bg-canvas px-3 py-2">
              <div className="mb-1.5 flex items-center gap-1.5 text-xs font-semibold text-ink">
                <AlertTriangle size={13} className="text-warn" /> Waiting for your confirmation
              </div>
              <ul className="space-y-1.5">
                {pendingActions.map((a) => (
                  <li key={a.id} className="flex flex-wrap items-center justify-between gap-2 rounded border border-line bg-surface px-2.5 py-1.5">
                    <span className="text-xs text-ink">
                      <span className="font-medium">#{a.id}</span> {a.summary}
                    </span>
                    <span className="flex gap-1">
                      <button type="button" className="btn btn-primary btn-sm" onClick={() => resolvePending(a, 'confirm')}>Confirm</button>
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => resolvePending(a, 'cancel')}>Cancel</button>
                    </span>
                  </li>
                ))}
              </ul>
            </div>
          )}

          <form
            className="border-t border-line p-3"
            onSubmit={(e) => {
              e.preventDefault();
              send();
            }}
          >
            <div className="flex items-end gap-2">
              <textarea
                ref={inputRef}
                className="input min-h-[44px] max-h-36 flex-1 resize-y py-2.5"
                rows={1}
                value={input}
                onChange={(e) => setInput(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    send();
                  }
                }}
                placeholder="Ask about your tasks, habits, finances, studies… (Enter to send, Shift+Enter for a new line)"
                maxLength={4000}
                aria-label="Message the assistant"
              />
              <button type="submit" className="btn btn-primary h-[44px] px-4" disabled={sending || !input.trim()}>
                <Send size={15} /> Send
              </button>
            </div>
            <p className="mt-1.5 text-2xs text-muted">
              The assistant only reads your data to answer and never changes anything without your action.
            </p>
          </form>
        </Card>
      </div>

      <Modal
        open={Boolean(renaming)}
        onClose={() => !savingRename && setRenaming(null)}
        title="Rename conversation"
        size="sm"
        footer={
          <>
            <button className="btn btn-secondary" onClick={() => setRenaming(null)} disabled={savingRename}>Cancel</button>
            <button type="submit" form="rename-conv-form" className="btn btn-primary" disabled={savingRename || !renameValue.trim()}>
              {savingRename ? 'Saving…' : 'Save'}
            </button>
          </>
        }
      >
        <form id="rename-conv-form" onSubmit={saveRename}>
          <label className="label" htmlFor="conv-title">Title</label>
          <input id="conv-title" className="input" value={renameValue} onChange={(e) => setRenameValue(e.target.value)} maxLength={180} autoFocus />
        </form>
      </Modal>
    </div>
  );
}
