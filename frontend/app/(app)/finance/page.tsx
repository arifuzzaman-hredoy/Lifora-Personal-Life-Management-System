'use client';

import React, { useMemo, useState } from 'react';
import { ArrowDownRight, ArrowUpRight, Coins, PiggyBank, Plus, Wallet } from 'lucide-react';
import { errorMessage, post } from '@/lib/api';
import { useApi } from '@/lib/hooks';
import { useAuth } from '@/lib/auth';
import { useToast } from '@/lib/toast';
import { fmtDate, fmtMoney, fmtNumber, isoDate, monthKey } from '@/lib/format';
import { BarChart, Card, Empty, ErrorBox, Modal, PageHeader, Progress, Skeleton, Stat, StatusBadge, Tabs } from '@/components/ui';
import { ResourceManager } from '@/components/resource-manager';

type AnyRec = Record<string, any>;
type TabKey = 'overview' | 'transactions' | 'budgets' | 'savings' | 'categories';

export default function FinancePage() {
  const [tab, setTab] = useState<TabKey>('overview');
  const [version, setVersion] = useState(0);
  const bump = () => setVersion((v) => v + 1);
  const { data: categories } = useApi<AnyRec[]>('/api/v1/finance/categories', [version]);
  const categoryOptions = useMemo(
    () => (categories || []).map((c) => ({ value: c.id, label: `${c.name} (${String(c.type || '').toLowerCase()})` })),
    [categories],
  );
  const categoryName = (id?: number | null) => (categories || []).find((c) => c.id === id)?.name || 'Uncategorized';

  return (
    <div>
      <PageHeader title="Financial Management" subtitle="Track income and expenses, set monthly budgets, monitor savings goals and understand where your money goes." />
      <Tabs<TabKey>
        value={tab}
        onChange={setTab}
        tabs={[
          { value: 'overview', label: 'Overview' },
          { value: 'transactions', label: 'Transactions' },
          { value: 'budgets', label: 'Budgets' },
          { value: 'savings', label: 'Savings goals' },
          { value: 'categories', label: 'Categories' },
        ]}
      />
      <div className="mt-4">
        {tab === 'overview' && <OverviewTab version={version} />}
        {tab === 'transactions' && (
          <ResourceManager<AnyRec>
            resource="transactions"
            title="Transactions"
            createLabel="Add transaction"
            emptyTitle="No transactions yet"
            emptyMessage="Record income and expenses to see your financial overview come alive."
            searchText={(t) => `${t.description} ${t.notes || ''} ${t.paymentMethod || ''} ${categoryName(t.categoryId)}`}
            searchPlaceholder="Search transactions…"
            defaultValues={{ type: 'EXPENSE', transactionDate: isoDate() }}
            onChanged={bump}
            fields={[
              {
                key: 'type',
                label: 'Type',
                type: 'select',
                required: true,
                options: [
                  { value: 'EXPENSE', label: 'Expense' },
                  { value: 'INCOME', label: 'Income' },
                ],
                default: 'EXPENSE',
              },
              { key: 'amount', label: 'Amount', type: 'number', required: true, min: 0.01, step: '0.01' },
              { key: 'categoryId', label: 'Category', type: 'select', options: categoryOptions },
              { key: 'transactionDate', label: 'Date', type: 'date', required: true },
              { key: 'description', label: 'Description', required: true, placeholder: 'e.g. Grocery shopping', full: true },
              {
                key: 'paymentMethod',
                label: 'Payment method',
                type: 'select',
                options: ['CASH', 'BKASH', 'NAGAD', 'CARD', 'BANK', 'OTHER'].map((v) => ({ value: v, label: v.charAt(0) + v.slice(1).toLowerCase() })),
              },
              { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'transactionDate', label: 'Date', render: (t) => fmtDate(t.transactionDate) },
              { key: 'description', label: 'Description' },
              { key: 'categoryId', label: 'Category', render: (t) => categoryName(t.categoryId) },
              { key: 'type', label: 'Type', render: (t) => <StatusBadge value={t.type} /> },
              {
                key: 'amount',
                label: 'Amount',
                render: (t) => (
                  <span className={`font-medium tabular-nums ${t.type === 'INCOME' ? 'text-ok' : 'text-danger'}`}>
                    {t.type === 'INCOME' ? '+' : '−'} {fmtMoney(t.amount)}
                  </span>
                ),
              },
              { key: 'paymentMethod', label: 'Method', render: (t) => t.paymentMethod || '—' },
            ]}
          />
        )}
        {tab === 'budgets' && (
          <ResourceManager<AnyRec>
            resource="budgets"
            title="Monthly budgets"
            createLabel="Set budget"
            emptyTitle="No budgets set"
            emptyMessage="Set a monthly spending limit per category to track your progress."
            searchText={(b) => `${categoryName(b.categoryId)} ${b.month || ''}`}
            searchPlaceholder="Search budgets…"
            defaultValues={{ month: monthKey() }}
            onChanged={bump}
            fields={[
              { key: 'categoryId', label: 'Expense category', type: 'select', required: true, options: categoryOptions },
              { key: 'month', label: 'Month', type: 'month', required: true, default: monthKey() },
              { key: 'limitAmount', label: 'Limit amount', type: 'number', required: true, min: 0.01, step: '0.01' },
            ]}
            columns={[
              { key: 'month', label: 'Month' },
              { key: 'categoryId', label: 'Category', render: (b) => categoryName(b.categoryId) },
              { key: 'limitAmount', label: 'Limit', render: (b) => <span className="tabular-nums">{fmtMoney(b.limitAmount)}</span> },
            ]}
          />
        )}
        {tab === 'savings' && <SavingsTab onChanged={bump} />}
        {tab === 'categories' && (
          <ResourceManager<AnyRec>
            resource="finance/categories"
            title="Finance categories"
            createLabel="Add category"
            emptyTitle="No categories yet"
            emptyMessage="Categories keep your income and expenses organized."
            searchText={(c) => `${c.name} ${c.type || ''}`}
            searchPlaceholder="Search categories…"
            onChanged={bump}
            defaultValues={{ type: 'EXPENSE' }}
            fields={[
              { key: 'name', label: 'Category name', required: true, placeholder: 'e.g. Groceries' },
              {
                key: 'type',
                label: 'Type',
                type: 'select',
                required: true,
                options: [
                  { value: 'EXPENSE', label: 'Expense' },
                  { value: 'INCOME', label: 'Income' },
                ],
                default: 'EXPENSE',
              },
            ]}
            columns={[
              { key: 'name', label: 'Name' },
              { key: 'type', label: 'Type', render: (c) => <StatusBadge value={c.type} /> },
            ]}
          />
        )}
      </div>
    </div>
  );
}

function OverviewTab({ version }: { version: number }) {
  const { prefs } = useAuth();
  const [month, setMonth] = useState(monthKey());
  const { data, loading, error, reload } = useApi<AnyRec>(`/api/v1/finance/summary?month=${month}`, [month, version]);

  if (loading && !data) return <Card><Skeleton rows={5} /></Card>;
  if (error && !data) return <ErrorBox message={error} onRetry={() => reload()} />;
  if (!data) return null;
  const cur = data.currency || prefs?.currency || 'BDT';
  const trend: AnyRec[] = data.monthlyTrend || [];
  const top: AnyRec[] = data.topExpenseCategories || [];
  const budgets: AnyRec[] = data.budgets || [];

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="section-title">Monthly summary</h2>
        <input type="month" className="input h-8 w-[160px] text-xs" value={month} onChange={(e) => setMonth(e.target.value || monthKey())} aria-label="Finance summary month" />
      </div>
      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Income" value={fmtMoney(data.income || 0, cur)} tone="accent" icon={<ArrowDownRight size={15} />} hint={`${data.transactionCount || 0} transactions this month`} />
        <Stat label="Expense" value={fmtMoney(data.expense || 0, cur)} tone={Number(data.expense || 0) > 0 ? 'danger' : 'default'} icon={<ArrowUpRight size={15} />} />
        <Stat label="Net balance" value={fmtMoney(data.net || 0, cur)} tone={Number(data.net || 0) < 0 ? 'danger' : 'default'} icon={<Wallet size={15} />} hint={`Savings rate ${fmtNumber(data.savingsRate || 0, 1)}%`} />
        <Stat label="Savings progress" value={fmtMoney(data.savingsTotal || 0, cur)} hint={`of ${fmtMoney(data.savingsTarget || 0, cur)} target`} icon={<PiggyBank size={15} />} />
      </div>

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <Card title="Income vs expense — last months">
          {trend.length === 0 ? (
            <Empty title="No trend data yet" message="Add transactions to see monthly trends." />
          ) : (
            <div className="space-y-4">
              <div>
                <div className="mb-1.5 text-xs font-medium text-muted">Expense</div>
                <BarChart data={trend.map((p) => ({ label: String(p.month).slice(5), value: Number(p.expense || 0) }))} format={(v) => fmtMoney(v, cur)} />
              </div>
              <div>
                <div className="mb-1.5 text-xs font-medium text-muted">Income</div>
                <BarChart data={trend.map((p) => ({ label: String(p.month).slice(5), value: Number(p.income || 0) }))} tone="muted" height={80} format={(v) => fmtMoney(v, cur)} />
              </div>
            </div>
          )}
        </Card>

        <Card title="Top expense categories" bodyClassName="p-0">
          {top.length === 0 ? (
            <Empty title="No expenses this month" message="Log an expense to see the category breakdown." icon={<Coins size={18} />} />
          ) : (
            <ul className="divide-y divide-line">
              {top.map((c) => (
                <li key={c.categoryId ?? c.categoryName} className="px-4 py-2.5">
                  <div className="flex items-center justify-between gap-2 text-sm">
                    <span className="truncate font-medium">{c.categoryName}</span>
                    <span className="shrink-0 tabular-nums">{fmtMoney(c.amount, cur)} <span className="text-xs text-muted">({fmtNumber(c.percent, 1)}%)</span></span>
                  </div>
                  <Progress value={c.percent || 0} className="mt-1.5" />
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>

      <Card title={`Budgets — ${data.month}`} bodyClassName="p-0">
        {budgets.length === 0 ? (
          <Empty title="No budgets for this month" message="Set budgets in the Budgets tab to track your spending limits." icon={<Wallet size={18} />} />
        ) : (
          <div className="overflow-x-auto">
            <table className="tbl">
              <thead>
                <tr>
                  <th>Category</th>
                  <th className="text-right">Limit</th>
                  <th className="text-right">Spent</th>
                  <th className="text-right">Remaining</th>
                  <th className="w-40">Usage</th>
                </tr>
              </thead>
              <tbody>
                {budgets.map((b) => (
                  <tr key={b.budget.id}>
                    <td className="font-medium">{b.categoryName}</td>
                    <td className="text-right tabular-nums">{fmtMoney(b.budget.limitAmount, cur)}</td>
                    <td className="text-right tabular-nums">{fmtMoney(b.spent, cur)}</td>
                    <td className={`text-right tabular-nums ${b.overBudget ? 'font-medium text-danger' : ''}`}>{fmtMoney(b.remaining, cur)}</td>
                    <td>
                      <Progress value={Math.min(100, b.percentUsed || 0)} tone={b.overBudget ? 'danger' : b.percentUsed > 80 ? 'warn' : 'accent'} />
                      <span className={`mt-1 block text-2xs ${b.overBudget ? 'text-danger' : 'text-muted'}`}>{fmtNumber(b.percentUsed || 0, 0)}%{b.overBudget ? ' · over budget' : ''}</span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      <Card title="Recent transactions" bodyClassName="p-0">
        {(data.recentTransactions || []).length === 0 ? (
          <Empty title="No recent transactions" message="Transactions you add will appear here." />
        ) : (
          <ul className="divide-y divide-line">
            {data.recentTransactions.map((t: AnyRec) => (
              <li key={t.id} className="flex items-center justify-between gap-2 px-4 py-2.5 text-sm">
                <div className="min-w-0">
                  <div className="truncate font-medium">{t.description}</div>
                  <div className="text-xs text-muted">{fmtDate(t.transactionDate)}{t.paymentMethod ? ` · ${t.paymentMethod}` : ''}</div>
                </div>
                <div className="flex shrink-0 items-center gap-2">
                  <StatusBadge value={t.type} />
                  <span className={`tabular-nums font-medium ${t.type === 'INCOME' ? 'text-ok' : 'text-danger'}`}>{fmtMoney(t.amount, cur)}</span>
                </div>
              </li>
            ))}
          </ul>
        )}
      </Card>
    </div>
  );
}

function SavingsTab({ onChanged }: { onChanged: () => void }) {
  const toast = useToast();
  const { prefs } = useAuth();
  const cur = prefs?.currency || 'BDT';
  const { data, loading, error, reload } = useApi<AnyRec[]>('/api/v1/savings-goals');
  const [target, setTarget] = useState<AnyRec | null>(null);
  const [amount, setAmount] = useState('');
  const [note, setNote] = useState('');
  const [cdate, setCdate] = useState(isoDate());
  const [saving, setSaving] = useState(false);

  const contribute = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!target || !Number(amount)) return;
    setSaving(true);
    try {
      await post(`/api/v1/savings-goals/${target.id}/contribute`, { amount: Number(amount), contributionDate: cdate || null, note: note.trim() || null });
      toast.success('Contribution added');
      setTarget(null);
      setAmount('');
      setNote('');
      await reload(true);
      onChanged();
    } catch (err) {
      toast.error(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const goals = data || [];
  return (
    <div className="space-y-4">
      {loading && !data ? (
        <Card><Skeleton rows={3} /></Card>
      ) : error && !data ? (
        <ErrorBox message={error} onRetry={() => reload()} />
      ) : goals.length === 0 ? (
        <Card><Empty title="No savings goals yet" message="Add a savings goal below and contribute to it regularly to build your fund." icon={<PiggyBank size={18} />} /></Card>
      ) : (
        <div className="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
          {goals.map((g) => {
            const pct = g.targetAmount > 0 ? Math.min(100, (Number(g.currentAmount || 0) / Number(g.targetAmount)) * 100) : 0;
            return (
              <Card
                key={g.id}
                title={<span className="truncate">{g.name}</span>}
                action={<StatusBadge value={g.status} />}
              >
                <div className="text-lg font-semibold tabular-nums text-ink">{fmtMoney(g.currentAmount || 0, cur)}</div>
                <div className="text-xs text-muted">of {fmtMoney(g.targetAmount, cur)} target{g.targetDate ? ` · by ${fmtDate(g.targetDate)}` : ''}</div>
                <Progress value={pct} className="mt-2.5" />
                <div className="mt-1 flex items-center justify-between text-xs text-muted">
                  <span>{fmtNumber(pct, 0)}% funded</span>
                  <span>Remaining {fmtMoney(Math.max(0, Number(g.targetAmount) - Number(g.currentAmount || 0)), cur)}</span>
                </div>
                {g.notes && <p className="mt-2 text-xs text-muted">{g.notes}</p>}
                <div className="mt-3 flex justify-end">
                  <button className="btn btn-primary btn-sm" onClick={() => setTarget(g)} disabled={g.status === 'COMPLETED' && false}>
                    <Plus size={13} /> Add contribution
                  </button>
                </div>
              </Card>
            );
          })}
        </div>
      )}

      <ResourceManager<AnyRec>
        resource="savings-goals"
        title="Manage savings goals"
        createLabel="Add savings goal"
        emptyTitle="No savings goals yet"
        emptyMessage="Create a goal such as Emergency Fund, Laptop or Travel."
        searchText={(g) => `${g.name} ${g.notes || ''}`}
        searchPlaceholder="Search goals…"
        defaultValues={{ status: 'ACTIVE', currentAmount: 0 }}
        onChanged={() => {
          reload(true);
          onChanged();
        }}
        fields={[
          { key: 'name', label: 'Goal name', required: true, placeholder: 'e.g. Emergency Fund' },
          { key: 'targetAmount', label: 'Target amount', type: 'number', required: true, min: 0.01, step: '0.01' },
          { key: 'currentAmount', label: 'Current amount', type: 'number', min: 0, step: '0.01', default: 0 },
          { key: 'targetDate', label: 'Target date', type: 'date' },
          {
            key: 'status',
            label: 'Status',
            type: 'select',
            options: [
              { value: 'ACTIVE', label: 'Active' },
              { value: 'COMPLETED', label: 'Completed' },
              { value: 'PAUSED', label: 'Paused' },
            ],
            default: 'ACTIVE',
          },
          { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
        ]}
        columns={[
          { key: 'name', label: 'Goal' },
          { key: 'targetAmount', label: 'Target', render: (g) => <span className="tabular-nums">{fmtMoney(g.targetAmount, cur)}</span> },
          { key: 'currentAmount', label: 'Saved', render: (g) => <span className="tabular-nums">{fmtMoney(g.currentAmount || 0, cur)}</span> },
          { key: 'targetDate', label: 'Target date', render: (g) => fmtDate(g.targetDate) },
          { key: 'status', label: 'Status', render: (g) => <StatusBadge value={g.status} /> },
        ]}
      />

      <Modal
        open={Boolean(target)}
        onClose={() => !saving && setTarget(null)}
        title={target ? `Add contribution — ${target.name}` : ''}
        footer={
          <>
            <button className="btn btn-secondary" onClick={() => setTarget(null)} disabled={saving}>Cancel</button>
            <button type="submit" form="contrib-form" className="btn btn-primary" disabled={saving || !Number(amount)}>{saving ? 'Saving…' : 'Add contribution'}</button>
          </>
        }
      >
        <form id="contrib-form" onSubmit={contribute} className="space-y-3">
          <div>
            <label className="label" htmlFor="contrib-amount">Amount ({cur}) <span className="text-danger">*</span></label>
            <input id="contrib-amount" type="number" min="0.01" step="0.01" className="input" value={amount} onChange={(e) => setAmount(e.target.value)} autoFocus />
          </div>
          <div>
            <label className="label" htmlFor="contrib-date">Date</label>
            <input id="contrib-date" type="date" className="input" value={cdate} onChange={(e) => setCdate(e.target.value)} />
          </div>
          <div>
            <label className="label" htmlFor="contrib-note">Note</label>
            <input id="contrib-note" className="input" value={note} onChange={(e) => setNote(e.target.value)} maxLength={200} placeholder="Optional" />
          </div>
        </form>
      </Modal>
    </div>
  );
}
