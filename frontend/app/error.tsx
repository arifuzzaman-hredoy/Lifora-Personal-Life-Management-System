'use client';

import { useEffect } from 'react';

export default function Error({ error, reset }: { error: Error & { digest?: string }; reset: () => void }) {
  useEffect(() => {
    // Client-side errors are also visible through browser diagnostics; the digest links to the server log entry.
    console.error('LIFORA UI error', error.digest || error.message);
  }, [error]);

  return (
    <div className="flex min-h-[60vh] items-center justify-center p-6">
      <div className="w-full max-w-md rounded-lg border border-line bg-surface p-6 text-center shadow-sm">
        <h1 className="text-lg font-semibold text-ink">Something went wrong</h1>
        <p className="mt-2 text-sm text-muted">
          The page could not be displayed. Your data is safe. Try again, or open another page from the sidebar.
        </p>
        {error.digest && <p className="mt-2 text-2xs text-subtle">Reference: {error.digest}</p>}
        <button className="btn btn-primary mt-4" onClick={reset}>
          Try again
        </button>
      </div>
    </div>
  );
}
