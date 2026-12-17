import { escapeHtml } from './ui';

export type PageResult<T> = { items: T[]; total: number; pages: number };

export function heading(title: string, subtitle: string, actions = '') {
  return `<header class="page-intro">
    <div><div class="eyebrow"><span class="eyebrow-line"></span>CARE OPERATIONS</div>
    <h1>${escapeHtml(title)}</h1><p>${escapeHtml(subtitle)}</p></div>
    <div class="intro-actions">${actions}</div>
  </header>`;
}

export function pager(page: number, data: PageResult<unknown>) {
  if (data.pages < 2) return '';
  return `<div class="page-controls">
    <button class="button-secondary" data-step="-1" ${page === 0 ? 'disabled' : ''}>Previous</button>
    <span>Page ${page + 1} of ${Number(data.pages)}</span>
    <button class="button-secondary" data-step="1" ${page + 1 >= data.pages ? 'disabled' : ''}>Next</button>
  </div>`;
}

export function dateTime(input: string | null) {
  if (!input) return 'Time unavailable';
  const date = new Date(input);
  return Number.isNaN(date.valueOf()) ? 'Time unavailable'
    : new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' }).format(date);
}

export function showError(target: HTMLElement, cause: unknown, retry?: () => void) {
  target.innerHTML = `<div class="notice error" role="alert"><span></span>
    ${retry ? '<button class="button-secondary">Refresh</button>' : ''}</div>`;
  target.querySelector('span')!.textContent = cause instanceof Error ? cause.message : 'Unable to load data.';
  if (retry) target.querySelector('button')!.addEventListener('click', retry);
}

export function notice(target: HTMLElement, message: string) {
  target.innerHTML = '<div class="notice" role="status"></div>';
  target.firstElementChild!.textContent = message;
}

export const refreshButton = '<button type="button" id="refresh" class="button-secondary">↻ Refresh</button>';
