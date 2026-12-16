'use client';

import React, { useMemo, useState } from 'react';
import { Briefcase, ExternalLink, Github, Search, Star } from 'lucide-react';
import { api, errorMessage } from '@/lib/api';
import { useApi } from '@/lib/hooks';
import { useAuth } from '@/lib/auth';
import { useToast } from '@/lib/toast';
import { fmtDate, fmtNumber, isoDate } from '@/lib/format';
import { Card, Empty, ErrorBox, PageHeader, Progress, Skeleton, Stat, StatusBadge, Tabs } from '@/components/ui';
import { FieldOption, ResourceManager } from '@/components/resource-manager';
import Link from 'next/link';

type AnyRec = Record<string, any>;
type TabKey = 'overview' | 'goals' | 'skills' | 'projects' | 'applications' | 'interview' | 'certifications' | 'learning';

const opt = (values: string[]): FieldOption[] =>
  values.map((v) => ({ value: v, label: v.replace(/_/g, ' ').toLowerCase().replace(/\b\w/g, (c) => c.toUpperCase()) }));

export default function CareerPage() {
  const [tab, setTab] = useState<TabKey>('overview');
  const [version, setVersion] = useState(0);
  const bump = () => setVersion((v) => v + 1);
  const { data: skills } = useApi<AnyRec[]>('/api/v1/career-skills', [version]);
  const skillOptions: FieldOption[] = useMemo(() => (skills || []).map((s) => ({ value: s.id, label: s.name })), [skills]);

  return (
    <div>
      <PageHeader title="Career Management" subtitle="Set career goals, grow skills, ship projects, track job applications and interview preparation — with GitHub repository insights." />
      <Tabs<TabKey>
        value={tab}
        onChange={setTab}
        tabs={[
          { value: 'overview', label: 'Overview' },
          { value: 'goals', label: 'Career goals' },
          { value: 'skills', label: 'Skills', count: skills?.length },
          { value: 'projects', label: 'Projects' },
          { value: 'applications', label: 'Job applications' },
          { value: 'interview', label: 'Interview prep' },
          { value: 'certifications', label: 'Certifications' },
          { value: 'learning', label: 'Learning sessions' },
        ]}
      />
      <div className="mt-4">
        {tab === 'overview' && <OverviewTab version={version} />}
        {tab === 'goals' && (
          <ResourceManager<AnyRec>
            resource="career-goals"
            title="Career goals"
            createLabel="Add career goal"
            emptyTitle="No career goals yet"
            emptyMessage="Define where you want your career to go in the next 6–12 months."
            searchText={(g) => `${g.title} ${g.category || ''}`}
            searchPlaceholder="Search career goals…"
            defaultValues={{ status: 'ACTIVE', progress: 0 }}
            onChanged={bump}
            fields={[
              { key: 'title', label: 'Goal', required: true, placeholder: 'e.g. Land a backend internship' },
              { key: 'category', label: 'Category', placeholder: 'Skills, Job, Freelance…' },
              { key: 'targetDate', label: 'Target date', type: 'date' },
              { key: 'status', label: 'Status', type: 'select', options: opt(['ACTIVE', 'COMPLETED', 'PAUSED', 'CANCELLED']), default: 'ACTIVE' },
              { key: 'progress', label: 'Progress (%)', type: 'number', min: 0, max: 100 },
              { key: 'description', label: 'Description', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'title', label: 'Goal' },
              { key: 'category', label: 'Category' },
              { key: 'targetDate', label: 'Target', render: (g) => fmtDate(g.targetDate) },
              { key: 'progress', label: 'Progress', render: (g) => <div className="w-28"><Progress value={g.progress || 0} /><span className="text-2xs text-muted">{g.progress || 0}%</span></div> },
              { key: 'status', label: 'Status', render: (g) => <StatusBadge value={g.status} /> },
            ]}
          />
        )}
        {tab === 'skills' && (
          <ResourceManager<AnyRec>
            resource="career-skills"
            title="Skills"
            createLabel="Add skill"
            emptyTitle="No skills tracked"
            emptyMessage="List the skills you're building and rate your current level from 1 to 5."
            searchText={(s) => `${s.name} ${s.category || ''}`}
            searchPlaceholder="Search skills…"
            defaultValues={{ status: 'LEARNING', currentLevel: 1, targetLevel: 5 }}
            onChanged={bump}
            fields={[
              { key: 'name', label: 'Skill name', required: true, placeholder: 'e.g. Spring Boot' },
              { key: 'category', label: 'Category', placeholder: 'Backend, Communication…' },
              { key: 'currentLevel', label: 'Current level (1–5)', type: 'number', min: 1, max: 5, default: 1 },
              { key: 'targetLevel', label: 'Target level (1–5)', type: 'number', min: 1, max: 5, default: 5 },
              { key: 'status', label: 'Status', type: 'select', options: opt(['LEARNING', 'PRACTICING', 'PROFICIENT', 'PAUSED']), default: 'LEARNING' },
              { key: 'resourceUrl', label: 'Learning resource URL' },
              { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'name', label: 'Skill' },
              { key: 'category', label: 'Category' },
              { key: 'currentLevel', label: 'Level', render: (s) => `${s.currentLevel} → ${s.targetLevel}` },
              { key: 'status', label: 'Status', render: (s) => <StatusBadge value={s.status} /> },
            ]}
          />
        )}
        {tab === 'projects' && (
          <ResourceManager<AnyRec>
            resource="career-projects"
            title="Projects"
            createLabel="Add project"
            emptyTitle="No projects yet"
            emptyMessage="Showcase portfolio projects with tech stack, links and progress."
            searchText={(p) => `${p.name} ${p.techStack || ''} ${p.description || ''}`}
            searchPlaceholder="Search projects…"
            defaultValues={{ status: 'PLANNED', progress: 0 }}
            onChanged={bump}
            fields={[
              { key: 'name', label: 'Project name', required: true },
              { key: 'techStack', label: 'Tech stack', placeholder: 'Java, Spring Boot, PostgreSQL' },
              { key: 'repoUrl', label: 'Repository URL', placeholder: 'https://github.com/…' },
              { key: 'liveUrl', label: 'Live URL', placeholder: 'https://…' },
              { key: 'status', label: 'Status', type: 'select', options: opt(['PLANNED', 'IN_PROGRESS', 'COMPLETED', 'ON_HOLD']), default: 'PLANNED' },
              { key: 'progress', label: 'Progress (%)', type: 'number', min: 0, max: 100 },
              { key: 'startDate', label: 'Start date', type: 'date' },
              { key: 'endDate', label: 'End date', type: 'date' },
              { key: 'description', label: 'Description', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'name', label: 'Project' },
              { key: 'techStack', label: 'Tech stack', render: (p) => p.techStack || '—' },
              { key: 'progress', label: 'Progress', render: (p) => <div className="w-28"><Progress value={p.progress || 0} /><span className="text-2xs text-muted">{p.progress || 0}%</span></div> },
              { key: 'status', label: 'Status', render: (p) => <StatusBadge value={p.status} /> },
              {
                key: 'repoUrl',
                label: 'Links',
                render: (p) => (
                  <span className="flex gap-1.5">
                    {p.repoUrl && <a className="link inline-flex items-center gap-0.5 text-xs" href={p.repoUrl} target="_blank" rel="noopener noreferrer"><Github size={12} /> Repo</a>}
                    {p.liveUrl && <a className="link inline-flex items-center gap-0.5 text-xs" href={p.liveUrl} target="_blank" rel="noopener noreferrer"><ExternalLink size={12} /> Live</a>}
                    {!p.repoUrl && !p.liveUrl && '—'}
                  </span>
                ),
              },
            ]}
          />
        )}
        {tab === 'applications' && (
          <ResourceManager<AnyRec>
            resource="job-applications"
            title="Job applications"
            createLabel="Add application"
            emptyTitle="No job applications yet"
            emptyMessage="Track every opportunity from saved to offer so nothing slips through."
            searchText={(a) => `${a.company} ${a.role} ${a.location || ''} ${a.status || ''}`}
            searchPlaceholder="Search applications…"
            defaultValues={{ status: 'SAVED', appliedDate: isoDate() }}
            onChanged={bump}
            fields={[
              { key: 'company', label: 'Company', required: true },
              { key: 'role', label: 'Role', required: true, placeholder: 'e.g. Junior Software Engineer' },
              { key: 'status', label: 'Status', type: 'select', options: opt(['SAVED', 'APPLIED', 'INTERVIEW', 'OFFER', 'REJECTED', 'WITHDRAWN']), default: 'SAVED' },
              { key: 'appliedDate', label: 'Applied date', type: 'date' },
              { key: 'nextFollowUp', label: 'Next follow-up', type: 'date' },
              { key: 'location', label: 'Location', placeholder: 'Dhaka / Remote' },
              { key: 'salaryRange', label: 'Salary range' },
              { key: 'jobUrl', label: 'Job post URL', full: true },
              { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'company', label: 'Company' },
              { key: 'role', label: 'Role' },
              { key: 'location', label: 'Location' },
              { key: 'appliedDate', label: 'Applied', render: (a) => fmtDate(a.appliedDate) },
              { key: 'nextFollowUp', label: 'Follow-up', render: (a) => fmtDate(a.nextFollowUp) },
              { key: 'status', label: 'Status', render: (a) => <StatusBadge value={a.status} /> },
            ]}
          />
        )}
        {tab === 'interview' && (
          <ResourceManager<AnyRec>
            resource="interview-preps"
            title="Interview preparation"
            createLabel="Add question"
            emptyTitle="No interview questions yet"
            emptyMessage="Save questions you practice, your notes and confidence so you can review them before interviews."
            searchText={(i) => `${i.question} ${i.topic || ''} ${i.company || ''}`}
            searchPlaceholder="Search questions…"
            defaultValues={{ status: 'TO_PREPARE', confidence: 1 }}
            onChanged={bump}
            fields={[
              { key: 'question', label: 'Question', type: 'textarea', rows: 2, required: true, placeholder: 'e.g. Explain how HashMap works in Java' },
              { key: 'topic', label: 'Topic', placeholder: 'Data Structures, OOP, SQL…' },
              { key: 'company', label: 'Company (optional)' },
              { key: 'role', label: 'Role (optional)' },
              { key: 'status', label: 'Status', type: 'select', options: opt(['TO_PREPARE', 'PREPARING', 'READY', 'MASTERED']), default: 'TO_PREPARE' },
              { key: 'confidence', label: 'Confidence (1–5)', type: 'number', min: 1, max: 5, default: 1 },
              { key: 'nextReviewDate', label: 'Next review date', type: 'date' },
              { key: 'answerNotes', label: 'Answer notes', type: 'textarea', rows: 4 },
            ]}
            columns={[
              { key: 'question', label: 'Question', render: (i) => <span className="font-medium">{i.question}</span> },
              { key: 'topic', label: 'Topic' },
              { key: 'confidence', label: 'Confidence', render: (i) => `${i.confidence || 1}/5` },
              { key: 'nextReviewDate', label: 'Review', render: (i) => fmtDate(i.nextReviewDate) },
              { key: 'status', label: 'Status', render: (i) => <StatusBadge value={i.status} /> },
            ]}
          />
        )}
        {tab === 'certifications' && (
          <ResourceManager<AnyRec>
            resource="certifications"
            title="Certifications"
            createLabel="Add certification"
            emptyTitle="No certifications yet"
            emptyMessage="Track certifications you plan to earn or already hold."
            searchText={(c) => `${c.name} ${c.issuer || ''} ${c.status || ''}`}
            searchPlaceholder="Search certifications…"
            defaultValues={{ status: 'PLANNED' }}
            onChanged={bump}
            fields={[
              { key: 'name', label: 'Certification name', required: true },
              { key: 'issuer', label: 'Issuer', placeholder: 'e.g. Coursera, AWS' },
              { key: 'status', label: 'Status', type: 'select', options: opt(['PLANNED', 'IN_PROGRESS', 'EARNED', 'EXPIRED']), default: 'PLANNED' },
              { key: 'issueDate', label: 'Issue date', type: 'date' },
              { key: 'expiryDate', label: 'Expiry date', type: 'date' },
              { key: 'credentialUrl', label: 'Credential URL', full: true },
              { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'name', label: 'Certification' },
              { key: 'issuer', label: 'Issuer' },
              { key: 'issueDate', label: 'Issued', render: (c) => fmtDate(c.issueDate) },
              { key: 'status', label: 'Status', render: (c) => <StatusBadge value={c.status} /> },
            ]}
          />
        )}
        {tab === 'learning' && (
          <ResourceManager<AnyRec>
            resource="learning-sessions"
            title="Learning sessions"
            createLabel="Log learning session"
            emptyTitle="No learning sessions yet"
            emptyMessage="Log time spent learning skills to see your 7-day and 30-day learning momentum."
            searchText={(l) => `${l.title} ${l.resource || ''} ${l.notes || ''}`}
            searchPlaceholder="Search learning sessions…"
            defaultValues={{ sessionDate: isoDate(), durationMinutes: 30, completed: true }}
            onChanged={bump}
            fields={[
              { key: 'title', label: 'Topic', required: true, placeholder: 'e.g. Spring Security fundamentals' },
              { key: 'skillId', label: 'Skill', type: 'select', options: skillOptions },
              { key: 'sessionDate', label: 'Date', type: 'date', required: true },
              { key: 'durationMinutes', label: 'Duration (minutes)', type: 'number', required: true, min: 1, max: 1440, default: 30 },
              { key: 'resource', label: 'Resource', placeholder: 'Course, book, docs…' },
              { key: 'completed', label: 'Completed', type: 'checkbox', default: true },
              { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
            ]}
            columns={[
              { key: 'sessionDate', label: 'Date', render: (l) => fmtDate(l.sessionDate) },
              { key: 'title', label: 'Topic' },
              { key: 'skillId', label: 'Skill', render: (l) => skillOptions.find((o) => o.value === l.skillId)?.label || '—' },
              { key: 'durationMinutes', label: 'Duration', render: (l) => `${l.durationMinutes} min` },
              { key: 'completed', label: 'Status', render: (l) => <StatusBadge value={l.completed ? 'COMPLETED' : 'PENDING'} /> },
            ]}
          />
        )}
      </div>
    </div>
  );
}

function OverviewTab({ version }: { version: number }) {
  const { prefs } = useAuth();
  const toast = useToast();
  const { data, loading, error, reload } = useApi<AnyRec>('/api/v1/career/overview', [version]);
  const [username, setUsername] = useState('');
  const [repos, setRepos] = useState<AnyRec[] | null>(null);
  const [ghLoading, setGhLoading] = useState(false);

  const lookup = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!username.trim()) return;
    setGhLoading(true);
    try {
      const res = await api<{ username: string; repos: AnyRec[] }>(`/api/v1/career/github?username=${encodeURIComponent(username.trim())}`);
      setRepos(res.repos || []);
    } catch (err) {
      toast.error(errorMessage(err));
    } finally {
      setGhLoading(false);
    }
  };

  if (loading && !data) return <Card><Skeleton rows={5} /></Card>;
  if (error && !data) return <ErrorBox message={error} onRetry={() => reload()} />;
  if (!data) return null;
  const shownRepos: AnyRec[] = repos ?? data.githubRepos ?? [];

  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Active career goals" value={data.activeGoals ?? 0} />
        <Stat label="Skills tracked" value={data.skillsTotal ?? 0} hint={`Avg level ${data.avgSkillLevel ?? 0}/5`} />
        <Stat label="Projects" value={`${data.projectsActive ?? 0} active`} hint={`${data.projectsCompleted ?? 0} completed`} />
        <Stat label="Job applications" value={data.applicationsTotal ?? 0} hint={`${data.interviewsScheduled ?? 0} interviews · ${data.offers ?? 0} offers`} />
        <Stat label="Certifications earned" value={data.certificationsEarned ?? 0} />
        <Stat label="Learning (7 days)" value={`${data.learningMinutes7d ?? 0} min`} />
        <Stat label="Learning (30 days)" value={`${data.learningMinutes30d ?? 0} min`} />
        <Stat label="Offers" value={data.offers ?? 0} tone={data.offers > 0 ? 'accent' : 'default'} />
      </div>

      <Card
        title={
          <span className="flex items-center gap-1.5">
            <Github size={16} /> GitHub repositories
          </span>
        }
        action={
          <form onSubmit={lookup} className="flex items-center gap-1.5">
            <div className="relative">
              <Search size={13} className="pointer-events-none absolute left-2 top-1/2 -translate-y-1/2 text-subtle" />
              <input
                className="input h-8 w-[180px] pl-7 text-xs"
                placeholder={prefs?.githubUsername || 'GitHub username…'}
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                aria-label="GitHub username"
              />
            </div>
            <button type="submit" className="btn btn-secondary btn-sm" disabled={ghLoading || !username.trim()}>
              {ghLoading ? 'Loading…' : 'Look up'}
            </button>
          </form>
        }
      >
        {data.githubError && !repos && <div className="mb-3 rounded border border-warn/30 bg-warn-soft px-3 py-2 text-xs text-warn">{data.githubError}</div>}
        {!prefs?.githubUsername && !repos && (
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2 rounded border border-line bg-canvas/60 px-3 py-2 text-xs text-muted">
            <span>Save your GitHub username in Settings to load your public repositories automatically.</span>
            <Link href="/settings" className="link font-medium">Open Settings</Link>
          </div>
        )}
        {shownRepos.length === 0 ? (
          <Empty title="No repositories to show" message="Enter a GitHub username above or save it in Settings to see public repositories." icon={<Github size={18} />} />
        ) : (
          <div className="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-3">
            {shownRepos.map((r) => (
              <a
                key={r.htmlUrl || r.name}
                href={r.htmlUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="group rounded-md border border-line bg-surface p-3 transition-colors hover:border-line-strong hover:bg-canvas/40"
              >
                <div className="flex items-start justify-between gap-2">
                  <span className="truncate text-sm font-semibold text-accent group-hover:underline">{r.name}</span>
                  <ExternalLink size={13} className="mt-0.5 shrink-0 text-subtle" />
                </div>
                <p className="mt-1 line-clamp-2 min-h-[2.4em] text-xs text-muted">{r.description || 'No description'}</p>
                <div className="mt-2.5 flex flex-wrap items-center gap-x-3 gap-y-1 text-2xs text-muted">
                  {r.language && <span className="flex items-center gap-1"><span className="h-2 w-2 rounded-full bg-accent/70" /> {r.language}</span>}
                  <span className="flex items-center gap-1"><Star size={11} /> {fmtNumber(r.stargazersCount || 0)}</span>
                  {r.fork && <span className="rounded bg-canvas px-1.5 py-0.5">Fork</span>}
                  {r.updatedAt && <span>Updated {fmtDate(r.updatedAt)}</span>}
                </div>
              </a>
            ))}
          </div>
        )}
      </Card>

      <p className="flex items-center gap-1.5 text-xs text-muted">
        <Briefcase size={13} /> GitHub data comes from the public GitHub API, on demand — no tokens or secrets required.
      </p>
    </div>
  );
}
