'use client';

import React, { useState } from 'react';
import { Plus } from 'lucide-react';
import { errorMessage, post } from '@/lib/api';
import { isoDate } from '@/lib/format';
import { useToast } from '@/lib/toast';
import { useI18n } from '@/lib/i18n';
import { Modal } from './ui';

export function QuickAddTask({ compact = false }: { compact?: boolean }) {
  const toast = useToast();
  const { t } = useI18n();
  const [open, setOpen] = useState(false);
  const [title, setTitle] = useState('');
  const [dueDate, setDueDate] = useState(isoDate());
  const [dueTime, setDueTime] = useState('');
  const [priority, setPriority] = useState('MEDIUM');
  const [category, setCategory] = useState('Personal');
  const [saving, setSaving] = useState(false);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim()) {
      toast.error('Task title is required');
      return;
    }
    setSaving(true);
    try {
      await post('/api/v1/tasks', {
        title: title.trim(),
        priority,
        status: 'TODO',
        dueDate: dueDate || null,
        dueTime: dueTime ? `${dueTime}:00` : null,
        category: category.trim() || 'Personal',
        recurrence: 'NONE',
        reminderMinutes: 15,
      });
      toast.success('Task added');
      setTitle('');
      setDueTime('');
      setOpen(false);
      window.dispatchEvent(new CustomEvent('lifora:data-changed'));
    } catch (err) {
      toast.error(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      {compact ? (
        <button className="btn btn-primary btn-sm" onClick={() => setOpen(true)}>
          <Plus size={14} /> {t('shell.quickAdd')}
        </button>
      ) : (
        <button className="btn btn-primary" onClick={() => setOpen(true)}>
          <Plus size={15} /> {t('shell.quickAdd')}
        </button>
      )}
      <Modal
        open={open}
        onClose={() => !saving && setOpen(false)}
        title="Quick add task"
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setOpen(false)} disabled={saving}>
              Cancel
            </button>
            <button type="submit" form="quick-task-form" className="btn btn-primary" disabled={saving}>
              {saving ? 'Saving…' : 'Add task'}
            </button>
          </>
        }
      >
        <form id="quick-task-form" onSubmit={submit} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <div className="sm:col-span-2">
            <label className="label" htmlFor="qt-title">
              Task title <span className="text-danger">*</span>
            </label>
            <input id="qt-title" className="input" value={title} onChange={(e) => setTitle(e.target.value)} placeholder="e.g. Submit lab report" autoFocus maxLength={200} />
          </div>
          <div>
            <label className="label" htmlFor="qt-date">
              Due date
            </label>
            <input id="qt-date" type="date" className="input" value={dueDate} onChange={(e) => setDueDate(e.target.value)} />
          </div>
          <div>
            <label className="label" htmlFor="qt-time">
              Due time
            </label>
            <input id="qt-time" type="time" className="input" value={dueTime} onChange={(e) => setDueTime(e.target.value)} />
          </div>
          <div>
            <label className="label" htmlFor="qt-priority">
              Priority
            </label>
            <select id="qt-priority" className="input" value={priority} onChange={(e) => setPriority(e.target.value)}>
              <option value="LOW">Low</option>
              <option value="MEDIUM">Medium</option>
              <option value="HIGH">High</option>
              <option value="URGENT">Urgent</option>
            </select>
          </div>
          <div>
            <label className="label" htmlFor="qt-category">
              Category
            </label>
            <input id="qt-category" className="input" value={category} onChange={(e) => setCategory(e.target.value)} placeholder="Personal" />
          </div>
        </form>
      </Modal>
    </>
  );
}
