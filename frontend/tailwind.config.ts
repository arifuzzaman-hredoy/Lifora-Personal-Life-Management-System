import type { Config } from 'tailwindcss';

const config: Config = {
  content: ['./app/**/*.{ts,tsx}', './components/**/*.{ts,tsx}', './lib/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        canvas: '#f3f4f2',
        surface: '#ffffff',
        line: '#e2e5e1',
        'line-strong': '#cfd4ce',
        ink: '#1a1f1d',
        muted: '#667085',
        subtle: '#98a2b3',
        accent: {
          DEFAULT: '#0f5f57',
          hover: '#0b4a44',
          soft: '#e8f1ef',
          ink: '#0a3f3a',
        },
        danger: { DEFAULT: '#b42318', soft: '#fef3f2' },
        warn: { DEFAULT: '#b54708', soft: '#fffaeb' },
        ok: { DEFAULT: '#157347', soft: '#ecfdf3' },
      },
      borderRadius: {
        DEFAULT: '6px',
        md: '6px',
        lg: '8px',
      },
      boxShadow: {
        card: '0 1px 2px rgba(16, 24, 40, 0.04)',
        pop: '0 8px 24px rgba(16, 24, 40, 0.12)',
      },
      fontSize: {
        '2xs': ['11px', '16px'],
      },
    },
  },
  plugins: [],
};

export default config;
