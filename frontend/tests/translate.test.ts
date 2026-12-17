import { describe, expect, it } from 'vitest';
import { translateUiText, hasPhrase } from '@/lib/i18n/translate';

describe('phrase dictionary translator', () => {
  it('keeps English untouched', () => {
    expect(translateUiText('Add task', 'en')).toBe('Add task');
  });

  it('translates exact UI phrases and trims whitespace while preserving it', () => {
    expect(translateUiText('Add task', 'bn')).toBe('টাস্ক যোগ করুন');
    expect(translateUiText('  Cancel  ', 'bn')).toBe('  বাতিল করুন  ');
    expect(translateUiText('tasks', 'bn')).toBe(translateUiText('Tasks', 'bn'));
  });

  it('applies dynamic templates with captured values', () => {
    expect(hasPhrase('Add task')).toBe(true);
    const out = translateUiText('12m ago', 'bn');
    expect(out).toBe('12 মিনিট আগে');
    expect(translateUiText('Delete Budget', 'bn')).toBe('মুছুন বাজেট');
    expect(translateUiText('Enable Fajr reminder', 'bn')).toBe('ফজর রিমাইন্ডার চালু করুন');
  });

  it('leaves unknown text, pure symbols and Bangla text unchanged', () => {
    expect(translateUiText('Some completely unknown sentence xyzzy', 'bn')).toBe('Some completely unknown sentence xyzzy');
    expect(translateUiText('12345', 'bn')).toBe('12345');
    expect(translateUiText('টাস্ক যোগ করুন', 'bn')).toBe('টাস্ক যোগ করুন');
  });
});
