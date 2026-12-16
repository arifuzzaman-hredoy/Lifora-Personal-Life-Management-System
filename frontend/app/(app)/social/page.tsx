'use client';

import React, { useState } from 'react';
import { CalendarHeart, Users } from 'lucide-react';
import { useApi } from '@/lib/hooks';
import { fmtDate, fmtTime12 } from '@/lib/format';
import { Card, Empty, ErrorBox, PageHeader, Skeleton, StatusBadge } from '@/components/ui';
import { ResourceManager, humanizeOption } from '@/components/resource-manager';

type AnyRec = Record<string, any>;

export default function SocialPage() {
  const [version, setVersion] = useState(0);
  const bump = () => setVersion((v) => v + 1);
  const { data: upcoming, loading, error, reload } = useApi<AnyRec[]>('/api/v1/social-commitments/upcoming?days=60', [version]);

  return (
    <div className="space-y-5">
      <PageHeader title="Social Management" subtitle="Remember birthdays, anniversaries, calls and commitments — and see what's coming up in the next 60 days." />

      <Card
        title={
          <span className="flex items-center gap-1.5">
            <CalendarHeart size={15} /> Coming up (next 60 days)
          </span>
        }
        bodyClassName="p-0"
      >
        {loading && !upcoming ? (
          <div className="p-4"><Skeleton rows={3} /></div>
        ) : error && !upcoming ? (
          <div className="p-4"><ErrorBox message={error} onRetry={() => reload()} /></div>
        ) : !upcoming || upcoming.length === 0 ? (
          <Empty title="Nothing coming up soon" message="Add birthdays, anniversaries or commitments with dates to get reminders here." icon={<Users size={18} />} />
        ) : (
          <ul className="divide-y divide-line">
            {upcoming.map((u) => (
              <li key={u.commitment.id} className="flex flex-wrap items-center gap-3 px-4 py-3">
                <div className="flex h-10 w-10 shrink-0 flex-col items-center justify-center rounded border border-line bg-canvas text-center">
                  <span className="text-sm font-semibold leading-none tabular-nums">{String(u.nextDate).slice(8, 10)}</span>
                  <span className="mt-0.5 text-[10px] uppercase text-muted">{fmtDate(u.nextDate, { withYear: false }).slice(3, 6)}</span>
                </div>
                <div className="min-w-[180px] flex-1">
                  <div className="text-sm font-medium text-ink">{u.commitment.title}</div>
                  <div className="text-xs text-muted">
                    {[u.commitment.personName, u.commitment.relationship, fmtDate(u.nextDate), u.commitment.eventTime ? fmtTime12(u.commitment.eventTime) : null].filter(Boolean).join(' · ')}
                  </div>
                </div>
                {u.commitment.recurringYearly && <span className="badge bg-canvas text-muted">Yearly</span>}
                <StatusBadge value={u.commitment.type} />
                <span className={`shrink-0 text-xs font-semibold tabular-nums ${u.daysUntil <= 2 ? 'text-danger' : u.daysUntil <= 7 ? 'text-warn' : 'text-muted'}`}>
                  {u.daysUntil === 0 ? 'Today' : u.daysUntil === 1 ? 'Tomorrow' : `in ${u.daysUntil} days`}
                </span>
              </li>
            ))}
          </ul>
        )}
      </Card>

      <ResourceManager<AnyRec>
        resource="social-commitments"
        title="Commitments & occasions"
        createLabel="Add commitment"
        refreshKey={version}
        emptyTitle="No social commitments yet"
        emptyMessage="Add a birthday, anniversary, planned call or meetup so LIFORA can remind you."
        searchText={(c) => `${c.title} ${c.personName || ''} ${c.relationship || ''} ${c.type || ''}`}
        searchPlaceholder="Search commitments…"
        defaultValues={{ type: 'COMMITMENT', recurringYearly: false, reminderDaysBefore: 1, completed: false }}
        onChanged={bump}
        fields={[
          { key: 'title', label: 'Title', required: true, placeholder: "e.g. Ammu's birthday" },
          { key: 'type', label: 'Type', type: 'select', options: humanizeOption(['BIRTHDAY', 'ANNIVERSARY', 'CALL', 'MEETUP', 'GIFT', 'COMMITMENT', 'OTHER']), default: 'COMMITMENT' },
          { key: 'personName', label: 'Person name' },
          { key: 'relationship', label: 'Relationship', placeholder: 'Family, Friend, Colleague…' },
          { key: 'eventDate', label: 'Date', type: 'date' },
          { key: 'eventTime', label: 'Time', type: 'time' },
          { key: 'reminderDaysBefore', label: 'Remind days before', type: 'number', min: 0, max: 90, default: 1 },
          { key: 'recurringYearly', label: 'Repeats every year (birthdays, anniversaries)', type: 'checkbox', default: false },
          { key: 'completed', label: 'Completed', type: 'checkbox', default: false },
          { key: 'notes', label: 'Notes', type: 'textarea', rows: 2, placeholder: 'Gift ideas, topics to talk about…' },
        ]}
        columns={[
          { key: 'title', label: 'Title' },
          { key: 'type', label: 'Type', render: (c) => <StatusBadge value={c.type} /> },
          { key: 'personName', label: 'Person', render: (c) => <div>{c.personName || '—'}{c.relationship && <div className="text-xs text-muted">{c.relationship}</div>}</div> },
          { key: 'eventDate', label: 'Date', render: (c) => `${fmtDate(c.eventDate)}${c.eventTime ? ` · ${fmtTime12(c.eventTime)}` : ''}` },
          { key: 'recurringYearly', label: 'Yearly', render: (c) => (c.recurringYearly ? 'Yes' : 'No') },
          { key: 'completed', label: 'Status', render: (c) => <StatusBadge value={c.completed ? 'COMPLETED' : 'UPCOMING'} /> },
        ]}
      />
    </div>
  );
}
