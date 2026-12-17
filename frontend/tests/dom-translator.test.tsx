import React, { useState } from 'react';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { I18nProvider, useI18n } from '@/lib/i18n';

function Demo() {
  const { setLang } = useI18n();
  const [count, setCount] = useState(1);
  return (
    <div>
      <span data-testid="static">Add task</span>
      <span data-testid="attr" title="Add task">
        label
      </span>
      <span data-testid="dynamic">{count}m ago</span>
      <button onClick={() => setLang('bn')}>to-bn</button>
      <button onClick={() => setLang('en')}>to-en</button>
      <button data-testid="inc" onClick={() => setCount((c) => c + 1)}>
        inc
      </button>
    </div>
  );
}

describe('DomTranslator', () => {
  beforeEach(() => {
    window.localStorage.clear();
    document.documentElement.lang = 'en';
  });
  afterEach(() => cleanup());

  it('translates visible text and attributes, tracks React updates and restores English', async () => {
    render(
      <I18nProvider>
        <Demo />
      </I18nProvider>,
    );
    expect(screen.getByTestId('static')).toHaveTextContent('Add task');
    expect(screen.getByTestId('attr')).toHaveAttribute('title', 'Add task');

    await userEvent.click(screen.getByText('to-bn'));
    await waitFor(() => expect(screen.getByTestId('static')).toHaveTextContent('টাস্ক যোগ করুন'));
    expect(screen.getByTestId('attr')).toHaveAttribute('title', 'টাস্ক যোগ করুন');
    expect(screen.getByTestId('dynamic')).toHaveTextContent('1 মিনিট আগে');
    expect(document.documentElement.lang).toBe('bn');

    await userEvent.click(screen.getByTestId('inc'));
    await waitFor(() => expect(screen.getByTestId('dynamic')).toHaveTextContent('2 মিনিট আগে'));

    await userEvent.click(screen.getByText('to-en'));
    await waitFor(() => expect(screen.getByTestId('static')).toHaveTextContent('Add task'));
    expect(screen.getByTestId('attr')).toHaveAttribute('title', 'Add task');
    expect(screen.getByTestId('dynamic')).toHaveTextContent('2m ago');
  });
});
