'use client';

import { Languages } from 'lucide-react';
import { useI18n } from '@/lib/i18n';
import { useAuth } from '@/lib/auth';

export function LanguageToggle({ compact = false }: { compact?: boolean }) {
  const { lang, setLang } = useI18n();
  const { user, updatePrefs } = useAuth();
  const toggle = () => {
    const next = lang === 'en' ? 'bn' : 'en';
    setLang(next);
    // Persist the choice on the account so the browser and desktop app stay in sync.
    if (user) {
      updatePrefs({ interfaceLanguage: next }).catch(() => {
        /* preference sync is best-effort; the local choice is still stored */
      });
    }
  };
  return (
    <button
      type="button"
      onClick={toggle}
      className={compact ? 'icon-btn' : 'btn btn-secondary btn-sm'}
      title={lang === 'en' ? 'বাংলায় দেখুন' : 'View in English'}
      aria-label="Toggle language"
    >
      <Languages size={15} />
      {!compact && <span>{lang === 'en' ? 'বাংলা' : 'English'}</span>}
    </button>
  );
}
