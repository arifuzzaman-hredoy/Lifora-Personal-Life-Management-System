import type { Metadata, Viewport } from 'next';
import { Noto_Sans_Bengali } from 'next/font/google';
import './globals.css';
import { Providers } from '@/components/providers';

const bengali = Noto_Sans_Bengali({
  subsets: ['bengali'],
  weight: ['400', '500', '600', '700'],
  variable: '--font-bengali',
  display: 'swap',
});

export const metadata: Metadata = {
  title: {
    default: 'LIFORA — Personal Life Management & Automation System',
    template: '%s · LIFORA',
  },
  description: 'Organize Your Life. Build Better Habits. Become Better Every Day. LIFORA is one system for every goal.',
  applicationName: 'LIFORA',
  manifest: '/manifest.webmanifest',
  icons: { icon: '/icon.svg' },
};

export const viewport: Viewport = {
  width: 'device-width',
  initialScale: 1,
  themeColor: '#0f5f57',
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en" className={bengali.variable}>
      <body>
        <Providers>{children}</Providers>
      </body>
    </html>
  );
}
