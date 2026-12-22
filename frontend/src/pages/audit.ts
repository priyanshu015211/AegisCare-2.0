import { api } from '../api/client';
import { escapeHtml, panelHeader } from '../components/ui';
import { showError, dateTime } from '../components/workspace';

interface Entry {
  number: number; at: number; actor: string; action: string; reference: string; outcome: string; site: string;
}

export async function renderAudit(container: HTMLElement, network: boolean, before?: number) {
  container.innerHTML = '<p role="status">Loading events…</p>';
  try {
    const events = await api.get<Entry[]>('/admin/audit' + (before ? '?before=' + before : ''));
    container.innerHTML = `<section class="panel">
      ${panelHeader('Access history', 'Recent requests and changes · Local time')}
      <div class="action-bar">
        ${network ? '<button id="verify" class="button-secondary">Verify journal</button>' : ''}
        ${before ? '<button id="latest" class="button-secondary">Newest events</button>' : ''}
        ${events.length === 50 ? '<button id="older" class="button-secondary">Older events</button>' : ''}
      </div><p id="audit-check" class="setup-secret" role="status" hidden></p>
      <div class="work-list">${events.map(event => `<article class="account-card">
        <div><strong>${escapeHtml(event.action)}</strong> · ${escapeHtml(event.outcome)}
        <small>#${event.number} · ${dateTime(new Date(event.at).toISOString())}</small>
        <small>Actor ${escapeHtml(event.actor || '—')} · Clinic ${escapeHtml(event.site || '—')}</small>
        ${event.reference !== '-' ? `<small>Record ${escapeHtml(event.reference)}</small>` : ''}</div>
      </article>`).join('') || '<p>No earlier events.</p>'}</div></section>`;
    container.querySelector('#older')?.addEventListener('click', () => void renderAudit(container, network, events.at(-1)!.number));
    container.querySelector('#latest')?.addEventListener('click', () => void renderAudit(container, network));
    container.querySelector('#verify')?.addEventListener('click', async () => {
      const box = container.querySelector<HTMLElement>('#audit-check')!;
      box.hidden = false;
      box.textContent = 'Checking saved events…';
      try {
        const result = await api.get<{ valid: boolean; count: number; head: string }>('/admin/audit/verify');
        box.textContent = result.valid ? `Chain valid through event ${result.count}. Keep this checkpoint separately.\n${result.head}`
          : 'Integrity check failed. Pause the rehearsal and notify the security reviewer.';
      } catch (cause) { showError(box, cause); }
    });
  } catch (cause) { showError(container, cause); }
}
