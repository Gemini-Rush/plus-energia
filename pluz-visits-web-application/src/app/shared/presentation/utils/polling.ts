import { DestroyRef, inject } from '@angular/core';
import { environment } from '../../../../environments/environment';

/** Runs `task` now and every refresh interval while the component lives (live data without websockets). */
export function poll(task: () => void, intervalMs = environment.refreshIntervalMs): void {
  const destroyRef = inject(DestroyRef);
  task();
  const id = setInterval(() => {
    if (typeof document === 'undefined' || document.visibilityState === 'visible') task();
  }, intervalMs);
  destroyRef.onDestroy(() => clearInterval(id));
}
