'use client';

import React, { createContext, useCallback, useContext, useMemo, useRef, useState } from 'react';
import { AlertTriangle, X } from 'lucide-react';

type ConfirmOptions = {
  title: string;
  message?: string;
  confirmLabel?: string;
  cancelLabel?: string;
  danger?: boolean;
};

type ConfirmFn = (opts: ConfirmOptions) => Promise<boolean>;

const ConfirmContext = createContext<ConfirmFn>(async () => false);

export function ConfirmProvider({ children }: { children: React.ReactNode }) {
  const [options, setOptions] = useState<ConfirmOptions | null>(null);
  const resolver = useRef<((v: boolean) => void) | null>(null);

  const confirm = useCallback<ConfirmFn>((opts) => {
    setOptions(opts);
    return new Promise<boolean>((resolve) => {
      resolver.current = resolve;
    });
  }, []);

  const close = useCallback((result: boolean) => {
    resolver.current?.(result);
    resolver.current = null;
    setOptions(null);
  }, []);

  const value = useMemo(() => confirm, [confirm]);

  return (
    <ConfirmContext.Provider value={value}>
      {children}
      {options && (
        <div className="fixed inset-0 z-[110] flex items-center justify-center bg-ink/40 p-4" role="dialog" aria-modal="true" aria-label={options.title}>
          <div className="w-full max-w-md rounded-lg border border-line bg-surface shadow-pop">
            <div className="flex items-start gap-3 p-4">
              {options.danger && (
                <div className="mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-md bg-danger-soft text-danger">
                  <AlertTriangle size={16} />
                </div>
              )}
              <div className="min-w-0 flex-1">
                <h2 className="text-sm font-semibold text-ink">{options.title}</h2>
                {options.message && <p className="mt-1 text-sm text-muted">{options.message}</p>}
              </div>
              <button onClick={() => close(false)} className="icon-btn" aria-label="Close">
                <X size={15} />
              </button>
            </div>
            <div className="flex justify-end gap-2 border-t border-line px-4 py-3">
              <button className="btn btn-secondary" onClick={() => close(false)}>
                {options.cancelLabel || 'Cancel'}
              </button>
              <button className={`btn ${options.danger ? 'btn-danger' : 'btn-primary'}`} onClick={() => close(true)} autoFocus>
                {options.confirmLabel || 'Confirm'}
              </button>
            </div>
          </div>
        </div>
      )}
    </ConfirmContext.Provider>
  );
}

export function useConfirm(): ConfirmFn {
  return useContext(ConfirmContext);
}
