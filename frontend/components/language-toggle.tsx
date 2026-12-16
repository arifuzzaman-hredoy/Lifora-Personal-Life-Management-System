'use client';

import { Languages } from 'lucide-react';
import { useI18n } from '@/lib/i18n';

export function LanguageToggle({ compact = false }: { compact?: boolean }) {
  const { lang, setLang } = useI18n();
  return (
    <button
      type="button"
      onClick={() => setLang(lang === 'en' ? 'bn' : 'en')}
      className={compact ? 'icon-btn' : 'btn btn-secondary btn-sm'}
      title={lang === 'en' ? 'বাংলায় দেখুন' : 'View in English'}
      aria-label="Toggle language"
    >
      <Languages size={15} />
      {!compact && <span>{lang === 'en' ? 'বাংলা' : 'English'}</span>}
    </button>
  );
}
