import React from 'react';
import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { I18nProvider, useI18n } from '@/lib/i18n';

function Probe() {
  const { lang, setLang, t } = useI18n();
  return (
    <div>
      <span data-testid="lang">{lang}</span>
      <span data-testid="label">{t('nav.dashboard')}</span>
      <button onClick={() => setLang(lang === 'en' ? 'bn' : 'en')}>toggle</button>
    </div>
  );
}

describe('i18n', () => {
  it('switches between English and Bangla, persists and updates the document language', async () => {
    window.localStorage.clear();
    render(
      <I18nProvider>
        <Probe />
      </I18nProvider>,
    );
    expect(screen.getByTestId('label')).toHaveTextContent('Dashboard');
    await userEvent.click(screen.getByRole('button', { name: 'toggle' }));
    expect(screen.getByTestId('lang')).toHaveTextContent('bn');
    expect(screen.getByTestId('label')).toHaveTextContent('ড্যাশবোর্ড');
    expect(window.localStorage.getItem('lifora_lang')).toBe('bn');
    expect(document.documentElement.lang).toBe('bn');
  });
});
