import { api, type AuthUser } from '../api/client';
import { escapeHtml, severityBadge } from '../components/ui';
import { dateTime, heading, notice, pager, refreshButton, showError, type PageResult } from '../components/workspace';

interface Review {
  id: string;
  patientCode: string;
  hospital: string | null;
  riskScore: number;
  severity: string;
  status: string;
  startedAt: string;
  acknowledgedAt: string | null;
  resolvedAt: string | null;
}

function reviewCard(row: Review, index: number, canEdit: boolean): string {
  const reviewed = row.status === 'acknowledged';
  const closed = row.status === 'resolved';
  const state = closed ? 'Resolved' : reviewed ? 'In review' : 'Awaiting review';
  return `<article>
    <div>
      <div class="work-line"><strong>${escapeHtml(row.patientCode)}</strong>${severityBadge(row.severity)}
        <span class="hint">Score ${Number(row.riskScore)}/100</span></div>
      <small>${escapeHtml(row.hospital ?? 'Unassigned')} · Recorded ${dateTime(row.startedAt)}</small>
      ${row.acknowledgedAt ? `<small>Acknowledged ${dateTime(row.acknowledgedAt)}</small>` : ''}
      ${row.resolvedAt ? `<small>Resolved ${dateTime(row.resolvedAt)}</small>` : ''}
    </div>
    <div class="action-bar"><span class="tag">${state}</span>
      ${canEdit && !closed ? `<button class="${reviewed ? 'button-secondary' : 'button-primary'}" data-index="${index}">
        ${reviewed ? 'Resolve' : 'Acknowledge'}</button>` : ''}
    </div>
  </article>`;
}

export async function renderEmergency(container: HTMLElement, user: AuthUser) {
  const canEdit = user.role !== 'COORDINATOR';
  container.innerHTML = heading('Emergency center', 'Track flagged assessments from intake through review.', refreshButton) + `
    <section class="panel">
      <form id="filters" class="work-line">
        <label class="field grow">Patient reference
          <input type="search" name="query" maxlength="64" autocomplete="off" placeholder="Find a reference" />
        </label>
        <label class="field">Review status
          <select name="state"><option value="open">All open</option><option value="waiting">Awaiting review</option>
            <option value="acknowledged">In review</option><option value="resolved">Resolved</option></select>
        </label>
        <button class="button-primary self-end" type="submit">Search</button>
        <button class="button-secondary self-end" type="reset">Clear</button>
      </form>
      <p class="hint my-4">Includes scores of 70 or more and flagged escalations, sorted by score.
        ${canEdit ? 'Resolving closes the review and preserves the assessment.' : 'Coordinators have read-only access here.'}</p>
      <div id="feedback"></div>
      <div id="queue" aria-live="polite"></div>
    </section>
    <p class="hint mt-4">Simulation only. This workspace does not dispatch emergency services.</p>`;

  const filters = container.querySelector<HTMLFormElement>('#filters')!;
  const feedback = container.querySelector<HTMLElement>('#feedback')!;
  const queue = container.querySelector<HTMLElement>('#queue')!;
  const refresh = container.querySelector<HTMLButtonElement>('#refresh')!;
  const state = filters.querySelector('select')!;
  const query = filters.querySelector('input')!;
  let page = 0;
  let serial = 0;
  let saving = false;

  async function load() {
    const request = ++serial;
    queue.innerHTML = '<p class="hint">Loading reviews…</p>';
    try {
      const data = await api.post<PageResult<Review>>('/emergency/reviews/search',
        { page, state: state.value, query: query.value.trim() });
      if (request !== serial || !queue.isConnected) return;
      if (!data.items.length && page > 0) { page = Math.max(0, data.pages - 1); await load(); return; }
      queue.innerHTML = `<div class="work-line justify-between mb-3"><h2>${Number(data.total)} matching reviews</h2>
        <span class="hint">Updated ${dateTime(new Date().toISOString())}</span></div>
        <div class="work-list">${data.items.map((item, i) => reviewCard(item, i, canEdit)).join('')
          || '<p class="empty-cell">No reviews match these filters.</p>'}</div>${pager(page, data)}`;
      queue.querySelectorAll<HTMLButtonElement>('[data-step]').forEach(button => {
        button.onclick = () => { page += Number(button.dataset.step); void load(); };
      });
      queue.querySelectorAll<HTMLButtonElement>('[data-index]').forEach(button => {
        button.onclick = () => void update(data.items[Number(button.dataset.index)]);
      });
    } catch (error) {
      if (request === serial) showError(queue, error, load);
    }
  }

  async function update(row: Review) {
    if (saving) return;
    const closing = row.status === 'acknowledged';
    if (closing && !window.confirm(`Close the review for ${row.patientCode} recorded ${dateTime(row.startedAt)}?`)) return;
    saving = true;
    const controls = container.querySelectorAll<HTMLButtonElement | HTMLSelectElement | HTMLInputElement>('button:not(:disabled), input, select');
    controls.forEach(element => { element.disabled = true; });
    try {
      await api.patch(`/emergency/reviews/${encodeURIComponent(row.id)}`,
        { status: closing ? 'resolved' : 'acknowledged' });
      notice(feedback, `Review ${closing ? 'resolved' : 'acknowledged'} for ${row.patientCode}.`);
      await load();
    } catch (error) {
      showError(feedback, error, search);
    } finally {
      saving = false;
      controls.forEach(element => { element.disabled = false; });
    }
  }

  function search() {
    feedback.replaceChildren();
    page = 0;
    void load();
  }
  filters.onsubmit = event => { event.preventDefault(); search(); };
  filters.onreset = () => queueMicrotask(search);
  state.onchange = search;
  refresh.onclick = search;
  await load();
}
