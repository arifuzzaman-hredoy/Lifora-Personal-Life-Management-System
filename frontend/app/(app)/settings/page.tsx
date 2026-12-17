'use client';

import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useRouter } from 'next/navigation';
import Link from 'next/link';
import {
  Bell,
  Bot,
  Clock,
  Database,
  Download,
  KeyRound,
  LayoutDashboard,
  Palette,
  Pencil,
  Save,
  ShieldCheck,
  Trash2,
  User as UserIcon,
  Volume2,
} from 'lucide-react';
import { api, del, errorMessage, get, getDesktopToken, post, put } from '@/lib/api';
import { Preferences, useAuth } from '@/lib/auth';
import { getSoundSettings, onSoundSettingsChange, playNotificationSound, setSoundSettings, type SoundSettings } from '@/lib/notification-sound';
import { useToast } from '@/lib/toast';
import { useConfirm } from '@/lib/confirm';
import { fmtDateTime, isoDate } from '@/lib/format';
import { Card, Empty, ErrorBox, Modal, PageHeader, Skeleton, StatusBadge, Switch, Tabs } from '@/components/ui';
import { AiProviderSettings } from '@/components/ai-provider-settings';
import { IntegrationSettings } from '@/components/integration-settings';

type AnyRec = Record<string, any>;
type TabKey = 'profile' | 'personal' | 'preferences' | 'notifications' | 'integrations' | 'ai' | 'security' | 'account';

const TIMEZONES = [
  'Asia/Dhaka', 'Asia/Kolkata', 'Asia/Karachi', 'Asia/Dubai', 'Asia/Riyadh', 'Asia/Singapore', 'Asia/Kuala_Lumpur',
  'Asia/Tokyo', 'Asia/Shanghai', 'Europe/London', 'Europe/Berlin', 'Europe/Paris', 'America/New_York', 'America/Chicago',
  'America/Los_Angeles', 'America/Toronto', 'Australia/Sydney', 'UTC',
];
const CURRENCIES = ['BDT', 'USD', 'EUR', 'GBP', 'INR', 'PKR', 'SAR', 'AED', 'MYR', 'SGD', 'CAD', 'AUD', 'JPY'];
const DATE_FORMATS = ['dd MMM yyyy', 'dd/MM/yyyy', 'MM/dd/yyyy', 'yyyy-MM-dd', 'd MMMM yyyy', 'dd-MM-yyyy'];

export default function SettingsPage() {
  const { user, prefs, updatePrefs, refresh, setUser } = useAuth();
  const [tab, setTab] = useState<TabKey>('profile');

  return (
    <div className="space-y-4">
      <PageHeader title="Profile & Settings" subtitle="Manage your account, interface preferences, notification channels, AI options, security and personal data." />

      <Tabs<TabKey>
        value={tab}
        onChange={setTab}
        tabs={[
          { value: 'profile', label: 'Profile' },
          { value: 'personal', label: 'Personal profile' },
          { value: 'preferences', label: 'Preferences' },
          { value: 'notifications', label: 'Notifications' },
          { value: 'integrations', label: 'Integrations' },
          { value: 'ai', label: 'AI & integrations' },
          { value: 'security', label: 'Security' },
          { value: 'account', label: 'Data & account' },
        ]}
      />

      <div className="mt-4">
        {!prefs && tab !== 'profile' && tab !== 'personal' && tab !== 'security' && tab !== 'account' ? (
          <Card><Skeleton rows={5} /></Card>
        ) : (
          <>
            {tab === 'profile' && <ProfileTab onSaved={refresh} />}
            {tab === 'personal' && <PersonalProfileTab />}
            {tab === 'preferences' && prefs && <PreferencesTab prefs={prefs} onSave={updatePrefs} />}
            {tab === 'notifications' && prefs && <NotificationsTab prefs={prefs} onSave={updatePrefs} />}
            {tab === 'integrations' && <IntegrationSettings />}
            {tab === 'ai' && prefs && <AiTab prefs={prefs} onSave={updatePrefs} />}
            {tab === 'security' && <SecurityTab email={user?.email} />}
            {tab === 'account' && (
              <AccountTab
                email={user?.email}
                onDeleted={() => {
                  setUser(null);
                }}
              />
            )}
          </>
        )}
      </div>
    </div>
  );
}

/* ------------------------------------------------------------------ Profile */

function ProfileTab({ onSaved }: { onSaved: () => Promise<void> }) {
  const { user, prefs, updatePrefs } = useAuth();
  const toast = useToast();
  const [fullName, setFullName] = useState(user?.fullName || '');
  const [bio, setBio] = useState(prefs?.bio || '');
  const [location, setLocation] = useState(prefs?.location || '');
  const [primaryLanguage, setPrimaryLanguage] = useState(prefs?.primaryLanguage || 'Bangla');
  const [secondaryLanguage, setSecondaryLanguage] = useState(prefs?.secondaryLanguage || 'English');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setFullName(user?.fullName || '');
  }, [user?.fullName]);
  useEffect(() => {
    setBio(prefs?.bio || '');
    setLocation(prefs?.location || '');
    setPrimaryLanguage(prefs?.primaryLanguage || 'Bangla');
    setSecondaryLanguage(prefs?.secondaryLanguage || 'English');
  }, [prefs?.bio, prefs?.location, prefs?.primaryLanguage, prefs?.secondaryLanguage]);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!fullName.trim()) {
      setError('Full name is required.');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await put('/api/v1/me', { fullName: fullName.trim() });
      await updatePrefs({ bio: bio.trim() || null, location: location.trim() || null, primaryLanguage: primaryLanguage.trim() || null, secondaryLanguage: secondaryLanguage.trim() || null });
      await onSaved();
      toast.success('Profile saved');
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <form onSubmit={submit} className="grid grid-cols-1 gap-4 lg:grid-cols-[1fr_300px]">
      <Card title={<span className="flex items-center gap-1.5"><UserIcon size={15} /> Your profile</span>}>
        {error && <div className="mb-3 rounded border border-danger/25 bg-danger-soft px-3 py-2 text-sm text-danger">{error}</div>}
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <div>
            <label className="label" htmlFor="set-name">Full name <span className="text-danger">*</span></label>
            <input id="set-name" className="input" value={fullName} onChange={(e) => setFullName(e.target.value)} maxLength={120} autoComplete="name" />
          </div>
          <div>
            <label className="label" htmlFor="set-email">Email</label>
            <input id="set-email" className="input" value={user?.email || ''} readOnly disabled />
            <p className="mt-1 text-2xs text-muted">Email is used for sign-in and cannot be changed here.</p>
          </div>
          <div>
            <label className="label" htmlFor="set-loc">Location</label>
            <input id="set-loc" className="input" value={location} onChange={(e) => setLocation(e.target.value)} maxLength={160} placeholder="City, Country" />
          </div>
          <div>
            <label className="label" htmlFor="set-primary-lang">Primary language</label>
            <input id="set-primary-lang" className="input" value={primaryLanguage} onChange={(e) => setPrimaryLanguage(e.target.value)} maxLength={60} placeholder="Bangla" />
          </div>
          <div>
            <label className="label" htmlFor="set-secondary-lang">Secondary language</label>
            <input id="set-secondary-lang" className="input" value={secondaryLanguage} onChange={(e) => setSecondaryLanguage(e.target.value)} maxLength={60} placeholder="English" />
          </div>
          <div className="sm:col-span-2">
            <label className="label" htmlFor="set-bio">Short bio</label>
            <textarea id="set-bio" className="input" rows={3} value={bio} onChange={(e) => setBio(e.target.value)} maxLength={600} placeholder="A line or two about you and what you're working toward." />
          </div>
        </div>
        <div className="mt-4 flex justify-end">
          <button type="submit" className="btn btn-primary" disabled={saving}>
            <Save size={14} /> {saving ? 'Saving…' : 'Save profile'}
          </button>
        </div>
      </Card>

      <Card title="Account overview">
        <dl className="space-y-2.5 text-sm">
          <div>
            <dt className="text-xs text-muted">Account ID</dt>
            <dd className="font-medium text-ink">#{user?.id}</dd>
          </div>
          <div>
            <dt className="text-xs text-muted">Role</dt>
            <dd><StatusBadge value={user?.role || 'USER'} /></dd>
          </div>
          <div>
            <dt className="text-xs text-muted">Member since</dt>
            <dd className="font-medium text-ink">{user?.createdAt ? fmtDateTime(user.createdAt) : '—'}</dd>
          </div>
          <div>
            <dt className="text-xs text-muted">Interface language</dt>
            <dd className="font-medium text-ink">{prefs?.interfaceLanguage === 'bn' ? 'বাংলা (Bangla)' : 'English'}</dd>
          </div>
        </dl>
        <p className="mt-3 border-t border-line pt-3 text-2xs text-muted">
          Your password and account deletion are managed under the Security and Data &amp; account tabs.
        </p>
      </Card>
    </form>
  );
}

/* ------------------------------------------------------- Central personal profile */

type ProfileFieldType = 'text' | 'date' | 'number' | 'select' | 'textarea' | 'boolean';
type ProfileField = { key: string; label: string; type?: ProfileFieldType; placeholder?: string; options?: string[]; hint?: string; span?: 1 | 2 };
type ProfileSection = { title: string; description?: string; fields: ProfileField[] };

const PROFILE_SECTIONS: ProfileSection[] = [
  {
    title: 'Identity & contact',
    fields: [
      { key: 'preferredName', label: 'Preferred name', placeholder: 'Hredoy' },
      { key: 'dateOfBirth', label: 'Date of birth', type: 'date' },
      { key: 'gender', label: 'Gender', type: 'select', options: ['Male', 'Female', 'Other'] },
      { key: 'bloodGroup', label: 'Blood group', type: 'select', options: ['A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-'] },
      { key: 'nationality', label: 'Nationality', placeholder: 'Bangladeshi' },
      { key: 'country', label: 'Country', placeholder: 'Bangladesh' },
      { key: 'city', label: 'City', placeholder: 'Rangpur' },
      { key: 'phone', label: 'Phone', placeholder: '+880…' },
      { key: 'emergencyContact', label: 'Emergency contact' },
      { key: 'presentAddress', label: 'Present address', span: 2 },
      { key: 'permanentAddress', label: 'Permanent address', span: 2 },
      { key: 'bio', label: 'Short bio', type: 'textarea', span: 2 },
    ],
  },
  {
    title: 'Family',
    fields: [
      { key: 'fatherName', label: "Father's name" },
      { key: 'fatherPhone', label: "Father's phone" },
      { key: 'motherName', label: "Mother's name" },
      { key: 'motherPhone', label: "Mother's phone" },
      { key: 'siblingName', label: 'Sibling name' },
      { key: 'siblingBirthDate', label: 'Sibling birthday', type: 'date' },
      { key: 'familyNotes', label: 'Family notes', type: 'textarea', span: 2 },
    ],
  },
  {
    title: 'Education',
    description: 'Subjects, chapters and results live in Academic Management. This block is your academic identity.',
    fields: [
      { key: 'institution', label: 'Institution', placeholder: 'Rangpur Polytechnic Institute' },
      { key: 'department', label: 'Department', placeholder: 'Computer Science & Technology (CST)' },
      { key: 'technologyCode', label: 'Technology code', placeholder: '85' },
      { key: 'semester', label: 'Current semester', placeholder: '3rd Semester' },
      { key: 'shift', label: 'Shift', placeholder: '1st Shift' },
      { key: 'admissionYear', label: 'Admission year', type: 'number' },
      { key: 'expectedGraduation', label: 'Expected graduation', type: 'number' },
      { key: 'targetGpa', label: 'Target GPA', type: 'number' },
      { key: 'sscInstitution', label: 'SSC institution' },
      { key: 'sscGroup', label: 'SSC group', placeholder: 'Science' },
      { key: 'sscGpa', label: 'SSC GPA', type: 'number', hint: 'Leave empty if documents disagree and the value is not verified.' },
      { key: 'academicNotes', label: 'Academic notes', type: 'textarea', span: 2 },
    ],
  },
  {
    title: 'Career & social profiles',
    fields: [
      { key: 'employmentStatus', label: 'Employment status', placeholder: 'Student / Unemployed' },
      { key: 'currentPosition', label: 'Current position' },
      { key: 'currentCompany', label: 'Current company' },
      { key: 'careerGoal', label: 'Career goal', placeholder: 'Junior DevOps Engineer' },
      { key: 'portfolioUrl', label: 'Portfolio URL' },
      { key: 'linkedinUrl', label: 'LinkedIn URL' },
      { key: 'facebookUrl', label: 'Facebook URL' },
      { key: 'instagramUrl', label: 'Instagram URL' },
    ],
  },
  {
    title: 'Health & fitness',
    description: 'General wellness information only - LIFORA never provides medical diagnosis.',
    fields: [
      { key: 'heightCm', label: 'Height (cm)', type: 'number' },
      { key: 'weightKg', label: 'Weight (kg)', type: 'number' },
      { key: 'targetWeightKg', label: 'Target weight (kg)', type: 'number' },
      { key: 'allergies', label: 'Food allergies', placeholder: 'None reported' },
      { key: 'fitnessGoal', label: 'Fitness goal', span: 2 },
    ],
  },
  {
    title: 'Prayer & daily rhythm',
    fields: [
      { key: 'prayerCity', label: 'Prayer city', placeholder: 'Rangpur' },
      { key: 'prayerCountry', label: 'Prayer country', placeholder: 'Bangladesh' },
      { key: 'prayerMethod', label: 'Prayer calculation method', type: 'number', hint: 'Optional provider method number; leave empty to use the default.' },
      { key: 'prayerAsrSchool', label: 'Asr calculation', type: 'number', hint: '0 = Shafi (standard), 1 = Hanafi. Used by the prayer-time provider.' },
      { key: 'wakeBeforeFajrMinutes', label: 'Wake before Fajr (minutes)', type: 'number' },
      { key: 'prayerRemindersEnabled', label: 'Prayer reminders', type: 'boolean' },
    ],
  },
  {
    title: 'Money & purpose',
    fields: [
      { key: 'monthlyBudgetBdt', label: 'Monthly budget (BDT)', type: 'number' },
      { key: 'financialNotes', label: 'Financial situation notes', type: 'textarea', span: 2 },
      { key: 'lifeMission', label: 'Life mission', type: 'textarea', span: 2 },
      { key: 'relationshipNotes', label: 'Important relationships (only what you choose to record)', type: 'textarea', span: 2 },
    ],
  },
];

function PersonalProfileTab() {
  const toast = useToast();
  const [data, setData] = useState<AnyRec | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setData(await get<AnyRec>('/api/v1/profile'));
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const set = (key: string, value: unknown) => setData((d) => (d ? { ...d, [key]: value } : d));

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!data) return;
    setSaving(true);
    setError(null);
    try {
      const body: AnyRec = { ...data };
      delete body.id;
      delete body.userId;
      delete body.createdAt;
      delete body.updatedAt;
      const saved = await put<AnyRec>('/api/v1/profile', body);
      setData(saved);
      toast.success('Personal profile saved');
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <form onSubmit={submit} className="space-y-4">
      <Card>
        <div className="flex items-start gap-2.5">
          <UserIcon size={16} className="mt-0.5 shrink-0 text-accent" />
          <div>
            <h3 className="text-sm font-semibold text-ink">Your centralized personal profile</h3>
            <p className="mt-0.5 text-xs text-muted">
              One private record shared with the modules and the AI assistant. Only fill in what you know to be true - leave a field
              empty rather than guessing. The profile is included in your data export and deleted with your account.
            </p>
          </div>
        </div>
      </Card>

      {error && (
        <div className="rounded border border-danger/25 bg-danger-soft px-3 py-2 text-sm text-danger" role="alert">
          {error}
        </div>
      )}

      {loading && !data ? (
        <Card><Skeleton rows={8} /></Card>
      ) : data ? (
        <>
          {PROFILE_SECTIONS.map((section) => (
            <Card key={section.title} title={section.title}>
              {section.description && <p className="mb-3 text-xs text-muted">{section.description}</p>}
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                {section.fields.map((f) => {
                  const id = `pp-${f.key}`;
                  const value = data[f.key];
                  return (
                    <div key={f.key} className={f.span === 2 ? 'sm:col-span-2' : ''}>
                      <label className="label" htmlFor={id}>{f.label}</label>
                      {f.type === 'textarea' ? (
                        <textarea id={id} className="input" rows={3} value={value ?? ''} onChange={(e) => set(f.key, e.target.value)} placeholder={f.placeholder} />
                      ) : f.type === 'select' ? (
                        <select id={id} className="input" value={value ?? ''} onChange={(e) => set(f.key, e.target.value || null)}>
                          <option value="">Not set</option>
                          {(f.options || []).map((o) => (
                            <option key={o} value={o}>{o}</option>
                          ))}
                        </select>
                      ) : f.type === 'boolean' ? (
                        <div className="flex h-9 items-center rounded-md border border-line bg-canvas/40 px-3">
                          <Switch checked={Boolean(value)} onChange={(v) => set(f.key, v)} label={<span className="text-sm text-ink">{value ? 'Enabled' : 'Disabled'}</span>} />
                        </div>
                      ) : (
                        <input
                          id={id}
                          className="input"
                          type={f.type === 'date' ? 'date' : f.type === 'number' ? 'number' : 'text'}
                          step={f.type === 'number' ? 'any' : undefined}
                          value={value ?? ''}
                          onChange={(e) => {
                            if (f.type === 'number') set(f.key, e.target.value === '' ? null : Number(e.target.value));
                            else set(f.key, e.target.value);
                          }}
                          placeholder={f.placeholder}
                        />
                      )}
                      {f.hint && <p className="mt-1 text-2xs text-muted">{f.hint}</p>}
                    </div>
                  );
                })}
              </div>
            </Card>
          ))}
          <div className="flex justify-end">
            <button type="submit" className="btn btn-primary" disabled={saving}>
              <Save size={14} /> {saving ? 'Saving…' : 'Save personal profile'}
            </button>
          </div>
        </>
      ) : (
        <Card><ErrorBox message={error || 'Could not load your profile'} onRetry={load} /></Card>
      )}
    </form>
  );
}

/* -------------------------------------------------------------- Preferences */

function PreferencesTab({
  prefs,
  onSave,
}: {
  prefs: Preferences;
  onSave: (patch: Partial<Preferences>) => Promise<Preferences>;
}) {
  const toast = useToast();
  const [draft, setDraft] = useState<Preferences>(prefs);
  const [widgets, setWidgets] = useState<AnyRec[] | null>(null);
  const [widgetsError, setWidgetsError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setDraft(prefs);
  }, [prefs]);

  const loadWidgets = useCallback(async () => {
    try {
      setWidgets(await get<AnyRec[]>('/api/v1/dashboard/widgets'));
      setWidgetsError(null);
    } catch (e) {
      setWidgetsError(errorMessage(e));
    }
  }, []);
  useEffect(() => {
    loadWidgets();
  }, [loadWidgets]);

  const set = <K extends keyof Preferences>(key: K, value: Preferences[K]) => setDraft((d) => ({ ...d, [key]: value }));

  const selectedWidgets = draft.dashboardWidgets && draft.dashboardWidgets.length > 0 ? draft.dashboardWidgets : [];

  const toggleWidget = (id: string) => {
    setDraft((d) => {
      const cur = d.dashboardWidgets && d.dashboardWidgets.length > 0 ? d.dashboardWidgets : (widgets || []).map((w) => String(w.id || w.key || w));
      const next = cur.includes(id) ? cur.filter((x) => x !== id) : [...cur, id];
      return { ...d, dashboardWidgets: next };
    });
  };

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const saved = await onSave({
        interfaceLanguage: draft.interfaceLanguage,
        dateFormat: draft.dateFormat,
        timeFormat: draft.timeFormat,
        timezone: draft.timezone.trim() || 'Asia/Dhaka',
        currency: (draft.currency || 'BDT').toUpperCase(),
        weekStart: draft.weekStart,
        dashboardWidgets: draft.dashboardWidgets,
        readingGoalBooksPerMonth: Number(draft.readingGoalBooksPerMonth) || 0,
        readingGoalMinutesPerDay: Number(draft.readingGoalMinutesPerDay) || 0,
      });
      setDraft(saved);
      window.dispatchEvent(new CustomEvent('lifora:lang', { detail: saved.interfaceLanguage }));
      window.dispatchEvent(new CustomEvent('lifora:data-changed'));
      toast.success('Preferences saved');
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <form onSubmit={submit} className="space-y-4">
      {error && <div className="rounded border border-danger/25 bg-danger-soft px-3 py-2 text-sm text-danger">{error}</div>}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <Card title={<span className="flex items-center gap-1.5"><Palette size={15} /> Language &amp; formats</span>}>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <label className="label" htmlFor="pref-lang">Interface language</label>
              <select id="pref-lang" className="input" value={draft.interfaceLanguage} onChange={(e) => set('interfaceLanguage', e.target.value)}>
                <option value="en">English</option>
                <option value="bn">বাংলা (Bangla)</option>
              </select>
              <p className="mt-1 text-2xs text-muted">Default is English. Bangla is the primary personal language; content you enter is never changed.</p>
            </div>
            <div>
              <label className="label" htmlFor="pref-tz">Timezone</label>
              <input id="pref-tz" className="input" list="tz-list" value={draft.timezone} onChange={(e) => set('timezone', e.target.value)} placeholder="Asia/Dhaka" />
              <datalist id="tz-list">
                {TIMEZONES.map((t) => (
                  <option key={t} value={t} />
                ))}
              </datalist>
            </div>
            <div>
              <label className="label" htmlFor="pref-date">Date format</label>
              <select id="pref-date" className="input" value={draft.dateFormat} onChange={(e) => set('dateFormat', e.target.value)}>
                {Array.from(new Set([draft.dateFormat, ...DATE_FORMATS])).map((f) => (
                  <option key={f} value={f}>{f}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="label" htmlFor="pref-time">Time format</label>
              <select id="pref-time" className="input" value={draft.timeFormat} onChange={(e) => set('timeFormat', e.target.value)}>
                <option value="12h">12-hour (AM/PM)</option>
                <option value="24h">24-hour</option>
              </select>
            </div>
            <div>
              <label className="label" htmlFor="pref-curr">Currency</label>
              <input id="pref-curr" className="input" list="curr-list" value={draft.currency} onChange={(e) => set('currency', e.target.value.toUpperCase())} maxLength={8} placeholder="BDT" />
              <datalist id="curr-list">
                {CURRENCIES.map((c) => (
                  <option key={c} value={c} />
                ))}
              </datalist>
            </div>
            <div>
              <label className="label" htmlFor="pref-week">Week starts on</label>
              <select id="pref-week" className="input" value={draft.weekStart} onChange={(e) => set('weekStart', e.target.value)}>
                <option value="MONDAY">Monday</option>
                <option value="SUNDAY">Sunday</option>
                <option value="SATURDAY">Saturday</option>
              </select>
            </div>
          </div>
        </Card>

        <Card title="Reading goals">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <label className="label" htmlFor="pref-read-min">Minutes per day</label>
              <input id="pref-read-min" type="number" min={0} max={1440} className="input" value={draft.readingGoalMinutesPerDay} onChange={(e) => set('readingGoalMinutesPerDay', Number(e.target.value))} />
            </div>
            <div>
              <label className="label" htmlFor="pref-read-books">Books per month</label>
              <input id="pref-read-books" type="number" min={0} max={100} className="input" value={draft.readingGoalBooksPerMonth} onChange={(e) => set('readingGoalBooksPerMonth', Number(e.target.value))} />
            </div>
          </div>
          <p className="mt-2 text-xs text-muted">These goals drive the reading progress shown on the English &amp; Reading page, the dashboard and reports.</p>
        </Card>
      </div>

      <Card title={<span className="flex items-center gap-1.5"><LayoutDashboard size={15} /> Dashboard widgets</span>}>
        <p className="mb-3 text-xs text-muted">Choose which widgets appear on your dashboard, in the order you select them. Disabling all widgets restores the defaults.</p>
        {widgetsError && <ErrorBox message={widgetsError} onRetry={loadWidgets} />}
        {!widgets && !widgetsError ? (
          <Skeleton rows={3} />
        ) : (
          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 xl:grid-cols-3">
            {(widgets || []).map((w) => {
              const id = String(w.id ?? w.key ?? w.name ?? '');
              const checked = selectedWidgets.includes(id);
              return (
                <label key={id} className={`flex cursor-pointer items-start gap-2.5 rounded-md border px-3 py-2.5 transition-colors ${checked ? 'border-accent/40 bg-accent-soft/40' : 'border-line hover:bg-canvas/60'}`}>
                  <input type="checkbox" className="mt-0.5 h-4 w-4 accent-[#0f5f57]" checked={checked} onChange={() => toggleWidget(id)} />
                  <span className="min-w-0">
                    <span className="block text-sm font-medium text-ink">{w.label || id}</span>
                    {w.description && <span className="mt-0.5 block text-xs text-muted">{w.description}</span>}
                  </span>
                </label>
              );
            })}
          </div>
        )}
        <div className="mt-4 flex justify-end">
          <button type="submit" className="btn btn-primary" disabled={saving}>
            <Save size={14} /> {saving ? 'Saving…' : 'Save preferences'}
          </button>
        </div>
      </Card>
    </form>
  );
}

/* -------------------------------------------------------------- Notifications */

function NotificationsTab({
  prefs,
  onSave,
}: {
  prefs: Preferences;
  onSave: (patch: Partial<Preferences>) => Promise<Preferences>;
}) {
  const toast = useToast();
  const [draft, setDraft] = useState<Preferences>(prefs);
  const [channels, setChannels] = useState<AnyRec | null>(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setDraft(prefs);
  }, [prefs]);
  useEffect(() => {
    get<AnyRec>('/api/v1/notifications/channels/status').then(setChannels).catch(() => undefined);
  }, []);

  const set = <K extends keyof Preferences>(key: K, value: Preferences[K]) => setDraft((d) => ({ ...d, [key]: value }));

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const saved = await onSave({
        inAppEnabled: draft.inAppEnabled,
        webPushEnabled: draft.webPushEnabled,
        desktopEnabled: draft.desktopEnabled,
        telegramEnabled: draft.telegramEnabled,
        emailEnabled: draft.emailEnabled,
        telegramChatId: draft.telegramChatId?.trim() || null,
        quietHoursEnabled: draft.quietHoursEnabled,
        quietHoursStart: draft.quietHoursStart || '22:00',
        quietHoursEnd: draft.quietHoursEnd || '07:00',
      });
      setDraft(saved);
      toast.success('Notification preferences saved');
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <form onSubmit={submit} className="space-y-4">
      {error && <div className="rounded border border-danger/25 bg-danger-soft px-3 py-2 text-sm text-danger">{error}</div>}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <Card title={<span className="flex items-center gap-1.5"><Bell size={15} /> Delivery channels</span>}>
          <p className="mb-3 text-xs text-muted">
            A channel is only used when it is enabled here and configured on the server. Manage browser push subscriptions in the{' '}
            <Link href="/notifications" className="link">Notification Center</Link>.
          </p>
          <div className="divide-y divide-line">
            <ChannelRow
              title="In-app notifications"
              description="Bell menu and Notification Center."
              configured
              checked={draft.inAppEnabled}
              onChange={(v) => set('inAppEnabled', v)}
              on={false}
            />
            <ChannelRow
              title="Web Push (browser)"
              description={channels?.webPushConfigured ? `Configured on server · ${channels.webPushSubscriptions ?? 0} subscribed browser(s).` : 'Not configured on server (VAPID keys missing).'}
              configured={Boolean(channels?.webPushConfigured)}
              checked={draft.webPushEnabled}
              onChange={(v) => set('webPushEnabled', v)}
              on={false}
            />
            <ChannelRow
              title="Windows desktop app"
              description="Native notifications from the LIFORA desktop app while it runs."
              configured={Boolean(channels?.desktopConfigured ?? true)}
              checked={draft.desktopEnabled}
              onChange={(v) => set('desktopEnabled', v)}
              on={false}
            />
            <ChannelRow
              title="Telegram"
              description={channels?.telegramConfigured ? 'Configured on server. Enter your chat ID below.' : 'Not configured on server (bot token missing).'}
              configured={Boolean(channels?.telegramConfigured)}
              checked={draft.telegramEnabled}
              onChange={(v) => set('telegramEnabled', v)}
              on={false}
            />
            <ChannelRow
              title="Email"
              description={channels?.emailConfigured ? 'Configured on server. Sent to your account email.' : 'Not configured on server (SMTP settings missing).'}
              configured={Boolean(channels?.emailConfigured)}
              checked={draft.emailEnabled}
              onChange={(v) => set('emailEnabled', v)}
              on={false}
            />
          </div>
          <div className="mt-3">
            <label className="label" htmlFor="pref-tg-chat">Telegram chat ID</label>
            <input id="pref-tg-chat" className="input" value={draft.telegramChatId || ''} onChange={(e) => set('telegramChatId', e.target.value)} maxLength={64} placeholder="e.g. 123456789" />
            <p className="mt-1 text-2xs text-muted">Only used when Telegram is configured on the server and enabled above.</p>
          </div>
        </Card>

        <Card title="Quiet hours">
          <div className="flex items-center justify-between gap-3 rounded-md border border-line bg-canvas/40 px-3 py-2.5">
            <div>
              <div className="text-sm font-medium text-ink">Enable quiet hours</div>
              <div className="text-xs text-muted">Hold non-urgent notifications during this window.</div>
            </div>
            <Switch checked={draft.quietHoursEnabled} onChange={(v) => set('quietHoursEnabled', v)} label={<span className="sr-only">Enable quiet hours</span>} />
          </div>
          <div className="mt-3 grid grid-cols-2 gap-3">
            <div>
              <label className="label" htmlFor="pref-q-start">Start</label>
              <input id="pref-q-start" type="time" className="input" value={draft.quietHoursStart || '22:00'} onChange={(e) => set('quietHoursStart', e.target.value)} disabled={!draft.quietHoursEnabled} />
            </div>
            <div>
              <label className="label" htmlFor="pref-q-end">End</label>
              <input id="pref-q-end" type="time" className="input" value={draft.quietHoursEnd || '07:00'} onChange={(e) => set('quietHoursEnd', e.target.value)} disabled={!draft.quietHoursEnabled} />
            </div>
          </div>
          <p className="mt-2 text-xs text-muted">
            Times use your timezone ({draft.timezone || 'Asia/Dhaka'}). Overnight windows like 22:00 → 07:00 are supported.
          </p>
        </Card>

        <SoundSettingsCard />

        <PrayerRemindersCard />
      </div>
      <div className="flex justify-end">
        <button type="submit" className="btn btn-primary" disabled={saving}>
          <Save size={14} /> {saving ? 'Saving…' : 'Save notification preferences'}
        </button>
      </div>
    </form>
  );
}

function ChannelRow({
  title,
  description,
  configured,
  checked,
  onChange,
}: {
  title: string;
  description: string;
  configured: boolean;
  checked: boolean;
  onChange: (v: boolean) => void;
  on?: boolean;
}) {
  return (
    <div className="flex items-start justify-between gap-3 py-2.5">
      <div className="min-w-0">
        <div className="flex items-center gap-1.5 text-sm font-medium text-ink">
          {title}
          <StatusBadge value={configured ? 'CONFIGURED' : 'DISABLED'} />
        </div>
        <div className="mt-0.5 text-xs text-muted">{description}</div>
      </div>
      <Switch checked={checked && configured} onChange={onChange} disabled={!configured} label={<span className="sr-only">Enable {title}</span>} />
    </div>
  );
}

function SoundSettingsCard() {
  const [sound, setSound] = useState<SoundSettings>({ enabled: true, volume: 0.4 });

  useEffect(() => {
    const sync = () => setSound(getSoundSettings());
    sync();
    return onSoundSettingsChange(setSound);
  }, []);

  const update = (patch: Partial<SoundSettings>) => setSoundSettings(patch);

  return (
    <Card title={<span className="flex items-center gap-1.5"><Volume2 size={15} /> Alert sound</span>}>
      <div className="flex items-center justify-between gap-3 rounded-md border border-line bg-canvas/40 px-3 py-2.5">
        <div>
          <div className="text-sm font-medium text-ink">Play a sound for new notifications</div>
          <div className="text-xs text-muted">A short, soft chime plays in this browser and in the LIFORA desktop app.</div>
        </div>
        <Switch checked={sound.enabled} onChange={(v) => update({ enabled: v })} label={<span className="sr-only">Enable notification sound</span>} />
      </div>
      <div className="mt-4">
        <div className="flex items-center justify-between">
          <label className="label mb-0" htmlFor="sound-volume">Volume</label>
          <span className="text-xs tabular-nums text-muted">{Math.round(sound.volume * 100)}%</span>
        </div>
        <input
          id="sound-volume"
          type="range"
          min={0}
          max={100}
          value={Math.round(sound.volume * 100)}
          disabled={!sound.enabled}
          onChange={(e) => update({ volume: Number(e.target.value) / 100 })}
          className="mt-1 w-full accent-[#0f5f57]"
        />
        <div className="mt-3 flex justify-end">
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => playNotificationSound()} disabled={!sound.enabled || sound.volume === 0}>
            <Volume2 size={13} /> Test sound
          </button>
        </div>
        <p className="mt-2 text-2xs text-muted">
          Windows native toast sounds are controlled by Windows notification settings; this chime is LIFORA&apos;s own and is stored per device.
        </p>
      </div>
    </Card>
  );
}

type PrayerReminderKey = 'fajrMinutes' | 'dhuhrMinutes' | 'asrMinutes' | 'maghribMinutes' | 'ishaMinutes';
type PrayerReminderSettings = Record<PrayerReminderKey, number | null> & { timezone?: string };

const PRAYER_REMINDER_ROWS: { key: PrayerReminderKey; label: string }[] = [
  { key: 'fajrMinutes', label: 'Fajr' },
  { key: 'dhuhrMinutes', label: 'Dhuhr' },
  { key: 'asrMinutes', label: 'Asr' },
  { key: 'maghribMinutes', label: 'Maghrib' },
  { key: 'ishaMinutes', label: 'Isha' },
];

const PRAYER_OFFSET_OPTIONS = [0, 5, 10, 15, 20, 30, 45, 60];

function PrayerRemindersCard() {
  const toast = useToast();
  const [settings, setSettings] = useState<PrayerReminderSettings | null>(null);
  const [savingKey, setSavingKey] = useState<string | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);

  useEffect(() => {
    get<PrayerReminderSettings>('/api/v1/prayer-times/reminders')
      .then((s) => {
        setSettings(s);
        setLoadError(null);
      })
      .catch((err) => setLoadError(errorMessage(err)));
  }, []);

  const save = async (key: PrayerReminderKey, value: number | null) => {
    if (!settings) return;
    const next = { ...settings, [key]: value };
    setSettings(next);
    setSavingKey(key);
    try {
      const saved = await put<PrayerReminderSettings>('/api/v1/prayer-times/reminders', {
        fajrMinutes: next.fajrMinutes,
        dhuhrMinutes: next.dhuhrMinutes,
        asrMinutes: next.asrMinutes,
        maghribMinutes: next.maghribMinutes,
        ishaMinutes: next.ishaMinutes,
      });
      setSettings(saved);
      toast.success('Prayer reminder settings saved');
    } catch (err) {
      toast.error(errorMessage(err));
      try {
        setSettings(await get<PrayerReminderSettings>('/api/v1/prayer-times/reminders'));
      } catch {
        /* keep optimistic state */
      }
    } finally {
      setSavingKey(null);
    }
  };

  return (
    <Card title={<span className="flex items-center gap-1.5"><Clock size={15} /> Prayer reminders</span>}>
      <p className="mb-3 text-xs text-muted">
        Times come from your saved city and calculation method ({settings?.timezone || 'Asia/Dhaka'}). Each prayer can be turned on or off with its own reminder timing.
      </p>
      {loadError ? (
        <ErrorBox message={loadError} onRetry={() => get<PrayerReminderSettings>('/api/v1/prayer-times/reminders').then(setSettings).then(() => setLoadError(null)).catch((e) => setLoadError(errorMessage(e)))} />
      ) : !settings ? (
        <Skeleton rows={5} />
      ) : (
        <div className="divide-y divide-line">
          {PRAYER_REMINDER_ROWS.map(({ key, label }) => {
            const value = settings[key];
            const enabled = value !== null && value !== undefined;
            const selectValue = enabled ? String(value) : '10';
            return (
              <div key={key} className="flex flex-wrap items-center justify-between gap-2 py-2.5">
                <div className="flex items-center gap-2">
                  <Switch checked={enabled} onChange={(v) => save(key, v ? 10 : null)} disabled={savingKey !== null} label={<span className="sr-only">{`Enable ${label} reminder`}</span>} />
                  <span className="text-sm font-medium text-ink">{label}</span>
                </div>
                <div className="flex items-center gap-2">
                  <select
                    className="input h-8 w-36 text-xs"
                    aria-label={`${label} reminder timing`}
                    value={selectValue}
                    disabled={!enabled || savingKey !== null}
                    onChange={(e) => save(key, Number(e.target.value))}
                  >
                    {[...new Set([...PRAYER_OFFSET_OPTIONS, ...(enabled ? [value] : [])])]
                      .sort((a, b) => a - b)
                      .map((m) => (
                        <option key={m} value={String(m)}>
                          {m === 0 ? 'At prayer time' : `${m} min before`}
                        </option>
                      ))}
                  </select>
                </div>
              </div>
            );
          })}
        </div>
      )}
      <p className="mt-2 text-2xs text-muted">
        Reminders are sent once per prayer per day in Asia/Dhaka and stay active during quiet hours because they are time-critical.
      </p>
    </Card>
  );
}

/* ----------------------------------------------------------------------- AI */

function AiTab({
  prefs,
  onSave,
}: {
  prefs: Preferences;
  onSave: (patch: Partial<Preferences>) => Promise<Preferences>;
}) {
  const toast = useToast();
  const [draft, setDraft] = useState<Preferences>(prefs);
  const [status, setStatus] = useState<AnyRec | null>(null);
  const [statusError, setStatusError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setDraft(prefs);
  }, [prefs]);

  const loadStatus = useCallback(async () => {
    try {
      setStatus(await get<AnyRec>('/api/v1/ai/status'));
      setStatusError(null);
    } catch (e) {
      setStatusError(errorMessage(e));
    }
  }, []);
  useEffect(() => {
    loadStatus();
  }, [loadStatus]);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const saved = await onSave({
        aiProviderEnabled: draft.aiProviderEnabled,
        aiBaseUrl: draft.aiBaseUrl?.trim() || null,
        aiModel: draft.aiModel?.trim() || null,
        githubUsername: draft.githubUsername?.trim() || null,
      });
      setDraft(saved);
      toast.success('AI & integration settings saved');
      loadStatus();
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-4">
      <AiProviderSettings />
      <form onSubmit={submit} className="space-y-4">
        {error && <div className="rounded border border-danger/25 bg-danger-soft px-3 py-2 text-sm text-danger">{error}</div>}
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-[1fr_320px]">
        <Card title={<span className="flex items-center gap-1.5"><Bot size={15} /> AI Personal Assistant</span>}>
          <div className="flex items-start justify-between gap-3 rounded-md border border-line bg-canvas/40 px-3 py-2.5">
            <div>
              <div className="text-sm font-medium text-ink">Allow external free AI provider</div>
              <div className="mt-0.5 text-xs text-muted">
                When enabled and the server has a provider URL configured, general questions use the free OpenAI-compatible provider. Your real LIFORA data is still used to ground answers. When disabled, the private built-in engine answers everything locally.
              </div>
            </div>
            <Switch checked={draft.aiProviderEnabled} onChange={(v) => setDraft((d) => ({ ...d, aiProviderEnabled: v }))} label={<span className="sr-only">Allow external AI provider</span>} />
          </div>
          <div className="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <label className="label" htmlFor="ai-base">Provider base URL (optional)</label>
              <input id="ai-base" className="input" value={draft.aiBaseUrl || ''} onChange={(e) => setDraft((d) => ({ ...d, aiBaseUrl: e.target.value }))} maxLength={300} placeholder="https://text.pollinations.ai/openai" />
              <p className="mt-1 text-2xs text-muted">Leave empty to use the server default. Any free OpenAI-compatible endpoint works, including local Ollama.</p>
            </div>
            <div>
              <label className="label" htmlFor="ai-model">Model (optional)</label>
              <input id="ai-model" className="input" value={draft.aiModel || ''} onChange={(e) => setDraft((d) => ({ ...d, aiModel: e.target.value }))} maxLength={100} placeholder="openai" />
            </div>
          </div>
          <div className="mt-4 border-t border-line pt-4">
            <div className="mb-2 text-xs font-semibold uppercase tracking-wide text-subtle">Integrations</div>
            <label className="label" htmlFor="ai-gh">GitHub username</label>
            <input id="ai-gh" className="input" value={draft.githubUsername || ''} onChange={(e) => setDraft((d) => ({ ...d, githubUsername: e.target.value }))} maxLength={80} placeholder="e.g. arifuzzaman-hredoy" />
            <p className="mt-1 text-2xs text-muted">Used on the Career page to show your public repositories via the free GitHub API — no tokens required.</p>
          </div>
          <div className="mt-4 flex justify-end">
            <button type="submit" className="btn btn-primary" disabled={saving}>
              <Save size={14} /> {saving ? 'Saving…' : 'Save AI & integrations'}
            </button>
          </div>
        </Card>

        <Card title="Provider status">
          {statusError && <ErrorBox message={statusError} onRetry={loadStatus} />}
          {!status && !statusError ? (
            <Skeleton rows={4} />
          ) : status ? (
            <dl className="space-y-2.5 text-sm">
              <div className="flex items-center justify-between gap-2">
                <dt className="text-muted">Mode</dt>
                <dd><StatusBadge value={String(status.mode || 'local')} /></dd>
              </div>
              <div className="flex items-center justify-between gap-2">
                <dt className="text-muted">Local engine</dt>
                <dd className="font-medium text-ink">{status.localEngine ? 'Available' : 'Unavailable'}</dd>
              </div>
              <div className="flex items-center justify-between gap-2">
                <dt className="text-muted">External provider</dt>
                <dd className="font-medium text-ink">{status.externalProviderAvailable ? 'Configured' : 'Not configured'}</dd>
              </div>
              <div className="flex items-center justify-between gap-2">
                <dt className="text-muted">Your setting</dt>
                <dd className="font-medium text-ink">{status.externalProviderEnabledByUser ? 'Enabled' : 'Disabled'}</dd>
              </div>
              <div>
                <dt className="text-xs text-muted">Model</dt>
                <dd className="font-mono text-xs text-ink">{status.providerModel || '—'}</dd>
              </div>
            </dl>
          ) : null}
          <p className="mt-3 border-t border-line pt-3 text-2xs text-muted">
            No paid API keys are required. The built-in local engine works even without internet access to external AI services.
          </p>
        </Card>
      </div>

      <MemoryCard />
      </form>
    </div>
  );
}

function MemoryCard() {
  const toast = useToast();
  const confirm = useConfirm();
  const [items, setItems] = useState<AnyRec[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [content, setContent] = useState('');
  const [category, setCategory] = useState('');
  const [importance, setImportance] = useState('3');
  const [saving, setSaving] = useState(false);
  const [editing, setEditing] = useState<AnyRec | null>(null);
  const [editContent, setEditContent] = useState('');
  const [editCategory, setEditCategory] = useState('');
  const [editImportance, setEditImportance] = useState('3');

  const load = useCallback(async () => {
    try {
      setItems(await get<AnyRec[]>('/api/v1/ai/memories'));
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    }
  }, []);
  useEffect(() => {
    load();
  }, [load]);

  const add = async () => {
    if (!content.trim()) return;
    setSaving(true);
    try {
      await post('/api/v1/ai/memories', { content: content.trim(), category: category.trim() || 'GENERAL', importance: Number(importance) || 3, source: 'USER', confirmed: true });
      setContent('');
      setCategory('');
      setImportance('3');
      toast.success('Memory saved');
      load();
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  const openEdit = (m: AnyRec) => {
    setEditing(m);
    setEditContent(m.content || '');
    setEditCategory(m.category || '');
    setEditImportance(String(m.importance ?? 3));
  };

  const saveEdit = async () => {
    if (!editing) return;
    try {
      await put(`/api/v1/ai/memories/${editing.id}`, { ...editing, content: editContent.trim(), category: editCategory.trim() || 'GENERAL', importance: Number(editImportance) || 3 });
      setEditing(null);
      toast.success('Memory updated');
      load();
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  const remove = async (m: AnyRec) => {
    const ok = await confirm({
      title: 'Delete this memory?',
      message: 'The assistant will no longer use it in future conversations. This cannot be undone.',
      confirmLabel: 'Delete memory',
      danger: true,
    });
    if (!ok) return;
    try {
      await del(`/api/v1/ai/memories/${m.id}`);
      toast.success('Memory deleted');
      load();
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  return (
    <Card title={<span className="flex items-center gap-1.5"><Bot size={15} /> Assistant memory</span>}>
      <p className="mb-3 text-xs text-muted">
        Facts the assistant may use in later conversations. Only relevant memories are sent to an external provider; they never
        leave your LIFORA account otherwise. Review or remove anything you no longer want remembered.
      </p>
      <div className="flex flex-col gap-2 sm:flex-row">
        <input
          className="input flex-1"
          value={content}
          onChange={(e) => setContent(e.target.value)}
          placeholder="e.g. I prefer morning workouts and study best at night"
          maxLength={2000}
          aria-label="New memory"
        />
        <input
          className="input sm:w-[170px]"
          value={category}
          onChange={(e) => setCategory(e.target.value)}
          placeholder="Category (optional)"
          maxLength={60}
          aria-label="Memory category"
        />
        <select className="input sm:w-[120px]" value={importance} onChange={(e) => setImportance(e.target.value)} aria-label="Memory importance">
          {[1, 2, 3, 4, 5].map((n) => <option key={n} value={String(n)}>Importance {n}</option>)}
        </select>
        <button type="button" className="btn btn-primary" onClick={add} disabled={saving || !content.trim()}>
          {saving ? 'Saving…' : 'Add memory'}
        </button>
      </div>
      {error && <div className="mt-3"><ErrorBox message={error} onRetry={load} /></div>}
      {!items && !error ? (
        <div className="mt-3"><Skeleton rows={3} /></div>
      ) : !items || items.length === 0 ? (
        <p className="mt-3 text-sm text-muted">No memories yet. Say “Remember that …” in the AI chat or add one above.</p>
      ) : (
        <ul className="mt-3 divide-y divide-line rounded-md border border-line">
          {items.map((m) => (
            <li key={m.id} className="flex items-start gap-3 px-3 py-2.5">
              <div className="min-w-0 flex-1">
                <p className="text-sm text-ink">{m.content}</p>
                <p className="mt-0.5 text-2xs text-subtle">
                  {m.category || 'GENERAL'} · importance {m.importance ?? 3}/5 · {m.source || 'USER'} · {m.updatedAt ? fmtDateTime(m.updatedAt) : ''}
                </p>
              </div>
              <div className="flex shrink-0 gap-0.5">
                <button type="button" className="icon-btn h-7 w-7" onClick={() => openEdit(m)} aria-label="Edit memory">
                  <Pencil size={13} />
                </button>
                <button type="button" className="icon-btn h-7 w-7 hover:text-danger" onClick={() => remove(m)} aria-label="Delete memory">
                  <Trash2 size={13} />
                </button>
              </div>
            </li>
          ))}
        </ul>
      )}
      <Modal
        open={Boolean(editing)}
        onClose={() => setEditing(null)}
        title="Edit memory"
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setEditing(null)}>Cancel</button>
            <button type="button" className="btn btn-primary" onClick={saveEdit} disabled={!editContent.trim()}>Save memory</button>
          </>
        }
      >
        <div className="space-y-3">
          <div>
            <label className="label" htmlFor="mem-edit">Memory</label>
            <textarea id="mem-edit" className="input" rows={4} value={editContent} onChange={(e) => setEditContent(e.target.value)} maxLength={2000} />
          </div>
          <div>
            <label className="label" htmlFor="mem-cat">Category</label>
            <input id="mem-cat" className="input" value={editCategory} onChange={(e) => setEditCategory(e.target.value)} maxLength={60} />
          </div>
          <div>
            <label className="label" htmlFor="mem-imp">Importance</label>
            <select id="mem-imp" className="input" value={editImportance} onChange={(e) => setEditImportance(e.target.value)}>
              {[1, 2, 3, 4, 5].map((n) => <option key={n} value={String(n)}>{n} / 5</option>)}
            </select>
          </div>
        </div>
      </Modal>
    </Card>
  );
}

/* ----------------------------------------------------------------- Security */

function SecurityTab({ email }: { email?: string }) {
  const toast = useToast();
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [confirmPw, setConfirmPw] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [audit, setAudit] = useState<AnyRec[] | null>(null);
  const [auditError, setAuditError] = useState<string | null>(null);

  const loadAudit = useCallback(async () => {
    try {
      setAudit(await get<AnyRec[]>('/api/v1/me/audit'));
      setAuditError(null);
    } catch (e) {
      setAuditError(errorMessage(e));
    }
  }, []);
  useEffect(() => {
    loadAudit();
  }, [loadAudit]);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    if (next.length < 8) {
      setError('New password must be at least 8 characters long.');
      return;
    }
    if (next !== confirmPw) {
      setError('New password and confirmation do not match.');
      return;
    }
    setSaving(true);
    try {
      await post('/api/v1/me/password', { currentPassword: current, newPassword: next });
      toast.success('Password changed');
      setCurrent('');
      setNext('');
      setConfirmPw('');
      loadAudit();
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="grid grid-cols-1 gap-4 xl:grid-cols-[380px_1fr]">
      <Card title={<span className="flex items-center gap-1.5"><KeyRound size={15} /> Change password</span>}>
        <form onSubmit={submit} className="space-y-3" noValidate>
          {error && <div className="rounded border border-danger/25 bg-danger-soft px-3 py-2 text-sm text-danger">{error}</div>}
          <div className="text-xs text-muted">
            Signed in as <strong className="text-ink">{email}</strong>
          </div>
          <div>
            <label className="label" htmlFor="pw-current">Current password</label>
            <input id="pw-current" type="password" className="input" value={current} onChange={(e) => setCurrent(e.target.value)} autoComplete="current-password" required />
          </div>
          <div>
            <label className="label" htmlFor="pw-new">New password</label>
            <input id="pw-new" type="password" className="input" value={next} onChange={(e) => setNext(e.target.value)} autoComplete="new-password" minLength={8} maxLength={100} required />
            <p className="mt-1 text-2xs text-muted">At least 8 characters. Use a unique password you don&apos;t use elsewhere.</p>
          </div>
          <div>
            <label className="label" htmlFor="pw-confirm">Confirm new password</label>
            <input id="pw-confirm" type="password" className="input" value={confirmPw} onChange={(e) => setConfirmPw(e.target.value)} autoComplete="new-password" required />
          </div>
          <div className="flex justify-end">
            <button type="submit" className="btn btn-primary" disabled={saving || !current || !next || !confirmPw}>
              <ShieldCheck size={14} /> {saving ? 'Updating…' : 'Update password'}
            </button>
          </div>
        </form>
      </Card>

      <Card title="Recent account activity" bodyClassName="p-0">
        {!audit && !auditError ? (
          <div className="p-4"><Skeleton rows={5} /></div>
        ) : auditError ? (
          <div className="p-4"><ErrorBox message={auditError} onRetry={loadAudit} /></div>
        ) : !audit || audit.length === 0 ? (
          <Empty title="No activity recorded yet" message="Sign-ins, password changes and sensitive account actions are logged here." />
        ) : (
          <div className="overflow-x-auto">
            <table className="tbl">
              <thead>
                <tr>
                  <th>When</th>
                  <th>Action</th>
                  <th>Details</th>
                  <th>IP</th>
                </tr>
              </thead>
              <tbody>
                {audit.map((a) => (
                  <tr key={a.id}>
                    <td className="whitespace-nowrap text-xs text-muted">{fmtDateTime(a.createdAt)}</td>
                    <td><StatusBadge value={a.action} /></td>
                    <td className="text-xs">{a.details || '—'}</td>
                    <td className="text-xs text-muted">{a.ipAddress || '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </div>
  );
}

/* ------------------------------------------------------------------ Account */

function AccountTab({ email, onDeleted }: { email?: string; onDeleted: () => void }) {
  const toast = useToast();
  const confirm = useConfirm();
  const router = useRouter();
  const [exporting, setExporting] = useState(false);
  const [password, setPassword] = useState('');
  const [confirmation, setConfirmation] = useState('');
  const [deleting, setDeleting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const exportData = async () => {
    setExporting(true);
    try {
      const headers: Record<string, string> = { 'X-Requested-With': 'lifora-web', Accept: 'application/json' };
      const token = getDesktopToken();
      if (token) headers.Authorization = `Bearer ${token}`;
      const res = await fetch('/api/v1/account/export', { method: 'GET', headers, credentials: 'include', cache: 'no-store' });
      if (!res.ok) {
        throw new Error(`Export failed (${res.status})`);
      }
      const blob = await res.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `lifora-export-${isoDate()}.json`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
      toast.success('Export downloaded');
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setExporting(false);
    }
  };

  const deleteAccount = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    if (!password) {
      setError('Enter your password to continue.');
      return;
    }
    if (confirmation !== 'DELETE') {
      setError('Type DELETE exactly to confirm.');
      return;
    }
    const ok = await confirm({
      title: 'Permanently delete your account?',
      message: `This will erase your LIFORA account (${email}) and every personal record — routines, habits, tasks, health, study, career, finance, journal and settings. This cannot be undone.`,
      confirmLabel: 'Delete everything',
      danger: true,
    });
    if (!ok) return;
    setDeleting(true);
    try {
      await api('/api/v1/account', { method: 'DELETE', body: { password, confirmation } });
      toast.success('Account deleted');
      onDeleted();
      try {
        window.localStorage.removeItem('lifora_desktop_token');
      } catch {
        /* ignore */
      }
      router.replace('/login');
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setDeleting(false);
    }
  };

  const canDelete = useMemo(() => password.length > 0 && confirmation === 'DELETE' && !deleting, [password, confirmation, deleting]);

  return (
    <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
      <Card title={<span className="flex items-center gap-1.5"><Download size={15} /> Export your data</span>}>
        <p className="text-sm text-muted">
          Download a complete JSON copy of everything stored in your LIFORA account — profile, preferences, routines, habits, tasks, goals, health, academics, career, learning, finance, social, wellness, journal, notifications, automations and AI conversations.
        </p>
        <div className="mt-3 flex justify-start">
          <button className="btn btn-primary" onClick={exportData} disabled={exporting}>
            <Download size={14} /> {exporting ? 'Preparing export…' : 'Download JSON export'}
          </button>
        </div>
        <p className="mt-2 text-2xs text-muted">Your export contains sensitive personal data. Store it somewhere safe.</p>
      </Card>

      <Card title={<span className="flex items-center gap-1.5 text-danger"><Trash2 size={15} /> Delete account</span>} className="border-danger/30">
        <div className="mb-3 flex items-start gap-2 rounded border border-danger/25 bg-danger-soft px-3 py-2.5 text-xs text-danger">
          <Database size={15} className="mt-0.5 shrink-0" />
          <span>
            Deleting your account is permanent and irreversible. All records in every LIFORA module are erased immediately. Export your data first if you might want it later.
          </span>
        </div>
        <form onSubmit={deleteAccount} className="space-y-3" noValidate>
          {error && <div className="rounded border border-danger/25 bg-danger-soft px-3 py-2 text-sm text-danger">{error}</div>}
          <div>
            <label className="label" htmlFor="del-pw">Your password</label>
            <input id="del-pw" type="password" className="input" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="current-password" />
          </div>
          <div>
            <label className="label" htmlFor="del-confirm">Type <strong>DELETE</strong> to confirm</label>
            <input id="del-confirm" className="input" value={confirmation} onChange={(e) => setConfirmation(e.target.value)} placeholder="DELETE" autoComplete="off" spellCheck={false} />
          </div>
          <div className="flex justify-end">
            <button type="submit" className="btn btn-danger" disabled={!canDelete}>
              <Trash2 size={14} /> {deleting ? 'Deleting…' : 'Delete my account permanently'}
            </button>
          </div>
        </form>
      </Card>
    </div>
  );
}
