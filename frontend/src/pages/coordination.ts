import { canComplete } from '../visit-time';
import { enableScheduling } from './scheduling';
import type { Hospital } from './hospitals';
import { api, type AuthUser, type CoordinationSummary, type QueueItem, type Doctor } from '../api/client';
import { statTile, panelHeader, escapeHtml } from '../components/ui';
import { heading, pager, showError, dateTime, refreshButton, notice, type PageResult } from '../components/workspace';

interface Visit {
  id: string;
  scheduledAt: string;
  patientCode: string;
  doctorName: string | null;
  hospital: string | null;
  appointmentType: string;
  status: 'pending' | 'confirmed' | 'completed' | 'cancelled';
}

type Schedule = PageResult<Visit> & { serverTime: string };

function visitCard(visit: Visit, index: number, now: string, allowCompletion: boolean) {
  const closed = visit.status === 'cancelled' || visit.status === 'completed';
  const ready = canComplete(visit.scheduledAt, now);
  const pending = visit.status === 'pending';
  return `<article>
    <div>
      <div class="work-line"><strong>${escapeHtml(visit.patientCode)}</strong><span class="tag">${escapeHtml(visit.status[0].toUpperCase() + visit.status.slice(1))}</span></div>
      <small>${dateTime(visit.scheduledAt)} · ${escapeHtml(visit.appointmentType?.replace('_', ' '))}</small>
      <small>${escapeHtml(visit.doctorName ?? 'No doctor assigned')} · ${escapeHtml(visit.hospital ?? 'Unassigned')}</small>
    </div>
    ${closed ? '' : `<div class="action-bar">
      <select class="cancel-reason" aria-label="Cancellation reason" data-reason="${index}">
        <option value="unspecified">Cancellation reason</option><option value="patient_request">Patient request</option>
        <option value="clinic_change">Clinic change</option><option value="entered_in_error">Entered in error</option>
      </select>
      <button class="button-secondary danger" data-index="${index}" data-action="cancelled">Cancel</button>
      ${!pending && !allowCompletion ? '' : !pending && !ready ?
        '<small>Completion opens at the start time. Refresh then.</small>' : `<button class="button-primary" data-index="${index}" data-action="${pending ? 'confirmed' : 'completed'}">
        ${pending ? 'Confirm' : 'Complete'}</button>`}
    </div>`}
  </article>`;
}

export async function renderCoordination(container: HTMLElement, user: AuthUser) {
  const demo = import.meta.env.MODE === 'development' && ['ADMIN', 'CLINICIAN'].includes(user.role);
  let page = 0;
  let history = false;
  let reference = '';
  const path = '/coordination/appointments';
  async function load(message = '') {
    container.innerHTML = '<div class="page-loading" role="status">Loading coordination…</div>';
    try {
      const [summary, queue, doctors, visits, hospitals] = await Promise.all([
        demo ? api.get<CoordinationSummary>('/coordination/summary') : null,
        demo ? api.get<QueueItem[]>('/coordination/queue') : null,
        api.get<Doctor[]>('/coordination/doctors'),
        history ? api.post<Schedule>(path + '/history/search', { reference, page })
          : api.get<Schedule>(`${path}?page=${page}`),
        (user.role === 'ADMIN' || user.role === 'CLINIC_ADMIN') ? api.get<Hospital[]>('/admin/hospitals') : Promise.resolve([]),
      ]);
      if (!visits.items.length && page > 0) { page = Math.max(0, visits.pages - 1); await load(message); return; }
      container.innerHTML = heading('Coordination', 'Manage upcoming visits and check team availability.', refreshButton) + `
        <div id="feedback"></div>
        ${summary ? `<div class="grid grid-cols-1 sm:grid-cols-3 gap-4 mb-5">
          ${statTile('Open reviews', String(summary.active_emergencies), 'Emergency center')}
          ${statTile('Pending appointments', String(summary.pending_appointments), 'Awaiting confirmation')}
          ${statTile('Doctors available', `${summary.doctors_available}/${summary.doctors_total}`, 'Recorded availability')}
        </div>` : ''}
        <div class="work-split">
          <div class="work-stack">
            <section class="panel">
              ${panelHeader(history ? 'Visit history' : 'Appointment schedule', `${visits.total} visits · Local time`)}
              <div class="action-bar mb-3">
                <button class="button-secondary" id="toggle-history">${history ? 'Back to schedule' : 'Visit history'}</button>
              </div>
              ${history ? `<form class="action-bar mb-3" id="history-search">
                <label class="field">Patient ID<input name="reference" maxlength="64" autocomplete="off" value="${escapeHtml(reference)}"></label>
                <button class="button-primary">Search</button></form>` : '<div id="scheduling"></div>'}
              <div class="work-list">${visits.items.map((visit, index) =>
                visitCard(visit, index, visits.serverTime, user.role !== 'RECEPTIONIST')).join('') ||
                (history ? '<p class="hint">No matching closed visits.</p>' : '<p class="hint">No active appointments.</p>')}</div>
              ${pager(page, visits)}
            </section>
            ${queue ? `<section class="panel">
              ${panelHeader('Review queue', 'Up to ten open assessments, sorted by score')}
              <div class="work-list">${queue.map(item => `<article>
                <strong>${escapeHtml(item.patient_id)} · ${Number(item.risk_score)}/100</strong>
                <span class="tag">${escapeHtml(item.action)}</span></article>`).join('') || '<p class="hint">No open reviews.</p>'}</div>
              <a class="text-link" href="#emergency">View emergency center →</a>
            </section>` : ''}
          </div>
          <section class="panel">
            ${panelHeader('Care team', 'Doctor availability at the last refresh')}
            <div class="work-list">${doctors.map(doctor => `<article>
              <div><strong>${escapeHtml(doctor.full_name)}</strong><small>${escapeHtml(doctor.specialty)}</small></div>
              <span class="tag">${escapeHtml(doctor.status)}</span></article>`).join('') || '<p class="hint">No doctors listed.</p>'}</div>
          </section>
        </div>`;
      container.querySelector<HTMLButtonElement>('#toggle-history')!.onclick = () => {
        page = 0; history = !history; reference = ''; void load();
      };
      container.querySelector<HTMLFormElement>('#history-search')?.addEventListener('submit', event => {
        event.preventDefault();
        reference = String(new FormData(event.currentTarget as HTMLFormElement).get('reference') ?? '').trim();
        page = 0;
        void load();
      });
      if (!history) enableScheduling(container.querySelector('#scheduling')!, user, doctors, hospitals, load);
      const feedback = container.querySelector<HTMLElement>('#feedback')!;
      if (message) notice(feedback, message);
      container.querySelector<HTMLButtonElement>('#refresh')!.onclick = () => void load();
      container.querySelectorAll<HTMLButtonElement>('[data-step]').forEach(button => {
        button.onclick = () => { page += Number(button.dataset.step); void load(); };
      });
      container.querySelectorAll<HTMLButtonElement>('[data-action]').forEach(button => {
        button.onclick = async () => {
          const visit = visits.items[Number(button.dataset.index)];
          const status = button.dataset.action;
          const reason = status === 'cancelled'
            ? container.querySelector<HTMLSelectElement>(`[data-reason="${button.dataset.index}"]`)?.value : undefined;
          if (!window.confirm(`${button.textContent?.trim()} the visit for ${visit.patientCode} on ${dateTime(visit.scheduledAt)}?`)) return;
          const buttons = container.querySelectorAll<HTMLButtonElement>('button:not(:disabled)');
          buttons.forEach(b => { b.disabled = true; });
          try {
            await api.patch(`${path}/${encodeURIComponent(visit.id)}`, { previous: visit.status, status, reason });
            await load(`Appointment ${status} for ${visit.patientCode}.`);
          } catch (cause) {
            showError(feedback, cause, load);
            buttons.forEach(b => { b.disabled = false; });
          }
        };
      });
    } catch (cause) { showError(container, cause, load); }
  }
  await load();
}
