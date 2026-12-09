import type { App } from 'vue';
import { reportFrontendError } from '@/service/api';

let reported = 0;
let windowStarted = Date.now();

function send(message: string, stack?: string) {
  const now = Date.now();
  if (now - windowStarted > 60_000) {
    windowStarted = now;
    reported = 0;
  }
  if (reported >= 10) return;
  reported += 1;
  void reportFrontendError({
    message: message.slice(0, 1000),
    stack: stack?.slice(0, 20000),
    pageUrl: typeof location === 'undefined' ? '' : location.href,
    userAgent: typeof navigator === 'undefined' ? '' : navigator.userAgent
  });
}

/** Capture Vue and global errors and post them to the in-app error log. */
export function setupErrorReporter(app: App) {
  app.config.errorHandler = (error, _instance, info) => {
    const err = error as Error;
    // eslint-disable-next-line no-console
    console.error(error);
    send(`${err?.message || String(error)} (${info})`, err?.stack);
  };

  if (typeof window !== 'undefined') {
    window.addEventListener('error', event => {
      send(event.message, event.error?.stack);
    });
    window.addEventListener('unhandledrejection', event => {
      const reason = event.reason as Error | undefined;
      send(reason?.message || String(event.reason), reason?.stack);
    });
  }
}
