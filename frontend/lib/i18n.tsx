'use client';

import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { DomTranslator } from '@/components/dom-translator';

export type Lang = 'en' | 'bn';

type Dict = Record<string, string>;

const en: Dict = {
  'app.tagline': 'Organize Your Life. Build Better Habits. Become Better Every Day.',
  'app.tagline2': 'One System. Every Goal. A Better You.',
  'nav.dashboard': 'Dashboard',
  'nav.routine': 'Daily Routine',
  'nav.habits': 'Habit Tracker',
  'nav.health': 'Health & Fitness',
  'nav.care': 'Personal Care',
  'nav.academics': 'Academics',
  'nav.career': 'Career',
  'nav.english': 'English & Reading',
  'nav.finance': 'Finance',
  'nav.personal': 'Personal Development',
  'nav.social': 'Social',
  'nav.wellness': 'Digital Wellness',
  'nav.tasks': 'Task Management',
  'nav.ai': 'AI Assistant',
  'nav.automations': 'Automation Center',
  'nav.notifications': 'Notifications',
  'nav.calendar': 'Calendar',
  'nav.reports': 'Reports & Analytics',
  'nav.settings': 'Settings',
  'group.overview': 'Overview',
  'group.daily': 'Daily Life',
  'group.growth': 'Growth',
  'group.productivity': 'Productivity',
  'group.system': 'System',
  'common.save': 'Save',
  'common.cancel': 'Cancel',
  'common.delete': 'Delete',
  'common.edit': 'Edit',
  'common.add': 'Add',
  'common.search': 'Search',
  'common.loading': 'Loading…',
  'common.actions': 'Actions',
  'common.signOut': 'Sign out',
  'common.viewAll': 'View all',
  'common.confirm': 'Confirm',
  'common.saving': 'Saving…',
  'auth.login': 'Sign in',
  'auth.register': 'Create account',
  'auth.email': 'Email',
  'auth.password': 'Password',
  'auth.fullName': 'Full name',
  'auth.welcome': 'Welcome back',
  'auth.welcomeSub': 'Sign in to continue to your personal life management system.',
  'auth.createTitle': 'Create your LIFORA account',
  'auth.createSub': 'Start organizing your routine, habits, goals, health, finance and more.',
  'auth.noAccount': "Don't have an account?",
  'auth.haveAccount': 'Already have an account?',
  'dash.goodMorning': 'Good morning',
  'dash.goodAfternoon': 'Good afternoon',
  'dash.goodEvening': 'Good evening',
  'dash.customize': 'Customize',
  'dash.refresh': 'Refresh',
  'shell.searchPlaceholder': 'Search tasks, habits, goals, notes…',
  'shell.quickAdd': 'Quick add task',
  'shell.notifications': 'Notifications',
  'shell.markAllRead': 'Mark all as read',
  'shell.noNotifications': 'No notifications yet',
  'common.language': 'Language',
};

const bn: Dict = {
  'app.tagline': 'জীবনকে গুছিয়ে নিন। ভালো অভ্যাস গড়ুন। প্রতিদিন আরও ভালো হোন।',
  'app.tagline2': 'একটি সিস্টেম। সব লক্ষ্য। আরও ভালো একটি আপনি।',
  'nav.dashboard': 'ড্যাশবোর্ড',
  'nav.routine': 'দৈনিক রুটিন',
  'nav.habits': 'অভ্যাস ট্র্যাকার',
  'nav.health': 'স্বাস্থ্য ও ফিটনেস',
  'nav.care': 'ব্যক্তিগত যত্ন',
  'nav.academics': 'একাডেমিক',
  'nav.career': 'ক্যারিয়ার',
  'nav.english': 'ইংরেজি ও পড়াশোনা',
  'nav.finance': 'আর্থিক ব্যবস্থাপনা',
  'nav.personal': 'ব্যক্তিগত বিকাশ',
  'nav.social': 'সামাজিক',
  'nav.wellness': 'ডিজিটাল সুস্থতা',
  'nav.tasks': 'টাস্ক ম্যানেজমেন্ট',
  'nav.ai': 'এআই সহকারী',
  'nav.automations': 'অটোমেশন সেন্টার',
  'nav.notifications': 'নোটিফিকেশন',
  'nav.calendar': 'ক্যালেন্ডার',
  'nav.reports': 'রিপোর্ট ও বিশ্লেষণ',
  'nav.settings': 'সেটিংস',
  'group.overview': 'সারসংক্ষেপ',
  'group.daily': 'দৈনন্দিন জীবন',
  'group.growth': 'বিকাশ',
  'group.productivity': 'উৎপাদনশীলতা',
  'group.system': 'সিস্টেম',
  'common.save': 'সংরক্ষণ করুন',
  'common.cancel': 'বাতিল করুন',
  'common.delete': 'মুছে ফেলুন',
  'common.edit': 'সম্পাদনা করুন',
  'common.add': 'যোগ করুন',
  'common.search': 'খুঁজুন',
  'common.loading': 'লোড হচ্ছে…',
  'common.actions': 'কার্যক্রম',
  'common.signOut': 'সাইন আউট',
  'common.viewAll': 'সব দেখুন',
  'common.confirm': 'নিশ্চিত করুন',
  'common.saving': 'সংরক্ষণ হচ্ছে…',
  'auth.login': 'সাইন ইন',
  'auth.register': 'অ্যাকাউন্ট তৈরি করুন',
  'auth.email': 'ইমেইল',
  'auth.password': 'পাসওয়ার্ড',
  'auth.fullName': 'পুরো নাম',
  'auth.welcome': 'আবারও স্বাগতম',
  'auth.welcomeSub': 'আপনার ব্যক্তিগত জীবন ব্যবস্থাপনা সিস্টেমে প্রবেশ করতে সাইন ইন করুন।',
  'auth.createTitle': 'আপনার LIFORA অ্যাকাউন্ট তৈরি করুন',
  'auth.createSub': 'রুটিন, অভ্যাস, লক্ষ্য, স্বাস্থ্য, আর্থিক ব্যবস্থাপনা ও আরও অনেক কিছু গুছিয়ে রাখা শুরু করুন।',
  'auth.noAccount': 'অ্যাকাউন্ট নেই?',
  'auth.haveAccount': 'ইতিমধ্যে অ্যাকাউন্ট আছে?',
  'dash.goodMorning': 'শুভ সকাল',
  'dash.goodAfternoon': 'শুভ অপরাহ্ন',
  'dash.goodEvening': 'শুভ সন্ধ্যা',
  'dash.customize': 'সাজান',
  'dash.refresh': 'রিফ্রেশ',
  'shell.searchPlaceholder': 'টাস্ক, অভ্যাস, লক্ষ্য, নোট খুঁজুন…',
  'shell.quickAdd': 'দ্রুত টাস্ক যোগ করুন',
  'shell.notifications': 'নোটিফিকেশন',
  'shell.markAllRead': 'সব পঠিত করুন',
  'shell.noNotifications': 'এখনো কোনো নোটিফিকেশন নেই',
  'common.language': 'ভাষা',
};

const dicts: Record<Lang, Dict> = { en, bn };

type I18nContextValue = {
  lang: Lang;
  setLang: (l: Lang) => void;
  t: (key: string) => string;
};

const I18nContext = createContext<I18nContextValue>({ lang: 'en', setLang: () => {}, t: (k) => en[k] || k });

export function I18nProvider({ children }: { children: React.ReactNode }) {
  const [lang, setLangState] = useState<Lang>('en');

  useEffect(() => {
    try {
      const saved = window.localStorage.getItem('lifora_lang');
      if (saved === 'bn' || saved === 'en') setLangState(saved);
      if (saved) document.documentElement.lang = saved;
    } catch {
      /* ignore */
    }
    const onLang = (e: Event) => {
      const detail = (e as CustomEvent).detail;
      if (detail === 'bn' || detail === 'en') {
        setLangState(detail);
        try {
          window.localStorage.setItem('lifora_lang', detail);
        } catch {
          /* ignore */
        }
        if (typeof document !== 'undefined') document.documentElement.lang = detail;
      }
    };
    window.addEventListener('lifora:lang', onLang);
    return () => window.removeEventListener('lifora:lang', onLang);
  }, []);

  const setLang = useCallback((l: Lang) => {
    setLangState(l);
    try {
      window.localStorage.setItem('lifora_lang', l);
    } catch {
      /* ignore */
    }
    if (typeof document !== 'undefined') document.documentElement.lang = l;
    if (typeof window !== 'undefined') window.dispatchEvent(new CustomEvent('lifora:lang', { detail: l }));
  }, []);

  const t = useCallback(
    (key: string) => {
      const d = dicts[lang] || en;
      return d[key] ?? en[key] ?? key;
    },
    [lang],
  );

  const value = useMemo(() => ({ lang, setLang, t }), [lang, setLang, t]);
  return (
    <I18nContext.Provider value={value}>
      <DomTranslator lang={lang} />
      {children}
    </I18nContext.Provider>
  );
}

export function useI18n() {
  return useContext(I18nContext);
}
