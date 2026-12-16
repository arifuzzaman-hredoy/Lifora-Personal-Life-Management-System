'use client';

import React, { useState } from 'react';
import { Award, BookHeart, Target, TrendingUp } from 'lucide-react';
import { errorMessage, patch } from '@/lib/api';
import { useApi } from '@/lib/hooks';
import { useToast } from '@/lib/toast';
import { fmtDate, fmtNumber, isoDate } from '@/lib/format';
import { Card, Empty, ErrorBox, Modal, PageHeader, Progress, Skeleton, Stat, StatusBadge, Tabs } from '@/components/ui';
import { ResourceManager, humanizeOption } from '@/components/resource-manager';

type AnyRec = Record<string, any>;
type TabKey = 'overview' | 'goals' | 'journal' | 'assessments' | 'achievements';

export default function PersonalPage() {
  const [tab, setTab] = useState<TabKey>('overview');
  const [version, setVersion] = useState(0);
  const bump = () => setVersion((v) => v + 1);
  return (
    <div>
      <PageHeader title="Personal Development" subtitle="Turn intentions into measurable goals, reflect through journaling, assess your growth and celebrate achievements." />
      <Tabs<TabKey>
        value={tab}
        onChange={setTab}
        tabs={[
          { value: 'overview', label: 'Overview' },
          { value: 'goals', label: 'Goals' },
          { value: 'journal', label: 'Journal' },
          { value: 'assessments', label: 'Self-assessments' },
          { value: 'achievements', label: 'Achievements' },
        ]}
      />
      <div className="mt-4">
        {tab === 'overview' && <OverviewTab version={version} />}
        {tab === 'goals' && <GoalsTab onChanged={bump} />}
        {tab === 'journal' && (
          <ResourceManager<AnyRec>
            resource="journal-entries"
            title="Journal"
            createLabel="New journal entry"
            emptyTitle="No journal entries yet"
            emptyMessage="Write a short reflection about your day — mood, energy, gratitude, wins and challenges."
            searchText={(j) => `${j.title || ''} ${j.content || ''} ${j.entryDate}`}
            searchPlaceholder="Search journal…"
            defaultValues={{ entryDate: isoDate(), mood: 3, energy: 3 }}
            onChanged={bump}
            fields={[
              { key: 'entryDate', label: 'Date', type: 'date', required: true, default: isoDate() },
              { key: 'title', label: 'Title', placeholder: 'e.g. A productive Tuesday' },
              { key: 'mood', label: 'Mood (1–5)', type: 'number', min: 1, max: 5, default: 3 },
              { key: 'energy', label: 'Energy (1–5)', type: 'number', min: 1, max: 5, default: 3 },
              { key: 'content', label: 'Reflection', type: 'textarea', rows: 4, required: true, placeholder: 'What happened today? What did you learn?' },
              { key: 'gratitude', label: 'Gratitude', type: 'textarea', rows: 2, placeholder: 'What are you thankful for?' },
              { key: 'wins', label: 'Wins', type: 'textarea', rows: 2, placeholder: 'What went well?' },
              { key: 'challenges', label: 'Challenges', type: 'textarea', rows: 2, placeholder: 'What was difficult?' },
            ]}
            columns={[
              { key: 'entryDate', label: 'Date', render: (j) => fmtDate(j.entryDate) },
              { key: 'title', label: 'Entry', render: (j) => <div><div className="font-medium">{j.title || 'Journal entry'}</div><div className="line-clamp-1 text-xs text-muted">{j.content}</div></div> },
              { key: 'mood', label: 'Mood', render: (j) => `${j.mood || '—'}/5` },
              { key: 'energy', label: 'Energy', render: (j) => `${j.energy || '—'}/5` },
            ]}
          />
        )}
        {tab === 'assessments' && (
          <ResourceManager<AnyRec>
            resource="self-assessments"
            title="Self-assessments"
            createLabel="New assessment"
            emptyTitle="No self-assessments yet"
            emptyMessage="Rate yourself from 1 to 10 on key personal qualities and write a small improvement plan."
            searchText={(s) => `${s.assessmentDate} ${s.reflection || ''} ${s.improvementPlan || ''}`}
            searchPlaceholder="Search assessments…"
            defaultValues={{ assessmentDate: isoDate(), discipline: 5, confidence: 5, emotionalControl: 5, communication: 5, responsibility: 5 }}
            onChanged={bump}
            fields={[
              { key: 'assessmentDate', label: 'Assessment date', type: 'date', required: true, default: isoDate() },
              { key: 'discipline', label: 'Discipline (1–10)', type: 'number', min: 1, max: 10, default: 5 },
              { key: 'confidence', label: 'Confidence (1–10)', type: 'number', min: 1, max: 10, default: 5 },
              { key: 'emotionalControl', label: 'Emotional control (1–10)', type: 'number', min: 1, max: 10, default: 5 },
              { key: 'communication', label: 'Communication (1–10)', type: 'number', min: 1, max: 10, default: 5 },
              { key: 'responsibility', label: 'Responsibility (1–10)', type: 'number', min: 1, max: 10, default: 5 },
              { key: 'reflection', label: 'Reflection', type: 'textarea', rows: 3 },
              { key: 'improvementPlan', label: 'Improvement plan', type: 'textarea', rows: 3 },
            ]}
            columns={[
              { key: 'assessmentDate', label: 'Date', render: (s) => fmtDate(s.assessmentDate) },
              { key: 'discipline', label: 'Discipline' },
              { key: 'confidence', label: 'Confidence' },
              { key: 'emotionalControl', label: 'Emotional control' },
              { key: 'communication', label: 'Communication' },
              { key: 'responsibility', label: 'Responsibility' },
            ]}
          />
        )}
        {tab === 'achievements' && (
          <ResourceManager<AnyRec>
            resource="achievements"
            title="Achievements"
            createLabel="Add achievement"
            emptyTitle="No achievements recorded"
            emptyMessage="Record milestones and wins — big or small — to look back on your progress."
            searchText={(a) => `${a.title} ${a.description || ''} ${a.category || ''}`}
            searchPlaceholder="Search achievements…"
            defaultValues={{ achievementDate: isoDate() }}
            onChanged={bump}
            fields={[
              { key: 'title', label: 'Achievement', required: true, placeholder: 'e.g. Completed first full-stack project' },
              { key: 'achievementDate', label: 'Date', type: 'date', default: isoDate() },
              { key: 'category', label: 'Category', placeholder: 'Academic, Career, Personal…' },
              { key: 'description', label: 'Description', type: 'textarea', rows: 3 },
            ]}
            columns={[
              { key: 'title', label: 'Achievement' },
              { key: 'category', label: 'Category' },
              { key: 'achievementDate', label: 'Date', render: (a) => fmtDate(a.achievementDate) },
            ]}
          />
        )}
      </div>
    </div>
  );
}

function OverviewTab({ version }: { version: number }) {
  const { data, loading, error, reload } = useApi<AnyRec>('/api/v1/personal-development/overview', [version]);
  if (loading && !data) return <Card><Skeleton rows={4} /></Card>;
  if (error && !data) return <ErrorBox message={error} onRetry={() => reload()} />;
  if (!data) return null;
  const scores: Record<string, number> = data.avgScores || {};
  const scoreLabels: Record<string, string> = {
    discipline: 'Discipline',
    confidence: 'Confidence',
    emotionalControl: 'Emotional control',
    communication: 'Communication',
    responsibility: 'Responsibility',
  };
  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Active goals" value={data.activeGoals ?? 0} icon={<Target size={15} />} />
        <Stat label="Journal entries" value={data.journalTotal ?? 0} hint={`${data.journalLast30Days ?? 0} in the last 30 days`} icon={<BookHeart size={15} />} />
        <Stat label="Average mood (30d)" value={data.avgMood30d != null ? `${data.avgMood30d}/5` : '—'} hint={data.avgEnergy30d != null ? `Energy ${data.avgEnergy30d}/5` : 'No recent journal'} icon={<TrendingUp size={15} />} />
        <Stat label="Achievements" value={data.achievementsCount ?? 0} icon={<Award size={15} />} />
      </div>
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <Card title="Growth areas — average of last 5 assessments">
          {data.latestAssessment ? (
            <ul className="space-y-2.5">
              {Object.entries(scoreLabels).map(([key, label]) => (
                <li key={key}>
                  <div className="flex items-center justify-between text-xs">
                    <span className="font-medium text-ink">{label}</span>
                    <span className="tabular-nums text-muted">{fmtNumber(scores[key] ?? 0, 1)} / 10</span>
                  </div>
                  <Progress value={((scores[key] ?? 0) / 10) * 100} className="mt-1" />
                </li>
              ))}
            </ul>
          ) : (
            <Empty title="No self-assessments yet" message="Complete a self-assessment to see your growth areas." icon={<TrendingUp size={18} />} />
          )}
        </Card>
        <Card title="Latest reflection">
          {data.latestAssessment ? (
            <div className="space-y-2 text-sm">
              <div className="text-xs text-muted">Assessed on {fmtDate(data.latestAssessment.assessmentDate)}</div>
              <div>
                <div className="text-xs font-semibold uppercase tracking-wide text-subtle">Reflection</div>
                <p className="mt-0.5 whitespace-pre-wrap text-ink">{data.latestAssessment.reflection || 'No reflection written.'}</p>
              </div>
              <div>
                <div className="text-xs font-semibold uppercase tracking-wide text-subtle">Improvement plan</div>
                <p className="mt-0.5 whitespace-pre-wrap text-ink">{data.latestAssessment.improvementPlan || 'No improvement plan yet.'}</p>
              </div>
            </div>
          ) : (
            <Empty title="Nothing to reflect on yet" message="Your latest self-assessment reflection will appear here." />
          )}
        </Card>
      </div>
    </div>
  );
}

function GoalsTab({ onChanged }: { onChanged: () => void }) {
  const toast = useToast();
  const [progressGoal, setProgressGoal] = useState<AnyRec | null>(null);
  const [value, setValue] = useState('');
  const [saving, setSaving] = useState(false);
  const [refreshKey, setRefreshKey] = useState(0);

  const saveProgress = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!progressGoal || value === '') return;
    setSaving(true);
    try {
      const updated = await patch<AnyRec>(`/api/v1/goals/${progressGoal.id}/progress`, { currentValue: Number(value) });
      toast.success(updated.status === 'COMPLETED' ? 'Goal completed! 🎉' : 'Progress updated');
      setProgressGoal(null);
      setRefreshKey((k) => k + 1);
      onChanged();
    } catch (err) {
      toast.error(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-3">
      <ResourceManager<AnyRec>
        resource="goals"
        title="Goals"
        createLabel="Add goal"
        refreshKey={refreshKey}
        emptyTitle="No goals yet"
        emptyMessage="Create a goal like “Read 12 books” or “Save 50,000 BDT” and track progress toward it."
        searchText={(g) => `${g.title} ${g.category || ''} ${g.description || ''}`}
        searchPlaceholder="Search goals…"
        defaultValues={{ status: 'ACTIVE', currentValue: 0, unit: '%', startDate: isoDate() }}
        onChanged={() => {
          setRefreshKey((k) => k + 1);
          onChanged();
        }}
        rowActions={(g) => (
          <button
            className="btn btn-secondary btn-sm"
            onClick={() => {
              setProgressGoal(g);
              setValue(String(g.currentValue ?? 0));
            }}
            title="Update progress"
          >
            Update progress
          </button>
        )}
        fields={[
          { key: 'title', label: 'Goal title', required: true, placeholder: 'e.g. Read 12 books' },
          { key: 'category', label: 'Category', placeholder: 'Learning, Health, Finance…' },
          { key: 'targetValue', label: 'Target value', type: 'number', required: true, min: 0.01, step: 'any', default: 100 },
          { key: 'currentValue', label: 'Current value', type: 'number', min: 0, step: 'any', default: 0 },
          { key: 'unit', label: 'Unit', placeholder: '%, books, BDT, kg…', default: '%' },
          { key: 'status', label: 'Status', type: 'select', options: humanizeOption(['ACTIVE', 'COMPLETED', 'PAUSED', 'ABANDONED']), default: 'ACTIVE' },
          { key: 'startDate', label: 'Start date', type: 'date' },
          { key: 'targetDate', label: 'Target date', type: 'date' },
          { key: 'description', label: 'Description', type: 'textarea', rows: 2 },
        ]}
        columns={[
          { key: 'title', label: 'Goal', render: (g) => <div><div className="font-medium">{g.title}</div><div className="text-xs text-muted">{g.category || 'General'}{g.targetDate ? ` · by ${fmtDate(g.targetDate)}` : ''}</div></div> },
          {
            key: 'currentValue',
            label: 'Progress',
            render: (g) => {
              const pct = g.targetValue > 0 ? Math.min(100, (Number(g.currentValue || 0) / Number(g.targetValue)) * 100) : 0;
              return (
                <div className="w-36">
                  <Progress value={pct} tone={g.status === 'COMPLETED' ? 'accent' : undefined} />
                  <span className="text-2xs text-muted">{fmtNumber(g.currentValue)} / {fmtNumber(g.targetValue)} {g.unit || ''}</span>
                </div>
              );
            },
          },
          { key: 'status', label: 'Status', render: (g) => <StatusBadge value={g.status} /> },
        ]}
      />
      <Modal
        open={Boolean(progressGoal)}
        onClose={() => !saving && setProgressGoal(null)}
        title={progressGoal ? `Update progress — ${progressGoal.title}` : ''}
        size="sm"
        footer={
          <>
            <button className="btn btn-secondary" onClick={() => setProgressGoal(null)} disabled={saving}>Cancel</button>
            <button type="submit" form="goal-progress-form" className="btn btn-primary" disabled={saving || value === ''}>{saving ? 'Saving…' : 'Save progress'}</button>
          </>
        }
      >
        {progressGoal && (
          <form id="goal-progress-form" onSubmit={saveProgress} className="space-y-3">
            <div className="text-xs text-muted">
              Target: {fmtNumber(progressGoal.targetValue)} {progressGoal.unit || ''}. Reaching the target marks the goal as Completed.
            </div>
            <div>
              <label className="label" htmlFor="goal-current">Current value</label>
              <input id="goal-current" type="number" step="any" min={0} className="input" value={value} onChange={(e) => setValue(e.target.value)} autoFocus />
            </div>
            <input
              type="range"
              min={0}
              max={Number(progressGoal.targetValue) || 100}
              step={Number(progressGoal.targetValue) > 100 ? 1 : 0.5}
              value={Number(value) || 0}
              onChange={(e) => setValue(e.target.value)}
              className="w-full accent-[#0f5f57]"
              aria-label="Progress slider"
            />
          </form>
        )}
      </Modal>
    </div>
  );
}
