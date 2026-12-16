'use client';

/**
 * Notification alert sound settings.
 *
 * Stored per device (localStorage) because sound is a device-level preference:
 * the desktop app and each browser can have a different speaker/volume setup.
 */

export type SoundSettings = { enabled: boolean; volume: number };

const ENABLED_KEY = 'lifora_sound_enabled';
const VOLUME_KEY = 'lifora_sound_volume';
const EVENT = 'lifora:sound-changed';
const SOUND_URL = '/sounds/notification.wav';

const DEFAULTS: SoundSettings = { enabled: true, volume: 0.4 };

let audio: HTMLAudioElement | null = null;

export function getSoundSettings(): SoundSettings {
  if (typeof window === 'undefined') return { ...DEFAULTS };
  try {
    const rawEnabled = window.localStorage.getItem(ENABLED_KEY);
    const rawVolume = window.localStorage.getItem(VOLUME_KEY);
    const volume = rawVolume === null ? DEFAULTS.volume : Number(rawVolume);
    return {
      enabled: rawEnabled === null ? DEFAULTS.enabled : rawEnabled === 'true',
      volume: Number.isFinite(volume) ? Math.min(1, Math.max(0, volume)) : DEFAULTS.volume,
    };
  } catch {
    return { ...DEFAULTS };
  }
}

export function setSoundSettings(patch: Partial<SoundSettings>): SoundSettings {
  if (typeof window === 'undefined') return { ...DEFAULTS };
  const next = { ...getSoundSettings(), ...patch };
  next.volume = Math.min(1, Math.max(0, next.volume));
  try {
    window.localStorage.setItem(ENABLED_KEY, String(next.enabled));
    window.localStorage.setItem(VOLUME_KEY, String(next.volume));
  } catch {
    /* ignore storage errors */
  }
  window.dispatchEvent(new CustomEvent(EVENT, { detail: next }));
  return next;
}

export function onSoundSettingsChange(handler: (settings: SoundSettings) => void): () => void {
  if (typeof window === 'undefined') return () => {};
  const listener = (e: Event) => {
    const detail = (e as CustomEvent<SoundSettings>).detail;
    handler(detail ?? getSoundSettings());
  };
  window.addEventListener(EVENT, listener);
  return () => window.removeEventListener(EVENT, listener);
}

/** Plays the short two-tone chime if sound is enabled. Silently ignores autoplay restrictions. */
export function playNotificationSound(): void {
  if (typeof window === 'undefined') return;
  const { enabled, volume } = getSoundSettings();
  if (!enabled || volume <= 0) return;
  try {
    if (!audio) {
      audio = new Audio(SOUND_URL);
      audio.preload = 'auto';
    }
    audio.volume = volume;
    audio.currentTime = 0;
    const played = audio.play();
    if (played && typeof played.catch === 'function') played.catch(() => {});
  } catch {
    /* sound is a non-critical enhancement */
  }
}
