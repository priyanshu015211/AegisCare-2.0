import { renderAudit } from './audit';
import { api, type AuthUser } from '../api/client';
import { escapeHtml, panelHeader } from '../components/ui';
import { heading, notice, refreshButton, showError } from '../components/workspace';

import { type Hospital } from './hospitals';
import { renderStaff } from './staff';

function quantity(label: string, name: string, max: number, value = 0) {
  return `<label class="field">${label}
    <input name="${name}" type="number" required min="0" max="${Number(max)}" value="${Number(value)}"></label>`;
}

function facilityForm(h?: Hospital) {
  return `<section class="panel">
    ${panelHeader(h ? 'Update occupancy' : 'Add hospital', h ? h.name : 'Enter the current facility figures.')}
    <form class="work-stack" id="facility-form">
      <div class="field-grid">
        ${h ? '' : `<label class="field wide">Hospital name<input name="name" required maxlength="160"></label>
          <label class="field wide">City<input name="city" required maxlength="100"></label>
          ${quantity('Total beds', 'totalBeds', 100000)}${quantity('ER capacity', 'erCapacity', 10000)}`}
        ${quantity('Occupied beds', 'currentOccupancy', h?.totalBeds ?? 100000, h?.currentOccupancy)}
        ${quantity('Occupied ER beds', 'erOccupancy', h?.erCapacity ?? 10000, h?.erOccupancy)}
        ${h ? '' : `${quantity('Ambulances', 'ambulances', 10000)}
          <div class="grid text-sm">
            <label><input type="checkbox" name="hasEmergency" checked> Emergency care</label>
            <label><input type="checkbox" name="hasIcu"> ICU</label>
          </div>`}
      </div>
      <div class="action-bar"><button class="button-primary" type="submit">${h ? 'Save occupancy' : 'Create hospital'}</button>
        ${h ? '<button type="button" id="cancel" class="button-secondary">Cancel</button>' : ''}</div>
    </form>
  </section>`;
}

export async function renderAdmin(container: HTMLElement, user: AuthUser) {
  const network = user.role === 'ADMIN';
  if (!network && user.role !== 'CLINIC_ADMIN') return;
  const path = '/admin/hospitals';
  let staff = !network;
  let audit = false;
  async function load(message = '') {
    container.innerHTML = '<div class="page-loading" role="status">Loading hospitals…</div>';
    try {
      const hospitals = await api.get<Hospital[]>(path);
      hospitals.sort((a, b) => a.name.localeCompare(b.name));
      container.innerHTML = heading('Administration', network ? 'Set up facilities and delegate clinic access.' : 'Manage staff at your assigned clinic.', refreshButton) + `
        <div class="work-line mb-5">
          <button id="facilities" ${network ? '' : 'hidden'} class="${staff || audit ? 'button-secondary' : 'button-primary'}" aria-pressed="${!staff && !audit}">Hospitals</button>
          <button id="staff" class="${staff ? 'button-primary' : 'button-secondary'}" aria-pressed="${staff}">Staff accounts</button>
          <button id="audit" class="${audit ? 'button-primary' : 'button-secondary'}" aria-pressed="${audit}">Access history</button>
        </div>
        <div id="admin-body">
        <div id="feedback"></div>
        <div class="work-split">
          <section class="panel">
            ${panelHeader('Hospitals', `${hospitals.length} facilities · Occupied / total`)}
            <div class="work-list">${hospitals.map((h, index) => `<article>
              <div><strong>${escapeHtml(h.name)}</strong><small>${escapeHtml(h.city)} · ${Number(h.ambulances)} ambulances</small>
              <small>Beds ${Number(h.currentOccupancy)} / ${Number(h.totalBeds)} · ER ${Number(h.erOccupancy)} / ${Number(h.erCapacity)}</small>
              <progress class="capacity-progress" value="${Number(h.currentOccupancy)}" max="${Math.max(1, h.totalBeds)}" aria-label="Bed occupancy"></progress></div>
              <button class="button-secondary" data-edit="${index}">Edit occupancy</button>
            </article>`).join('') || '<p class="hint">Add your first clinic to invite staff and assign roles.</p>'}</div>
          </section>
          <div id="editor"></div>
        </div></div>`;
      container.querySelector<HTMLButtonElement>('#staff')!.onclick = () => { if (!staff) { staff = true; audit = false; void load(); } };
      container.querySelector<HTMLButtonElement>('#facilities')!.onclick = () => { if (network && (staff || audit)) { staff = false; audit = false; void load(); } };
      container.querySelector<HTMLButtonElement>('#audit')!.onclick = () => { staff = false; audit = true; void load(); };
      if (audit) {
        container.querySelector<HTMLButtonElement>('#refresh')!.onclick = () => void load();
        return renderAudit(container.querySelector<HTMLElement>('#admin-body')!, network);
      }
      const feedback = container.querySelector<HTMLElement>('#feedback')!;
      const editor = container.querySelector<HTMLElement>('#editor')!;
      if (message) notice(feedback, message);
      container.querySelector<HTMLButtonElement>('#refresh')!.onclick = () => void load();

      if (staff || !network) return renderStaff(container.querySelector<HTMLElement>('#admin-body')!, hospitals, user);

      function edit(hospital?: Hospital) {
        editor.innerHTML = facilityForm(hospital);
        const form = editor.querySelector('form')!;
        if (hospital) {
          form.querySelector<HTMLInputElement>('input')?.focus();
          editor.querySelector<HTMLButtonElement>('#cancel')!.onclick = () => edit();
        }
        form.onsubmit = async event => {
          event.preventDefault();
          const data = new FormData(form);
          const currentOccupancy = Number(data.get('currentOccupancy'));
          const erOccupancy = Number(data.get('erOccupancy'));
          const controls = container.querySelectorAll<HTMLButtonElement>('button');
          controls.forEach(b => { b.disabled = true; });
          try {
            if (hospital) {
              await api.patch(`${path}/${encodeURIComponent(hospital.id)}/occupancy`, {
                currentOccupancy, erOccupancy, previousBeds: hospital.currentOccupancy, previousEr: hospital.erOccupancy,
              });
              await load('Occupancy updated.');
            } else {
              await api.post(path, {
                name: data.get('name'), city: data.get('city'), totalBeds: Number(data.get('totalBeds')),
                erCapacity: Number(data.get('erCapacity')), currentOccupancy, erOccupancy,
                ambulances: Number(data.get('ambulances')), hasEmergency: data.has('hasEmergency'), hasIcu: data.has('hasIcu'),
              });
              await load('Hospital created. You can now assign staff to it.');
            }
          } catch (error) {
            showError(feedback, error, load);
            feedback.scrollIntoView({ block: 'nearest' });
            controls.forEach(b => { b.disabled = false; });
          }
        };
      }
      edit();
      container.querySelectorAll<HTMLButtonElement>('[data-edit]').forEach(b => {
        b.onclick = () => edit(hospitals[Number(b.dataset.edit)]);
      });
    } catch (error) { showError(container, error, load); }
  }
  await load();
}
