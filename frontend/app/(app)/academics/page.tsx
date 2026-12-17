'use client';

import React, { useMemo, useState } from 'react';
import { GraduationCap } from 'lucide-react';
import { useApi } from '@/lib/hooks';
import { fmtDate, fmtMinutes, fmtTime12, isoDate } from '@/lib/format';
import { Card, Empty, ErrorBox, PageHeader, Progress, Skeleton, Stat, StatusBadge, Tabs } from '@/components/ui';
import { FieldOption, ResourceManager } from '@/components/resource-manager';

type AnyRec = Record<string, any>;
type TabKey = 'overview' | 'subjects' | 'chapters' | 'assignments' | 'exams' | 'sessions' | 'plans';

export default function AcademicsPage() {
  const [tab, setTab] = useState<TabKey>('overview');
  const [version, setVersion] = useState(0);
  const bump = () => setVersion((v) => v + 1);
  const { data: subjects } = useApi<AnyRec[]>('/api/v1/subjects', [version]);
  const { data: chapters } = useApi<AnyRec[]>('/api/v1/chapters', [version]);
  const subjectOptions: FieldOption[] = useMemo(() => (subjects || []).map((s) => ({ value: s.id, label: s.name })), [subjects]);
  const chapterOptions: FieldOption[] = useMemo(() => (chapters || []).map((c) => ({ value: c.id, label: c.title })), [chapters]);
  const subjectName = (id?: number | null) => (subjects || []).find((s) => s.id === id)?.name || '—';

  return (
    <div>
      <PageHeader
        title="Academic Management"
        subtitle="Organize subjects, chapters, assignments, exams, study sessions and study plans — and see exactly where you stand."
      />
      <Tabs<TabKey>
        value={tab}
        onChange={setTab}
        tabs={[
          { value: 'overview', label: 'Overview' },
          { value: 'subjects', label: 'Subjects', count: subjects?.length },
          { value: 'chapters', label: 'Chapters', count: chapters?.length },
          { value: 'assignments', label: 'Assignments' },
          { value: 'exams', label: 'Exams' },
          { value: 'sessions', label: 'Study sessions' },
          { value: 'plans', label: 'Study plans' },
        ]}
      />
      <div className="mt-4">
        {tab === 'overview' && <OverviewTab version={version} />}
        {tab === 'subjects' && (
          <ResourceManager<AnyRec>
            resource="subjects"
            title="Subjects"
            createLabel="Add subject"
            emptyTitle="No subjects yet"
            emptyMessage="Add the courses or subjects you are studying this term."
            searchText={(s) => `${s.name} ${s.code || ''} ${s.institution || ''} ${s.teacher || ''}`}
            searchPlaceholder="Search subjects…"
            defaultValues={{ active: true }}
            onChanged={bump}
            fields={[
              { key: 'name', label: 'Subject name', required: true, placeholder: 'e.g. Data Structures' },
              { key: 'code', label: 'Course code', placeholder: 'e.g. CSE-2201' },
              { key: 'institution', label: 'Institution' },
              { key: 'semester', label: 'Semester / term', placeholder: 'e.g. Fall 2026' },
              { key: 'credit', label: 'Credit hours', type: 'number', min: 0, step: '0.5' },
              { key: 'teacher', label: 'Teacher' },
              { key: 'targetGrade', label: 'Target grade', placeholder: 'e.g. A+' },
              { key: 'active', label: 'Active this term', type: 'checkbox', default: true },
            ]}
            columns={[
              { key: 'name', label: 'Subject' },
              { key: 'code', label: 'Code' },
              { key: 'semester', label: 'Semester' },
              { key: 'credit', label: 'Credit' },
              { key: 'targetGrade', label: 'Target', render: (s) => s.targetGrade || '—' },
              { key: 'active', label: 'Status', render: (s) => <StatusBadge value={s.active ? 'ACTIVE' : 'PAUSED'} /> },
            ]}
          />
        )}
        {tab === 'chapters' && (
          <ResourceManager<AnyRec>
            resource="chapters"
            title="Chapters"
            createLabel="Add chapter"
            emptyTitle="No chapters yet"
            emptyMessage="Break each subject into chapters with an estimated study time to track syllabus coverage."
            searchText={(c) => `${c.title} ${subjectName(c.subjectId)} ${c.status || ''}`}
            searchPlaceholder="Search chapters…"
            defaultValues={{ status: 'NOT_STARTED', difficulty: 'MEDIUM' }}
            onChanged={bump}
            fields={[
              { key: 'subjectId', label: 'Subject', type: 'select', required: true, options: subjectOptions },
              { key: 'title', label: 'Chapter title', required: true },
              { key: 'chapterNumber', label: 'Chapter number', type: 'number', min: 0 },
              { key: 'estimatedHours', label: 'Estimated hours', type: 'number', min: 0, step: '0.5' },
              {
                key: 'status',
                label: 'Status',
                type: 'select',
                options: ['NOT_STARTED', 'IN_PROGRESS', 'COMPLETED', 'NEEDS_REVIEW'].map((v) => ({ value: v, label: v.replace(/_/g, ' ').toLowerCase().replace(/\b\w/g, (c) => c.toUpperCase()) })),
                default: 'NOT_STARTED',
              },
              {
                key: 'difficulty',
                label: 'Difficulty',
                type: 'select',
                options: [
                  { value: 'EASY', label: 'Easy' },
                  { value: 'MEDIUM', label: 'Medium' },
                  { value: 'HARD', label: 'Hard' },
                ],
                default: 'MEDIUM',
              },
              { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'chapterNumber', label: '#', render: (c) => c.chapterNumber ?? '—' },
              { key: 'title', label: 'Chapter' },
              { key: 'subjectId', label: 'Subject', render: (c) => subjectName(c.subjectId) },
              { key: 'status', label: 'Status', render: (c) => <StatusBadge value={c.status} /> },
              { key: 'difficulty', label: 'Difficulty', render: (c) => <StatusBadge value={c.difficulty} /> },
              { key: 'estimatedHours', label: 'Est. hours', render: (c) => c.estimatedHours ?? '—' },
            ]}
          />
        )}
        {tab === 'assignments' && (
          <ResourceManager<AnyRec>
            resource="assignments"
            title="Assignments"
            createLabel="Add assignment"
            emptyTitle="No assignments yet"
            emptyMessage="Track coursework deadlines, submission status and grades."
            searchText={(a) => `${a.title} ${subjectName(a.subjectId)} ${a.status || ''}`}
            searchPlaceholder="Search assignments…"
            defaultValues={{ status: 'TODO', dueDate: isoDate(), reminderMinutes: 60 }}
            onChanged={bump}
            fields={[
              { key: 'title', label: 'Assignment title', required: true },
              { key: 'subjectId', label: 'Subject', type: 'select', options: subjectOptions },
              { key: 'dueDate', label: 'Due date', type: 'date' },
              { key: 'dueTime', label: 'Due time', type: 'time' },
              {
                key: 'status',
                label: 'Status',
                type: 'select',
                options: ['TODO', 'IN_PROGRESS', 'SUBMITTED', 'GRADED'].map((v) => ({ value: v, label: v.replace(/_/g, ' ').toLowerCase().replace(/\b\w/g, (c) => c.toUpperCase()) })),
                default: 'TODO',
              },
              { key: 'weight', label: 'Weight (%)', type: 'number', min: 0, max: 100, step: '0.1' },
              { key: 'grade', label: 'Grade received' },
              { key: 'reminderMinutes', label: 'Reminder (min before due)', type: 'number', min: 0, max: 10080 },
              { key: 'description', label: 'Description', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'title', label: 'Assignment' },
              { key: 'subjectId', label: 'Subject', render: (a) => subjectName(a.subjectId) },
              { key: 'dueDate', label: 'Due', render: (a) => `${fmtDate(a.dueDate)}${a.dueTime ? ` ${fmtTime12(a.dueTime)}` : ''}` },
              { key: 'status', label: 'Status', render: (a) => <StatusBadge value={a.status} /> },
              { key: 'weight', label: 'Weight', render: (a) => (a.weight != null ? `${a.weight}%` : '—') },
              { key: 'grade', label: 'Grade', render: (a) => a.grade || '—' },
            ]}
          />
        )}
        {tab === 'exams' && (
          <ResourceManager<AnyRec>
            resource="exams"
            title="Exams"
            createLabel="Add exam"
            emptyTitle="No exams scheduled"
            emptyMessage="Add exam dates and syllabus to get countdowns and reminders."
            searchText={(e) => `${e.title} ${subjectName(e.subjectId)} ${e.location || ''}`}
            searchPlaceholder="Search exams…"
            defaultValues={{ status: 'UPCOMING', examDate: isoDate() }}
            onChanged={bump}
            fields={[
              { key: 'title', label: 'Exam title', required: true },
              { key: 'subjectId', label: 'Subject', type: 'select', options: subjectOptions },
              { key: 'examDate', label: 'Exam date', type: 'date', required: true },
              { key: 'startTime', label: 'Start time', type: 'time' },
              { key: 'durationMinutes', label: 'Duration (minutes)', type: 'number', min: 0, max: 1440 },
              { key: 'location', label: 'Location / room' },
              {
                key: 'status',
                label: 'Status',
                type: 'select',
                options: ['UPCOMING', 'COMPLETED', 'CANCELLED'].map((v) => ({ value: v, label: v.charAt(0) + v.slice(1).toLowerCase() })),
                default: 'UPCOMING',
              },
              { key: 'score', label: 'Score', type: 'number', min: 0, step: '0.01' },
              { key: 'totalMarks', label: 'Total marks', type: 'number', min: 0, step: '0.01' },
              { key: 'syllabus', label: 'Syllabus / topics', type: 'textarea', rows: 3, full: true },
            ]}
            columns={[
              { key: 'title', label: 'Exam' },
              { key: 'subjectId', label: 'Subject', render: (e) => subjectName(e.subjectId) },
              { key: 'examDate', label: 'Date', render: (e) => fmtDate(e.examDate) },
              { key: 'startTime', label: 'Time', render: (e) => fmtTime12(e.startTime) || '—' },
              { key: 'status', label: 'Status', render: (e) => <StatusBadge value={e.status} /> },
              { key: 'score', label: 'Result', render: (e) => (e.score != null ? `${e.score}${e.totalMarks ? ` / ${e.totalMarks}` : ''}` : '—') },
            ]}
          />
        )}
        {tab === 'sessions' && (
          <ResourceManager<AnyRec>
            resource="study-sessions"
            title="Study sessions"
            createLabel="Log study session"
            emptyTitle="No study sessions yet"
            emptyMessage="Log what and how long you studied to track your study minutes."
            searchText={(s) => `${s.title || ''} ${subjectName(s.subjectId)} ${s.notes || ''}`}
            searchPlaceholder="Search sessions…"
            defaultValues={{ sessionDate: isoDate(), durationMinutes: 45, completed: true }}
            onChanged={bump}
            fields={[
              { key: 'title', label: 'Topic / title', placeholder: 'e.g. Linked lists practice' },
              { key: 'subjectId', label: 'Subject', type: 'select', options: subjectOptions },
              { key: 'chapterId', label: 'Chapter', type: 'select', options: chapterOptions },
              { key: 'sessionDate', label: 'Date', type: 'date', required: true },
              { key: 'startTime', label: 'Start time', type: 'time' },
              { key: 'durationMinutes', label: 'Duration (minutes)', type: 'number', required: true, min: 1, max: 1440, default: 45 },
              { key: 'focusScore', label: 'Focus (1–5)', type: 'number', min: 1, max: 5 },
              { key: 'completed', label: 'Completed', type: 'checkbox', default: true },
              { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'sessionDate', label: 'Date', render: (s) => fmtDate(s.sessionDate) },
              { key: 'title', label: 'Topic', render: (s) => s.title || 'Study session' },
              { key: 'subjectId', label: 'Subject', render: (s) => subjectName(s.subjectId) },
              { key: 'durationMinutes', label: 'Duration', render: (s) => fmtMinutes(s.durationMinutes) },
              { key: 'focusScore', label: 'Focus', render: (s) => (s.focusScore ? `${s.focusScore}/5` : '—') },
              { key: 'completed', label: 'Status', render: (s) => <StatusBadge value={s.completed ? 'COMPLETED' : 'PENDING'} /> },
            ]}
          />
        )}
        {tab === 'plans' && (
          <ResourceManager<AnyRec>
            resource="study-plans"
            title="Study plans"
            createLabel="Add study plan"
            emptyTitle="No study plans yet"
            emptyMessage="Plan how many minutes per day you want to study for a subject before a target date."
            searchText={(p) => `${p.title} ${subjectName(p.subjectId)} ${p.focusAreas || ''}`}
            searchPlaceholder="Search plans…"
            defaultValues={{ active: true, dailyMinutes: 60 }}
            onChanged={bump}
            fields={[
              { key: 'title', label: 'Plan title', required: true, placeholder: 'e.g. Midterm preparation' },
              { key: 'subjectId', label: 'Subject', type: 'select', options: subjectOptions },
              { key: 'targetDate', label: 'Target date', type: 'date' },
              { key: 'dailyMinutes', label: 'Daily minutes', type: 'number', min: 1, max: 1440, default: 60 },
              { key: 'focusAreas', label: 'Focus areas', placeholder: 'e.g. Trees, Graphs, DP' },
              { key: 'active', label: 'Active', type: 'checkbox', default: true },
            ]}
            columns={[
              { key: 'title', label: 'Plan' },
              { key: 'subjectId', label: 'Subject', render: (p) => subjectName(p.subjectId) },
              { key: 'targetDate', label: 'Target date', render: (p) => fmtDate(p.targetDate) },
              { key: 'dailyMinutes', label: 'Daily', render: (p) => `${p.dailyMinutes} min` },
              { key: 'active', label: 'Status', render: (p) => <StatusBadge value={p.active ? 'ACTIVE' : 'PAUSED'} /> },
            ]}
          />
        )}
      </div>
    </div>
  );
}

function OverviewTab({ version }: { version: number }) {
  const { data, loading, error, reload } = useApi<AnyRec>('/api/v1/academics/overview', [version]);
  if (loading && !data) return <Card><Skeleton rows={5} /></Card>;
  if (error && !data) return <ErrorBox message={error} onRetry={() => reload()} />;
  if (!data) return null;
  const subjects: AnyRec[] = data.subjects || [];
  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Study time (7 days)" value={fmtMinutes(data.studyMinutes7d || 0)} hint={`${data.sessions7d || 0} sessions`} />
        <Stat label="Study time (30 days)" value={fmtMinutes(data.studyMinutes30d || 0)} />
        <Stat label="Subjects" value={subjects.length} />
        <Stat label="Upcoming exams" value={(data.upcomingExams || []).length} tone={(data.upcomingExams || []).length ? 'warn' : 'default'} />
      </div>
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <Card title="Subject progress" bodyClassName="p-0">
          {subjects.length === 0 ? (
            <Empty title="No subjects yet" message="Add subjects and chapters to see syllabus coverage." icon={<GraduationCap size={18} />} />
          ) : (
            <ul className="divide-y divide-line">
              {subjects.map((s) => (
                <li key={s.subject.id} className="px-4 py-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="min-w-0">
                      <div className="truncate text-sm font-medium">{s.subject.name}</div>
                      <div className="text-xs text-muted">{[s.subject.code, s.subject.semester, s.subject.teacher].filter(Boolean).join(' · ') || 'No details'}</div>
                    </div>
                    <span className="shrink-0 text-sm font-semibold tabular-nums">{Math.round(s.progressPercent || 0)}%</span>
                  </div>
                  <Progress value={s.progressPercent || 0} className="mt-2" />
                  <div className="mt-1 flex flex-wrap justify-between gap-2 text-2xs text-muted">
                    <span>{`${s.chaptersCompleted} of ${s.chaptersTotal} chapters done${s.chaptersInProgress ? ` · ${s.chaptersInProgress} in progress` : ''}`}</span>
                    <span>{`${s.completedHours ?? 0} / ${s.estimatedHours ?? 0} est. hours`}</span>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </Card>
        <div className="space-y-4">
          <Card title="Upcoming exams" bodyClassName="p-0">
            {(data.upcomingExams || []).length === 0 ? (
              <Empty title="No upcoming exams" message="Add exams to see countdowns here." />
            ) : (
              <ul className="divide-y divide-line">
                {data.upcomingExams.map((e: AnyRec) => (
                  <li key={e.exam.id} className="flex items-center justify-between gap-2 px-4 py-2.5">
                    <div className="min-w-0">
                      <div className="truncate text-sm font-medium">{e.exam.title}</div>
                      <div className="text-xs text-muted">{e.subjectName || 'General'} · {fmtDate(e.exam.examDate)}{e.exam.startTime ? ` · ${fmtTime12(e.exam.startTime)}` : ''}</div>
                    </div>
                    <span className={`shrink-0 rounded px-2 py-0.5 text-xs font-semibold tabular-nums ${e.daysLeft <= 3 ? 'bg-danger-soft text-danger' : e.daysLeft <= 7 ? 'bg-warn-soft text-warn' : 'bg-canvas text-muted'}`}>
                      {e.daysLeft === 0 ? 'Today' : e.daysLeft === 1 ? 'Tomorrow' : `${e.daysLeft} days`}
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </Card>
          <Card title="Upcoming assignments" bodyClassName="p-0">
            {(data.upcomingAssignments || []).length === 0 ? (
              <Empty title="No pending assignments" message="Assignments you add will appear here with due dates." />
            ) : (
              <ul className="divide-y divide-line">
                {data.upcomingAssignments.map((a: AnyRec) => (
                  <li key={a.assignment.id} className="flex items-center justify-between gap-2 px-4 py-2.5">
                    <div className="min-w-0">
                      <div className="truncate text-sm font-medium">{a.assignment.title}</div>
                      <div className="text-xs text-muted">{a.subjectName || 'General'} · due {fmtDate(a.assignment.dueDate)}{a.assignment.dueTime ? ` ${fmtTime12(a.assignment.dueTime)}` : ''}</div>
                    </div>
                    <StatusBadge value={a.daysLeft != null && a.daysLeft < 0 ? 'OVERDUE' : a.daysLeft === 0 ? 'URGENT' : a.assignment.status} />
                  </li>
                ))}
              </ul>
            )}
          </Card>
        </div>
      </div>
    </div>
  );
}
