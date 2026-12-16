'use client';

import React, { useMemo, useState } from 'react';
import { BookOpen, Languages } from 'lucide-react';
import { useApi } from '@/lib/hooks';
import { fmtDate, fmtMinutes, isoDate } from '@/lib/format';
import { BarChart, Card, Empty, ErrorBox, PageHeader, Progress, Skeleton, Stat, StatusBadge, Tabs } from '@/components/ui';
import { FieldOption, humanizeOption, ResourceManager } from '@/components/resource-manager';

type AnyRec = Record<string, any>;
type TabKey = 'overview' | 'books' | 'reading' | 'vocab' | 'practice';

export default function EnglishPage() {
  const [tab, setTab] = useState<TabKey>('overview');
  const [version, setVersion] = useState(0);
  const bump = () => setVersion((v) => v + 1);
  const { data: books } = useApi<AnyRec[]>('/api/v1/books', [version]);
  const bookOptions: FieldOption[] = useMemo(() => (books || []).map((b) => ({ value: b.id, label: b.title })), [books]);
  const bookName = (id?: number | null) => (books || []).find((b) => b.id === id)?.title || '—';

  return (
    <div>
      <PageHeader title="English & Reading" subtitle="Grow your vocabulary, practice speaking, listening, grammar and writing, and build a reading habit with real numbers." />
      <Tabs<TabKey>
        value={tab}
        onChange={setTab}
        tabs={[
          { value: 'overview', label: 'Overview' },
          { value: 'books', label: 'Books', count: books?.length },
          { value: 'reading', label: 'Reading logs' },
          { value: 'vocab', label: 'Vocabulary' },
          { value: 'practice', label: 'Practice sessions' },
        ]}
      />
      <div className="mt-4">
        {tab === 'overview' && <OverviewTab version={version} />}
        {tab === 'books' && (
          <ResourceManager<AnyRec>
            resource="books"
            title="Books"
            createLabel="Add book"
            emptyTitle="No books yet"
            emptyMessage="Add a book you are reading or want to read to track progress."
            searchText={(b) => `${b.title} ${b.author || ''} ${b.category || ''}`}
            searchPlaceholder="Search books…"
            defaultValues={{ status: 'TO_READ', currentPage: 0 }}
            onChanged={bump}
            fields={[
              { key: 'title', label: 'Book title', required: true },
              { key: 'author', label: 'Author' },
              { key: 'category', label: 'Category', placeholder: 'Novel, Self-help, Textbook…' },
              { key: 'status', label: 'Status', type: 'select', options: humanizeOption(['TO_READ', 'READING', 'COMPLETED', 'PAUSED', 'ABANDONED']), default: 'TO_READ' },
              { key: 'totalPages', label: 'Total pages', type: 'number', min: 1 },
              { key: 'currentPage', label: 'Current page', type: 'number', min: 0, default: 0 },
              { key: 'rating', label: 'Rating (1–5)', type: 'number', min: 1, max: 5 },
              { key: 'startedAt', label: 'Started on', type: 'date' },
              { key: 'completedAt', label: 'Completed on', type: 'date' },
              { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'title', label: 'Book', render: (b) => <div><div className="font-medium">{b.title}</div>{b.author && <div className="text-xs text-muted">{b.author}</div>}</div> },
              { key: 'status', label: 'Status', render: (b) => <StatusBadge value={b.status} /> },
              {
                key: 'currentPage',
                label: 'Progress',
                render: (b) => (
                  <div className="w-32">
                    <Progress value={b.totalPages ? (Number(b.currentPage || 0) / Number(b.totalPages)) * 100 : 0} />
                    <span className="text-2xs text-muted">{b.currentPage || 0} / {b.totalPages || '?'} pages</span>
                  </div>
                ),
              },
              { key: 'rating', label: 'Rating', render: (b) => (b.rating ? `${'★'.repeat(b.rating)}${'☆'.repeat(5 - b.rating)}` : '—') },
              { key: 'startedAt', label: 'Started', render: (b) => fmtDate(b.startedAt) },
            ]}
          />
        )}
        {tab === 'reading' && (
          <ResourceManager<AnyRec>
            resource="reading-logs"
            title="Reading logs"
            createLabel="Log reading"
            emptyTitle="No reading logs yet"
            emptyMessage="Log pages read and minutes spent to track your daily reading goal."
            searchText={(l) => `${bookName(l.bookId)} ${l.notes || ''} ${l.logDate}`}
            searchPlaceholder="Search reading logs…"
            defaultValues={{ logDate: isoDate(), pagesRead: 0, minutes: 15 }}
            onChanged={bump}
            fields={[
              { key: 'bookId', label: 'Book', type: 'select', required: true, options: bookOptions },
              { key: 'logDate', label: 'Date', type: 'date', required: true, default: isoDate() },
              { key: 'pagesRead', label: 'Pages read', type: 'number', min: 0, default: 0 },
              { key: 'minutes', label: 'Minutes', type: 'number', min: 0, max: 1440, default: 15 },
              { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'logDate', label: 'Date', render: (l) => fmtDate(l.logDate) },
              { key: 'bookId', label: 'Book', render: (l) => bookName(l.bookId) },
              { key: 'pagesRead', label: 'Pages' },
              { key: 'minutes', label: 'Minutes', render: (l) => `${l.minutes || 0} min` },
              { key: 'notes', label: 'Notes', render: (l) => <span className="text-muted">{l.notes || '—'}</span> },
            ]}
          />
        )}
        {tab === 'vocab' && (
          <ResourceManager<AnyRec>
            resource="vocabulary"
            title="Vocabulary"
            createLabel="Add word"
            emptyTitle="No vocabulary words yet"
            emptyMessage="Save new words with meaning and examples. Words with a review date due today show in the overview."
            searchText={(v) => `${v.word} ${v.meaning || ''}`}
            searchPlaceholder="Search words…"
            defaultValues={{ masteryLevel: 1, learnedDate: isoDate() }}
            onChanged={bump}
            fields={[
              { key: 'word', label: 'Word', required: true, placeholder: 'e.g. resilient' },
              { key: 'pronunciation', label: 'Pronunciation', placeholder: '/rɪˈzɪliənt/' },
              { key: 'meaning', label: 'Meaning', required: true, type: 'textarea', rows: 2 },
              { key: 'exampleSentence', label: 'Example sentence', type: 'textarea', rows: 2 },
              { key: 'masteryLevel', label: 'Mastery (1–5)', type: 'number', min: 1, max: 5, default: 1 },
              { key: 'learnedDate', label: 'Learned on', type: 'date' },
              { key: 'reviewDate', label: 'Review date', type: 'date' },
              { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'word', label: 'Word', render: (v) => <div><div className="font-medium">{v.word}</div>{v.pronunciation && <div className="text-xs text-muted">{v.pronunciation}</div>}</div> },
              { key: 'meaning', label: 'Meaning', render: (v) => <span className="text-muted">{v.meaning}</span> },
              { key: 'masteryLevel', label: 'Mastery', render: (v) => `${v.masteryLevel || 1}/5` },
              { key: 'reviewDate', label: 'Review', render: (v) => fmtDate(v.reviewDate) },
              { key: 'learnedDate', label: 'Learned', render: (v) => fmtDate(v.learnedDate) },
            ]}
          />
        )}
        {tab === 'practice' && (
          <ResourceManager<AnyRec>
            resource="practice-sessions"
            title="Practice sessions"
            createLabel="Log practice"
            emptyTitle="No practice sessions yet"
            emptyMessage="Practice speaking, listening, grammar or writing and log your time."
            searchText={(p) => `${p.title} ${p.practiceType || ''} ${p.resource || ''}`}
            searchPlaceholder="Search practice…"
            defaultValues={{ practiceType: 'SPEAKING', sessionDate: isoDate(), durationMinutes: 15, completed: true }}
            onChanged={bump}
            fields={[
              { key: 'practiceType', label: 'Practice type', type: 'select', required: true, options: humanizeOption(['SPEAKING', 'LISTENING', 'GRAMMAR', 'WRITING', 'VOCABULARY', 'OTHER']), default: 'SPEAKING' },
              { key: 'title', label: 'Title', required: true, placeholder: 'e.g. Shadowing BBC news' },
              { key: 'resource', label: 'Resource', placeholder: 'YouTube video, app, book…' },
              { key: 'sessionDate', label: 'Date', type: 'date', required: true },
              { key: 'durationMinutes', label: 'Duration (minutes)', type: 'number', required: true, min: 1, max: 1440, default: 15 },
              { key: 'score', label: 'Self-score (0–100)', type: 'number', min: 0, max: 100 },
              { key: 'completed', label: 'Completed', type: 'checkbox', default: true },
              { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'sessionDate', label: 'Date', render: (p) => fmtDate(p.sessionDate) },
              { key: 'practiceType', label: 'Type', render: (p) => <StatusBadge value={p.practiceType} /> },
              { key: 'title', label: 'Session' },
              { key: 'durationMinutes', label: 'Duration', render: (p) => `${p.durationMinutes} min` },
              { key: 'score', label: 'Score', render: (p) => (p.score != null ? `${p.score}/100` : '—') },
              { key: 'completed', label: 'Status', render: (p) => <StatusBadge value={p.completed ? 'COMPLETED' : 'PENDING'} /> },
            ]}
          />
        )}
      </div>
    </div>
  );
}

function OverviewTab({ version }: { version: number }) {
  const { data, loading, error, reload } = useApi<AnyRec>('/api/v1/english/overview', [version]);
  if (loading && !data) return <Card><Skeleton rows={4} /></Card>;
  if (error && !data) return <ErrorBox message={error} onRetry={() => reload()} />;
  if (!data) return null;
  const byType: Record<string, number> = data.practiceMinutesByType || {};
  const practiceData = Object.entries(byType).map(([k, v]) => ({ label: k.slice(0, 3).toLowerCase().replace(/^\w/, (c) => c.toUpperCase()), value: Number(v) || 0 }));
  const readingPct = Math.min(100, ((data.readingMinutesToday || 0) / Math.max(1, data.readingGoalMinutesPerDay || 20)) * 100);
  const bookPct = Math.min(100, ((data.booksCompletedThisMonth || 0) / Math.max(1, data.readingGoalBooksPerMonth || 1)) * 100);

  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Reading today" value={`${data.readingMinutesToday || 0} min`} hint={`Daily goal ${data.readingGoalMinutesPerDay || 20} min`} icon={<BookOpen size={15} />} tone={readingPct >= 100 ? 'accent' : 'default'} />
        <Stat label="Books completed this month" value={`${data.booksCompletedThisMonth || 0} / ${data.readingGoalBooksPerMonth || 1}`} hint="Monthly reading goal" />
        <Stat label="Vocabulary words" value={data.vocabTotal ?? 0} hint={`${data.vocabMastered ?? 0} mastered · ${data.vocabDueToday ?? 0} due review`} icon={<Languages size={15} />} />
        <Stat label="Practice (30 days)" value={fmtMinutes(data.practiceMinutes30d || 0)} hint="Speaking, listening, grammar, writing" />
      </div>

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <Card title="Today's reading goal">
          <div className="text-2xl font-semibold tabular-nums">{data.readingMinutesToday || 0} <span className="text-sm font-normal text-muted">/ {data.readingGoalMinutesPerDay || 20} min</span></div>
          <Progress value={readingPct} className="mt-2" />
          <p className="mt-2 text-xs text-muted">{data.readingMinutesThisMonth || 0} minutes and {data.pagesThisMonth || 0} pages read this month.</p>
          <div className="mt-4 border-t border-line pt-3">
            <div className="flex items-center justify-between text-xs text-muted">
              <span>Books this month</span>
              <span className="tabular-nums text-ink font-medium">{data.booksCompletedThisMonth || 0} / {data.readingGoalBooksPerMonth || 1}</span>
            </div>
            <Progress value={bookPct} className="mt-1.5" tone={bookPct >= 100 ? 'accent' : 'warn'} />
          </div>
        </Card>

        <Card title="Library">
          <div className="grid grid-cols-3 gap-2 text-center">
            <div className="rounded border border-line bg-canvas/50 px-2 py-2.5">
              <div className="text-lg font-semibold tabular-nums">{data.booksReading ?? 0}</div>
              <div className="text-2xs text-muted">Reading</div>
            </div>
            <div className="rounded border border-line bg-canvas/50 px-2 py-2.5">
              <div className="text-lg font-semibold tabular-nums">{data.booksCompleted ?? 0}</div>
              <div className="text-2xs text-muted">Completed</div>
            </div>
            <div className="rounded border border-line bg-canvas/50 px-2 py-2.5">
              <div className="text-lg font-semibold tabular-nums">{data.booksToRead ?? 0}</div>
              <div className="text-2xs text-muted">To read</div>
            </div>
          </div>
          <p className="mt-3 text-xs text-muted">Vocabulary: {data.vocabTotal ?? 0} words saved, {data.vocabMastered ?? 0} at mastery level 4–5, {data.vocabDueToday ?? 0} due for review today.</p>
        </Card>

        <Card title="Practice minutes by type (30 days)">
          {practiceData.length === 0 ? (
            <Empty title="No practice data" message="Log practice sessions to see the breakdown." />
          ) : (
            <BarChart data={practiceData} format={(v) => `${v} min`} />
          )}
        </Card>
      </div>
    </div>
  );
}
