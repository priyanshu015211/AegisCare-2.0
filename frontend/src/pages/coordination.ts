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
  status: 'pending' | 'confirmed';
}

function visitCard(visit: Visit, index: number) {
  const pending = visit.status === 'pending';
  return `<article>
    <div>
      <div class="work-line"><strong>${escapeHtml(visit.patientCode)}</strong><span class="tag">${pending ? 'Pending' : 'Confirmed'}</span></div>
      <small>${dateTime(visit.scheduledAt)} · ${escapeHtml(visit.appointmentType?.replace('_', ' '))}</small>
      <small>${escapeHtml(visit.doctorName ?? 'No doctor assigned')} · ${escapeHtml(visit.hospital ?? 'Unassigned')}</small>
    </div>
    <div class="action-bar">
      <button class="button-secondary danger" data-index="${index}" data-action="cancelled">Cancel</button>
      <button class="button-primary" data-index="${index}" data-action="${pending ? 'confirmed' : 'completed'}">
        ${pending ? 'Confirm' : 'Complete'}</button>
    </div>
  </article>`;
}

export async function renderCoordination(container: HTMLElement, user: AuthUser) {
  const demo = import.meta.env.MODE === 'development';
  let page = 0;
  const path = '/coordination/appointments';
  async function load(message = '') {
    container.innerHTML = '<div class="page-loading" role="status">Loading coordination…</div>';
    try {
      const [summary, queue, doctors, visits, hospitals] = await Promise.all([
        demo ? api.get<CoordinationSummary>('/coordination/summary') : null,
        demo ? api.get<QueueItem[]>('/coordination/queue') : null,
        api.get<Doctor[]>('/coordination/doctors'),
        api.get<PageResult<Visit>>(`${path}?page=${page}`),
        user.role === 'ADMIN' ? api.get<Hospital[]>('/admin/hospitals') : Promise.resolve([]),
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
              ${panelHeader('Appointment schedule', `${visits.total} active visits · Local time`)}
              <div id="scheduling"></div>
              <div class="work-list">${visits.items.map(visitCard).join('') || '<p class="hint">No active appointments.</p>'}</div>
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
      enableScheduling(container.querySelector('#scheduling')!, user, doctors, hospitals, load);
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
          if (!window.confirm(`${button.textContent?.trim()} the visit for ${visit.patientCode} on ${dateTime(visit.scheduledAt)}?`)) return;
          const buttons = container.querySelectorAll<HTMLButtonElement>('button:not(:disabled)');
          buttons.forEach(b => { b.disabled = true; });
          try {
            await api.patch(`${path}/${encodeURIComponent(visit.id)}`, { previous: visit.status, status });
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
