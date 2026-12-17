'use client';

import React, { useEffect, useMemo, useState } from 'react';
import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import {
  BarChart3,
  Bell,
  BookOpen,
  Bot,
  Briefcase,
  CalendarClock,
  CalendarDays,
  CheckSquare,
  ChevronDown,
  GraduationCap,
  HeartPulse,
  LayoutDashboard,
  ListChecks,
  LogOut,
  Menu,
  MonitorSmartphone,
  Plus,
  Search,
  Settings,
  ShowerHead,
  UserRound,
  Users,
  Wallet,
  Workflow,
  X,
} from 'lucide-react';
import { useAuth } from '@/lib/auth';
import { useI18n } from '@/lib/i18n';
import { initials } from '@/lib/format';
import { Loading } from './ui';
import { SearchDialog } from './search-dialog';
import { NotificationsBell } from './notifications-bell';
import { QuickAddTask } from './quick-add';
import { LanguageToggle } from './language-toggle';

type NavItem = { href: string; labelKey: string; icon: React.ComponentType<{ size?: number; className?: string }> };

const NAV: { groupKey: string; items: NavItem[] }[] = [
  {
    groupKey: 'group.overview',
    items: [{ href: '/dashboard', labelKey: 'nav.dashboard', icon: LayoutDashboard }],
  },
  {
    groupKey: 'group.daily',
    items: [
      { href: '/routine', labelKey: 'nav.routine', icon: CalendarClock },
      { href: '/habits', labelKey: 'nav.habits', icon: ListChecks },
      { href: '/health', labelKey: 'nav.health', icon: HeartPulse },
      { href: '/care', labelKey: 'nav.care', icon: ShowerHead },
      { href: '/finance', labelKey: 'nav.finance', icon: Wallet },
    ],
  },
  {
    groupKey: 'group.growth',
    items: [
      { href: '/academics', labelKey: 'nav.academics', icon: GraduationCap },
      { href: '/career', labelKey: 'nav.career', icon: Briefcase },
      { href: '/english', labelKey: 'nav.english', icon: BookOpen },
      { href: '/personal', labelKey: 'nav.personal', icon: UserRound },
      { href: '/social', labelKey: 'nav.social', icon: Users },
    ],
  },
  {
    groupKey: 'group.productivity',
    items: [
      { href: '/tasks', labelKey: 'nav.tasks', icon: CheckSquare },
      { href: '/calendar', labelKey: 'nav.calendar', icon: CalendarDays },
      { href: '/ai', labelKey: 'nav.ai', icon: Bot },
      { href: '/automations', labelKey: 'nav.automations', icon: Workflow },
      { href: '/wellness', labelKey: 'nav.wellness', icon: MonitorSmartphone },
    ],
  },
  {
    groupKey: 'group.system',
    items: [
      { href: '/reports', labelKey: 'nav.reports', icon: BarChart3 },
      { href: '/notifications', labelKey: 'nav.notifications', icon: Bell },
      { href: '/settings', labelKey: 'nav.settings', icon: Settings },
    ],
  },
];

export function AppShell({ children }: { children: React.ReactNode }) {
  const { user, prefs, loading, logout } = useAuth();
  const { t } = useI18n();
  const pathname = usePathname();
  const router = useRouter();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [searchOpen, setSearchOpen] = useState(false);
  const [profileOpen, setProfileOpen] = useState(false);

  useEffect(() => {
    if (!loading && !user) router.replace('/login');
  }, [loading, user, router]);

  useEffect(() => {
    setMobileOpen(false);
    setProfileOpen(false);
  }, [pathname]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setSearchOpen(true);
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, []);

  const currentLabel = useMemo(() => {
    for (const g of NAV) {
      for (const item of g.items) {
        if (pathname === item.href || pathname.startsWith(item.href + '/')) return t(item.labelKey);
      }
    }
    return '';
  }, [pathname, t]);

  if (loading || !user) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-canvas">
        <Loading label="Loading your workspace…" />
      </div>
    );
  }

  const handleLogout = async () => {
    await logout();
    router.replace('/login');
  };

  const sidebar = (
    <div className="flex h-full flex-col">
      <div className="flex h-14 shrink-0 items-center justify-between border-b border-line px-4">
        <Link href="/dashboard" className="flex items-center gap-2">
          <img src="/brand/lifora-logo.jpg" alt="" width={28} height={28} className="h-7 w-7 rounded bg-white object-contain ring-1 ring-line" />
          <span className="text-base font-semibold tracking-tight text-ink">LIFORA</span>
        </Link>
        <button className="icon-btn lg:hidden" onClick={() => setMobileOpen(false)} aria-label="Close navigation">
          <X size={16} />
        </button>
      </div>
      <nav className="flex-1 overflow-y-auto px-2.5 py-3" aria-label="Main navigation">
        {NAV.map((group) => (
          <div key={group.groupKey} className="mb-4">
            <div className="mb-1 px-2 text-[10px] font-semibold uppercase tracking-wider text-subtle">{t(group.groupKey)}</div>
            <div className="space-y-0.5">
              {group.items.map((item) => {
                const Icon = item.icon;
                const active = pathname === item.href || pathname.startsWith(item.href + '/');
                return (
                  <Link
                    key={item.href}
                    href={item.href}
                    aria-current={active ? 'page' : undefined}
                    className={`flex items-center gap-2.5 rounded px-2 py-1.5 text-sm transition-colors ${
                      active ? 'bg-accent-soft font-medium text-accent-ink' : 'text-ink/80 hover:bg-canvas hover:text-ink'
                    }`}
                  >
                    <Icon size={16} className={active ? 'shrink-0 text-accent' : 'shrink-0 text-muted'} />
                    <span className="truncate">{t(item.labelKey)}</span>
                  </Link>
                );
              })}
            </div>
          </div>
        ))}
      </nav>
      <div className="border-t border-line p-3">
        <div className="rounded border border-line bg-canvas/60 px-2.5 py-2 text-2xs leading-relaxed text-muted">
          <div className="font-medium text-ink">LIFORA v1.0</div>
          One System. Every Goal. A Better You.
        </div>
      </div>
    </div>
  );

  return (
    <div className="flex h-screen overflow-hidden bg-canvas">
      <aside className="hidden w-60 shrink-0 border-r border-line bg-surface lg:block">{sidebar}</aside>
      {mobileOpen && (
        <div className="fixed inset-0 z-[70] lg:hidden">
          <div className="absolute inset-0 bg-ink/40" onClick={() => setMobileOpen(false)} />
          <aside className="absolute inset-y-0 left-0 w-64 border-r border-line bg-surface shadow-pop">{sidebar}</aside>
        </div>
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex h-14 shrink-0 items-center gap-2 border-b border-line bg-surface px-3 sm:px-5">
          <button className="icon-btn lg:hidden" onClick={() => setMobileOpen(true)} aria-label="Open navigation">
            <Menu size={18} />
          </button>
          <span className="hidden min-w-0 truncate text-sm font-medium text-ink sm:block md:hidden">{currentLabel}</span>
          <button
            onClick={() => setSearchOpen(true)}
            className="flex h-9 min-w-0 flex-1 items-center gap-2 rounded border border-line bg-canvas/60 px-2.5 text-left text-sm text-muted transition-colors hover:border-line-strong hover:bg-canvas sm:max-w-md"
            aria-label="Open global search"
          >
            <Search size={15} className="shrink-0 text-subtle" />
            <span className="hidden flex-1 truncate sm:block">{t('shell.searchPlaceholder')}</span>
            <span className="flex-1 truncate sm:hidden">Search…</span>
            <kbd className="hidden shrink-0 rounded border border-line bg-surface px-1.5 py-0.5 text-[10px] font-medium text-subtle sm:block">Ctrl K</kbd>
          </button>
          <div className="ml-auto flex items-center gap-1.5">
            <div className="hidden sm:block">
              <QuickAddTask compact />
            </div>
            <div className="sm:hidden">
              <QuickAddTask compact />
            </div>
            <NotificationsBell />
            <LanguageToggle compact />
            <div className="relative">
              <button
                onClick={() => setProfileOpen((o) => !o)}
                className="flex items-center gap-1.5 rounded border border-transparent px-1.5 py-1 hover:border-line hover:bg-canvas"
                aria-label="Account menu"
                aria-expanded={profileOpen}
              >
                <span className="flex h-7 w-7 items-center justify-center rounded-full bg-accent-soft text-xs font-semibold text-accent-ink">{initials(user.fullName)}</span>
                <span className="hidden max-w-[130px] truncate text-sm font-medium text-ink xl:block">{user.fullName}</span>
                <ChevronDown size={14} className="hidden text-subtle xl:block" />
              </button>
              {profileOpen && (
                <>
                  <div className="fixed inset-0 z-40" onClick={() => setProfileOpen(false)} />
                  <div className="absolute right-0 top-11 z-50 w-60 overflow-hidden rounded-lg border border-line bg-surface shadow-pop">
                    <div className="border-b border-line px-3.5 py-3">
                      <div className="truncate text-sm font-medium text-ink">{user.fullName}</div>
                      <div className="truncate text-xs text-muted">{user.email}</div>
                      {prefs?.timezone && <div className="mt-1 text-2xs text-subtle">{prefs.timezone}</div>}
                    </div>
                    <div className="p-1">
                      <Link href="/settings" className="flex items-center gap-2 rounded px-2.5 py-2 text-sm text-ink hover:bg-canvas">
                        <Settings size={15} className="text-muted" /> {t('nav.settings')}
                      </Link>
                      <button onClick={handleLogout} className="flex w-full items-center gap-2 rounded px-2.5 py-2 text-left text-sm text-ink hover:bg-canvas">
                        <LogOut size={15} className="text-muted" /> {t('common.signOut')}
                      </button>
                    </div>
                  </div>
                </>
              )}
            </div>
          </div>
        </header>

        <main className="flex-1 overflow-y-auto">
          <div className="mx-auto w-full max-w-[1440px] p-4 sm:p-5 lg:p-6">{children}</div>
        </main>
      </div>

      <SearchDialog open={searchOpen} onClose={() => setSearchOpen(false)} />
    </div>
  );
}
