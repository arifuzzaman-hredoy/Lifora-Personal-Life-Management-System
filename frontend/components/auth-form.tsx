'use client';

import React, { useEffect, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { Eye, EyeOff, Loader2, Lock, Mail, User as UserIcon } from 'lucide-react';
import { useAuth } from '@/lib/auth';
import { errorMessage } from '@/lib/api';
import { useI18n } from '@/lib/i18n';
import { LanguageToggle } from './language-toggle';

function BrandMark() {
  return (
    <div className="flex items-center gap-2.5">
      <img src="/brand/lifora-logo.jpg" alt="LIFORA logo" width={36} height={36} className="h-9 w-9 rounded-md bg-white object-contain ring-1 ring-line" />
      <span className="text-lg font-semibold tracking-tight text-ink">LIFORA</span>
    </div>
  );
}

export function AuthForm({ mode }: { mode: 'login' | 'register' }) {
  const { login, register, user, loading } = useAuth();
  const { t } = useI18n();
  const router = useRouter();
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [showPw, setShowPw] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  useEffect(() => {
    if (!loading && user) router.replace('/dashboard');
  }, [loading, user, router]);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    const fe: Record<string, string> = {};
    if (mode === 'register' && !fullName.trim()) fe.fullName = 'Full name is required';
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) fe.email = 'Enter a valid email address';
    if (password.length < 8) fe.password = 'Password must be at least 8 characters';
    if (mode === 'register' && confirm !== password) fe.confirm = 'Passwords do not match';
    setFieldErrors(fe);
    if (Object.keys(fe).length) return;

    setSubmitting(true);
    try {
      if (mode === 'login') await login(email.trim(), password);
      else await register(fullName.trim(), email.trim(), password);
      router.replace('/dashboard');
    } catch (err) {
      const f = (err as { fieldErrors?: Record<string, string> }).fieldErrors;
      if (f && Object.keys(f).length) setFieldErrors(f);
      setError(errorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="flex min-h-screen flex-col bg-canvas">
      <header className="flex items-center justify-between px-5 py-4 sm:px-8">
        <BrandMark />
        <LanguageToggle />
      </header>
      <main className="flex flex-1 items-center justify-center px-4 pb-12 pt-4">
        <div className="grid w-full max-w-4xl overflow-hidden rounded-lg border border-line bg-surface shadow-card md:grid-cols-[1.05fr_1fr]">
          <section className="hidden flex-col justify-between border-r border-line bg-canvas/60 p-8 md:flex">
            <div>
              <p className="text-2xs font-semibold uppercase tracking-wider text-accent">Personal Life Management &amp; Automation System</p>
              <h1 className="mt-3 text-2xl font-semibold leading-snug tracking-tight text-ink">
                Organize Your Life.
                <br />
                Build Better Habits.
                <br />
                Become Better Every Day.
              </h1>
              <p className="mt-4 max-w-sm text-sm text-muted">
                One system for your routine, habits, health, academics, career, finance, reading, goals, tasks and more — with automation that respects your permissions.
              </p>
            </div>
            <ul className="mt-8 grid grid-cols-2 gap-x-4 gap-y-2 text-sm text-ink">
              {['Daily routine & habits', 'Health, care & sleep', 'Academics & career', 'Finance & budgets', 'Reading & vocabulary', 'Tasks, calendar & goals', 'AI assistant', 'Automation center'].map((item) => (
                <li key={item} className="flex items-center gap-2">
                  <span className="h-1.5 w-1.5 shrink-0 rounded-full bg-accent" />
                  {item}
                </li>
              ))}
            </ul>
            <p className="mt-8 text-xs text-muted">One System. Every Goal. A Better You.</p>
          </section>

          <section className="p-6 sm:p-8">
            <h2 className="text-lg font-semibold tracking-tight text-ink">{mode === 'login' ? t('auth.welcome') : t('auth.createTitle')}</h2>
            <p className="mt-1 text-sm text-muted">{mode === 'login' ? t('auth.welcomeSub') : t('auth.createSub')}</p>

            {error && (
              <div className="mt-4 rounded-md border border-danger/25 bg-danger-soft px-3 py-2.5 text-sm text-danger" role="alert">
                {error}
              </div>
            )}

            <form onSubmit={submit} className="mt-5 space-y-3.5" noValidate>
              {mode === 'register' && (
                <div>
                  <label className="label" htmlFor="af-name">
                    {t('auth.fullName')} <span className="text-danger">*</span>
                  </label>
                  <div className="relative">
                    <UserIcon size={15} className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-subtle" />
                    <input
                      id="af-name"
                      className="input pl-8"
                      value={fullName}
                      onChange={(e) => setFullName(e.target.value)}
                      placeholder="e.g. Arifuzzaman Hredoy"
                      autoComplete="name"
                      maxLength={120}
                    />
                  </div>
                  {fieldErrors.fullName && <p className="mt-1 text-2xs text-danger">{fieldErrors.fullName}</p>}
                </div>
              )}
              <div>
                <label className="label" htmlFor="af-email">
                  {t('auth.email')} <span className="text-danger">*</span>
                </label>
                <div className="relative">
                  <Mail size={15} className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-subtle" />
                  <input
                    id="af-email"
                    type="email"
                    className="input pl-8"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="you@example.com"
                    autoComplete="email"
                    maxLength={190}
                  />
                </div>
                {fieldErrors.email && <p className="mt-1 text-2xs text-danger">{fieldErrors.email}</p>}
              </div>
              <div>
                <label className="label" htmlFor="af-password">
                  {t('auth.password')} <span className="text-danger">*</span>
                </label>
                <div className="relative">
                  <Lock size={15} className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-subtle" />
                  <input
                    id="af-password"
                    type={showPw ? 'text' : 'password'}
                    className="input pl-8 pr-9"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    placeholder={mode === 'register' ? 'At least 8 characters' : 'Your password'}
                    autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
                    maxLength={100}
                  />
                  <button
                    type="button"
                    onClick={() => setShowPw((s) => !s)}
                    className="absolute right-1.5 top-1/2 -translate-y-1/2 rounded p-1 text-subtle hover:text-ink"
                    aria-label={showPw ? 'Hide password' : 'Show password'}
                  >
                    {showPw ? <EyeOff size={15} /> : <Eye size={15} />}
                  </button>
                </div>
                {fieldErrors.password && <p className="mt-1 text-2xs text-danger">{fieldErrors.password}</p>}
              </div>
              {mode === 'register' && (
                <div>
                  <label className="label" htmlFor="af-confirm">
                    Confirm password <span className="text-danger">*</span>
                  </label>
                  <div className="relative">
                    <Lock size={15} className="pointer-events-none absolute left-2.5 top-1/2 -translate-y-1/2 text-subtle" />
                    <input
                      id="af-confirm"
                      type={showPw ? 'text' : 'password'}
                      className="input pl-8"
                      value={confirm}
                      onChange={(e) => setConfirm(e.target.value)}
                      placeholder="Repeat your password"
                      autoComplete="new-password"
                      maxLength={100}
                    />
                  </div>
                  {fieldErrors.confirm && <p className="mt-1 text-2xs text-danger">{fieldErrors.confirm}</p>}
                </div>
              )}
              <button type="submit" className="btn btn-primary w-full" disabled={submitting}>
                {submitting && <Loader2 size={15} className="animate-spin" />}
                {submitting ? (mode === 'login' ? 'Signing in…' : 'Creating account…') : mode === 'login' ? t('auth.login') : t('auth.register')}
              </button>
            </form>

            <p className="mt-5 text-center text-sm text-muted">
              {mode === 'login' ? (
                <>
                  {t('auth.noAccount')}{' '}
                  <Link href="/register" className="link font-medium">
                    {t('auth.register')}
                  </Link>
                </>
              ) : (
                <>
                  {t('auth.haveAccount')}{' '}
                  <Link href="/login" className="link font-medium">
                    {t('auth.login')}
                  </Link>
                </>
              )}
            </p>
            <p className="mt-6 border-t border-line pt-4 text-center text-2xs text-subtle">Secure session · Your data belongs to you · Export or delete anytime</p>
          </section>
        </div>
      </main>
    </div>
  );
}
