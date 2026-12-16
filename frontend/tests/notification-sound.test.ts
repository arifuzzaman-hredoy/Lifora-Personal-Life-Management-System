import { beforeEach, describe, expect, it, vi } from 'vitest';
import { getSoundSettings, onSoundSettingsChange, setSoundSettings } from '@/lib/notification-sound';

describe('notification sound settings', () => {
  beforeEach(() => {
    window.localStorage.clear();
  });

  it('uses safe defaults when nothing is stored', () => {
    expect(getSoundSettings()).toEqual({ enabled: true, volume: 0.4 });
  });

  it('persists settings and clamps the volume', () => {
    setSoundSettings({ enabled: false, volume: 4 });
    expect(getSoundSettings()).toEqual({ enabled: false, volume: 1 });
    expect(window.localStorage.getItem('lifora_sound_enabled')).toBe('false');
    setSoundSettings({ volume: -1 });
    expect(getSoundSettings().volume).toBe(0);
  });

  it('notifies subscribers and stops after unsubscribe', () => {
    const handler = vi.fn();
    const off = onSoundSettingsChange(handler);
    setSoundSettings({ volume: 0.6 });
    expect(handler).toHaveBeenCalled();
    off();
    setSoundSettings({ volume: 0.7 });
    expect(handler).toHaveBeenCalledTimes(1);
  });
});
