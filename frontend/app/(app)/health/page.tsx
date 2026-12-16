'use client';

import React, { useState } from 'react';
import { Droplets, Dumbbell, HeartPulse, Plus, Trash2, Utensils } from 'lucide-react';
import { del, errorMessage, post } from '@/lib/api';
import { useApi } from '@/lib/hooks';
import { useToast } from '@/lib/toast';
import { fmtDate, fmtMinutes, fmtNumber, fmtTime12, isoDate } from '@/lib/format';
import { BarChart, Card, Empty, ErrorBox, PageHeader, Progress, Skeleton, Stat, StatusBadge, Tabs } from '@/components/ui';
import { ResourceManager } from '@/components/resource-manager';

type AnyRec = Record<string, any>;
type TabKey = 'overview' | 'workouts' | 'meals' | 'water' | 'sleep' | 'exercises';

export default function HealthPage() {
  const [tab, setTab] = useState<TabKey>('overview');
  return (
    <div>
      <PageHeader
        title="Health & Fitness"
        subtitle="Track workouts, meals, water and sleep for your own awareness. LIFORA is a wellness tracker and does not provide medical advice or diagnosis."
      />
      <Tabs<TabKey>
        value={tab}
        onChange={setTab}
        tabs={[
          { value: 'overview', label: 'Overview' },
          { value: 'workouts', label: 'Workouts' },
          { value: 'meals', label: 'Meals' },
          { value: 'water', label: 'Water' },
          { value: 'sleep', label: 'Sleep' },
          { value: 'exercises', label: 'Exercise library' },
        ]}
      />
      <div className="mt-4">
        {tab === 'overview' && <OverviewTab />}
        {tab === 'workouts' && <WorkoutsTab />}
        {tab === 'meals' && <MealsTab />}
        {tab === 'water' && <WaterTab />}
        {tab === 'sleep' && <SleepTab />}
        {tab === 'exercises' && <ExercisesTab />}
      </div>
    </div>
  );
}

function OverviewTab() {
  const [date, setDate] = useState(isoDate());
  const { data, loading, error, reload } = useApi<AnyRec>(`/api/v1/health/overview?date=${date}`, [date]);
  if (loading && !data) return <Card><Skeleton rows={5} /></Card>;
  if (error && !data) return <ErrorBox message={error} onRetry={() => reload()} />;
  if (!data) return null;
  const waterPct = Math.min(100, ((data.waterMl || 0) / Math.max(1, data.waterGoalMl || 2000)) * 100);
  const week: AnyRec[] = data.lastSevenDays || [];
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="section-title">Daily health overview</h2>
        <input type="date" className="input h-8 w-[150px] text-xs" value={date} max={isoDate()} onChange={(e) => setDate(e.target.value || isoDate())} aria-label="Health overview date" />
      </div>
      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Workouts completed" value={`${data.workoutsCompleted}/${data.workoutsPlanned}`} hint={`${fmtMinutes(data.workoutMinutes || 0)} · ${fmtNumber(data.caloriesBurned || 0)} kcal burned`} icon={<Dumbbell size={15} />} />
        <Stat label="Water" value={`${fmtNumber(data.waterMl || 0)} ml`} hint={`${Math.round(waterPct)}% of ${fmtNumber(data.waterGoalMl || 2000)} ml goal`} icon={<Droplets size={15} />} tone={waterPct >= 100 ? 'accent' : 'default'} />
        <Stat label="Meals & calories" value={fmtNumber(data.caloriesConsumed || 0)} hint={`${data.mealsLogged || 0} meals · ${fmtNumber(data.proteinG || 0, 1)} g protein`} icon={<Utensils size={15} />} />
        <Stat label="Sleep" value={data.sleepMinutes ? fmtMinutes(data.sleepMinutes) : '—'} hint={data.sleepQuality ? `Quality ${data.sleepQuality}/5` : 'Not logged'} icon={<HeartPulse size={15} />} />
      </div>
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <Card title="Water — last 7 days">
          <BarChart data={week.map((d) => ({ label: String(d.date).slice(8, 10), value: d.waterMl || 0 }))} format={(v) => `${v} ml`} />
        </Card>
        <Card title="Workout minutes — last 7 days">
          <BarChart data={week.map((d) => ({ label: String(d.date).slice(8, 10), value: d.workoutMinutes || 0 }))} format={(v) => `${v} min`} tone="muted" />
        </Card>
        <Card title="Sleep minutes — last 7 days">
          <BarChart data={week.map((d) => ({ label: String(d.date).slice(8, 10), value: d.sleepMinutes || 0 }))} format={(v) => `${v} min`} />
        </Card>
      </div>
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <Card title="Today's workouts" bodyClassName="p-0">
          {(data.todayWorkouts || []).length === 0 ? (
            <Empty title="No workouts logged for this day" message="Log a workout from the Workouts tab." icon={<Dumbbell size={18} />} />
          ) : (
            <ul className="divide-y divide-line">
              {data.todayWorkouts.map((w: AnyRec) => (
                <li key={w.id} className="flex items-center justify-between gap-2 px-4 py-2.5 text-sm">
                  <div>
                    <div className="font-medium">{w.title}</div>
                    <div className="text-xs text-muted">{[w.workoutType, fmtMinutes(w.durationMinutes), w.caloriesBurned ? `${w.caloriesBurned} kcal` : null].filter(Boolean).join(' · ')}</div>
                  </div>
                  <StatusBadge value={w.status} />
                </li>
              ))}
            </ul>
          )}
        </Card>
        <Card title="Today's meals" bodyClassName="p-0">
          {(data.todayMeals || []).length === 0 ? (
            <Empty title="No meals logged for this day" message="Log meals from the Meals tab." icon={<Utensils size={18} />} />
          ) : (
            <ul className="divide-y divide-line">
              {data.todayMeals.map((m: AnyRec) => (
                <li key={m.id} className="flex items-center justify-between gap-2 px-4 py-2.5 text-sm">
                  <div className="min-w-0">
                    <div className="truncate font-medium">{m.description || m.mealType}</div>
                    <div className="text-xs text-muted">{m.mealType}{m.calories ? ` · ${m.calories} kcal` : ''}{m.proteinG ? ` · ${fmtNumber(m.proteinG, 1)} g protein` : ''}</div>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>
      <p className="text-xs text-muted">Water progress today: {fmtNumber(data.waterMl || 0)} ml of {fmtNumber(data.waterGoalMl || 2000)} ml goal</p>
      <Progress value={waterPct} />
    </div>
  );
}

function WorkoutsTab() {
  return (
    <ResourceManager<AnyRec>
      resource="workouts"
      title="Workouts"
      createLabel="Log workout"
      emptyTitle="No workouts yet"
      emptyMessage="Log a workout with type, duration and intensity to build your fitness history."
      searchText={(w) => `${w.title} ${w.workoutType || ''} ${w.notes || ''}`}
      searchPlaceholder="Search workouts…"
      defaultValues={{ workoutDate: isoDate(), status: 'PLANNED', durationMinutes: 30, intensity: 'MODERATE', workoutType: 'STRENGTH' }}
      fields={[
        { key: 'title', label: 'Workout title', required: true, placeholder: 'e.g. Upper body strength' },
        { key: 'workoutDate', label: 'Date', type: 'date', required: true },
        { key: 'startTime', label: 'Start time', type: 'time' },
        { key: 'durationMinutes', label: 'Duration (minutes)', type: 'number', required: true, min: 1, max: 1440, default: 30 },
        {
          key: 'workoutType',
          label: 'Type',
          type: 'select',
          options: ['STRENGTH', 'CARDIO', 'HIIT', 'YOGA', 'STRETCHING', 'SPORTS', 'WALKING', 'RUNNING', 'CYCLING', 'OTHER'].map((v) => ({ value: v, label: v.charAt(0) + v.slice(1).toLowerCase() })),
          default: 'STRENGTH',
        },
        {
          key: 'intensity',
          label: 'Intensity',
          type: 'select',
          options: [
            { value: 'LIGHT', label: 'Light' },
            { value: 'MODERATE', label: 'Moderate' },
            { value: 'VIGOROUS', label: 'Vigorous' },
          ],
          default: 'MODERATE',
        },
        { key: 'caloriesBurned', label: 'Calories burned (optional)', type: 'number', min: 0, max: 20000 },
        {
          key: 'status',
          label: 'Status',
          type: 'select',
          options: [
            { value: 'PLANNED', label: 'Planned' },
            { value: 'COMPLETED', label: 'Completed' },
            { value: 'SKIPPED', label: 'Skipped' },
          ],
          default: 'PLANNED',
        },
        { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
      ]}
      columns={[
        { key: 'title', label: 'Workout' },
        { key: 'workoutDate', label: 'Date', render: (w) => fmtDate(w.workoutDate) },
        { key: 'workoutType', label: 'Type', render: (w) => <StatusBadge value={w.workoutType} /> },
        { key: 'durationMinutes', label: 'Duration', render: (w) => fmtMinutes(w.durationMinutes) },
        { key: 'intensity', label: 'Intensity' },
        { key: 'status', label: 'Status', render: (w) => <StatusBadge value={w.status} /> },
      ]}
    />
  );
}

function MealsTab() {
  return (
    <ResourceManager<AnyRec>
      resource="meals"
      title="Meals"
      createLabel="Log meal"
      emptyTitle="No meals logged"
      emptyMessage="Log what you eat to see calories and protein totals in your health overview."
      searchText={(m) => `${m.description || ''} ${m.mealType || ''} ${m.notes || ''}`}
      searchPlaceholder="Search meals…"
      defaultValues={{ mealDate: isoDate(), mealType: 'BREAKFAST' }}
      fields={[
        { key: 'mealDate', label: 'Date', type: 'date', required: true },
        {
          key: 'mealType',
          label: 'Meal',
          type: 'select',
          options: ['BREAKFAST', 'LUNCH', 'DINNER', 'SNACK'].map((v) => ({ value: v, label: v.charAt(0) + v.slice(1).toLowerCase() })),
          default: 'BREAKFAST',
        },
        { key: 'description', label: 'Description', required: true, placeholder: 'e.g. Rice, dal, fish, salad', full: true },
        { key: 'calories', label: 'Calories (kcal)', type: 'number', min: 0, max: 20000 },
        { key: 'proteinG', label: 'Protein (g)', type: 'number', min: 0, max: 2000, step: '0.1' },
        { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
      ]}
      columns={[
        { key: 'mealDate', label: 'Date', render: (m) => fmtDate(m.mealDate) },
        { key: 'mealType', label: 'Meal', render: (m) => <StatusBadge value={m.mealType} /> },
        { key: 'description', label: 'Description' },
        { key: 'calories', label: 'Calories', render: (m) => (m.calories ? `${m.calories} kcal` : '—') },
        { key: 'proteinG', label: 'Protein', render: (m) => (m.proteinG ? `${fmtNumber(m.proteinG, 1)} g` : '—') },
      ]}
    />
  );
}

function WaterTab() {
  const toast = useToast();
  const [date, setDate] = useState(isoDate());
  const { data: summary, loading, error, reload } = useApi<AnyRec>(`/api/v1/water/summary?date=${date}`, [date]);
  const [amount, setAmount] = useState('250');
  const [busy, setBusy] = useState(false);

  const addWater = async (ml: number) => {
    setBusy(true);
    try {
      await post('/api/v1/water', { logDate: date, amountMl: ml });
      toast.success(`Added ${ml} ml`);
      reload(true);
      window.dispatchEvent(new CustomEvent('lifora:data-changed'));
    } catch (e) {
      toast.error(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  const remove = async (id: number) => {
    try {
      await del(`/api/v1/water/${id}`);
      toast.success('Entry removed');
      reload(true);
      window.dispatchEvent(new CustomEvent('lifora:data-changed'));
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  const pct = summary ? Math.min(100, (summary.totalMl / Math.max(1, summary.goalMl || 2000)) * 100) : 0;

  return (
    <div className="space-y-4">
      <Card>
        <div className="flex flex-wrap items-end justify-between gap-3">
          <div>
            <div className="text-xs text-muted">Water intake on {fmtDate(date, { long: true })}</div>
            <div className="mt-1 text-2xl font-semibold tabular-nums text-ink">
              {fmtNumber(summary?.totalMl || 0)} <span className="text-sm font-normal text-muted">/ {fmtNumber(summary?.goalMl || 2000)} ml</span>
            </div>
            <Progress value={pct} className="mt-2 w-64 max-w-full" />
          </div>
          <div className="flex flex-wrap items-end gap-2">
            <div>
              <label className="label" htmlFor="water-date">Date</label>
              <input id="water-date" type="date" className="input h-9 w-[150px]" value={date} max={isoDate()} onChange={(e) => setDate(e.target.value || isoDate())} />
            </div>
            <button className="btn btn-secondary" disabled={busy} onClick={() => addWater(250)}>
              +250 ml
            </button>
            <button className="btn btn-secondary" disabled={busy} onClick={() => addWater(500)}>
              +500 ml
            </button>
          </div>
        </div>
        <div className="mt-4 flex flex-wrap items-end gap-2 border-t border-line pt-4">
          <div className="w-36">
            <label className="label" htmlFor="water-custom">Custom amount (ml)</label>
            <input id="water-custom" type="number" min={1} max={5000} className="input" value={amount} onChange={(e) => setAmount(e.target.value)} />
          </div>
          <button
            className="btn btn-primary"
            disabled={busy || !Number(amount)}
            onClick={() => {
              const ml = Math.round(Number(amount));
              if (ml > 0) addWater(ml);
            }}
          >
            <Plus size={15} /> Add water
          </button>
        </div>
      </Card>

      <Card title="Entries for this day" bodyClassName="p-0">
        {loading && !summary ? (
          <div className="p-4"><Skeleton rows={3} /></div>
        ) : error && !summary ? (
          <div className="p-4"><ErrorBox message={error} onRetry={() => reload()} /></div>
        ) : !summary?.entries?.length ? (
          <Empty title="No water logged on this day" message="Use the quick buttons above to add a glass." icon={<Droplets size={18} />} />
        ) : (
          <ul className="divide-y divide-line">
            {summary.entries.map((w: AnyRec) => (
              <li key={w.id} className="flex items-center justify-between gap-2 px-4 py-2.5 text-sm">
                <span className="flex items-center gap-2">
                  <Droplets size={14} className="text-accent" /> <strong className="tabular-nums">{fmtNumber(w.amountMl)} ml</strong>
                </span>
                <button className="icon-btn h-7 w-7 hover:text-danger" onClick={() => remove(w.id)} title="Remove entry" aria-label="Remove water entry">
                  <Trash2 size={13} />
                </button>
              </li>
            ))}
          </ul>
        )}
      </Card>
    </div>
  );
}

function SleepTab() {
  return (
    <ResourceManager<AnyRec>
      resource="sleep-records"
      title="Sleep records"
      createLabel="Log sleep"
      emptyTitle="No sleep records yet"
      emptyMessage="Log bedtime, wake time and quality to see sleep trends on your health overview."
      searchText={(s) => `${s.sleepDate} ${s.notes || ''}`}
      searchPlaceholder="Search sleep records…"
      defaultValues={{ sleepDate: isoDate(), quality: 3 }}
      fields={[
        { key: 'sleepDate', label: 'Sleep date (night of)', type: 'date', required: true },
        { key: 'bedtime', label: 'Bedtime', type: 'time', required: true },
        { key: 'wakeTime', label: 'Wake time', type: 'time', required: true },
        { key: 'durationMinutes', label: 'Duration (minutes)', type: 'number', min: 0, max: 1440, help: 'Leave empty to calculate from bedtime and wake time on the server if supported.' },
        { key: 'quality', label: 'Quality (1–5)', type: 'number', min: 1, max: 5, default: 3 },
        { key: 'notes', label: 'Notes', type: 'textarea', rows: 2 },
      ]}
      columns={[
        { key: 'sleepDate', label: 'Date', render: (s) => fmtDate(s.sleepDate) },
        { key: 'bedtime', label: 'Bedtime', render: (s) => fmtTime12(s.bedtime) || '—' },
        { key: 'wakeTime', label: 'Wake time', render: (s) => fmtTime12(s.wakeTime) || '—' },
        { key: 'durationMinutes', label: 'Duration', render: (s) => (s.durationMinutes ? fmtMinutes(s.durationMinutes) : '—') },
        { key: 'quality', label: 'Quality', render: (s) => (s.quality ? `${s.quality}/5` : '—') },
      ]}
    />
  );
}

function ExercisesTab() {
  const { data, loading, error, reload } = useApi<AnyRec[]>('/api/v1/exercises');
  const [q, setQ] = useState('');
  const list = (data || []).filter((e) => `${e.name} ${e.category || ''} ${e.muscleGroup || ''} ${e.equipment || ''}`.toLowerCase().includes(q.toLowerCase()));
  return (
    <Card
      title={`Exercise library (${list.length})`}
      action={<input className="input h-8 w-[200px] text-xs" placeholder="Filter exercises…" value={q} onChange={(e) => setQ(e.target.value)} aria-label="Filter exercises" />}
      bodyClassName="p-0"
    >
      {loading && !data ? (
        <div className="p-4"><Skeleton rows={4} /></div>
      ) : error && !data ? (
        <div className="p-4"><ErrorBox message={error} onRetry={() => reload()} /></div>
      ) : list.length === 0 ? (
        <Empty title="No exercises found" message="Try a different search term." />
      ) : (
        <div className="overflow-x-auto">
          <table className="tbl">
            <thead>
              <tr>
                <th>Exercise</th>
                <th>Category</th>
                <th>Muscle group</th>
                <th>Equipment</th>
              </tr>
            </thead>
            <tbody>
              {list.map((e) => (
                <tr key={e.id}>
                  <td>
                    <div className="font-medium">{e.name}</div>
                    {e.description && <div className="text-xs text-muted">{e.description}</div>}
                  </td>
                  <td><StatusBadge value={e.category} /></td>
                  <td className="text-muted">{e.muscleGroup || '—'}</td>
                  <td className="text-muted">{e.equipment || '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Card>
  );
}
