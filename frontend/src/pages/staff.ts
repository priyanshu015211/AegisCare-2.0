import { api, type AuthUser } from '../api/client';
import { escapeHtml, panelHeader } from '../components/ui';
import { notice, showError } from '../components/workspace';
import { hospitalOptions, type Hospital } from './hospitals';

interface StaffMember extends AuthUser { enabled: boolean }

export async function renderStaff(container: HTMLElement, hospitals: Hospital[], current: AuthUser, message = '') {
  const path = '/admin/users';
  const reload = (text = '') => renderStaff(container, hospitals, current, text);
  container.innerHTML = '<div class="page-loading" role="status">Loading accounts…</div>';
  try {
    const users = await api.get<StaffMember[]>(path);
    const names = new Map(hospitals.map(h => [h.id, h.name]));
    container.innerHTML = `<div id="staff-message"></div><div class="work-split">
      <section class="panel">
        ${panelHeader('Staff accounts', `${users.filter(u => u.enabled).length} active accounts`)}
        <div class="work-list">${users.map((u, index) => `<article>
          <div><strong>${escapeHtml(u.fullName)}${u.id === current.id ? ' (you)' : ''}</strong>
            <small>${escapeHtml(u.email)}</small>
            <small>${escapeHtml(u.role)} · ${escapeHtml(u.role === 'ADMIN' ? 'All hospitals' : names.get(u.hospitalId ?? '') ?? 'Unassigned')}</small>
          </div>
          ${!u.enabled ? '<span class="tag">Disabled</span>' : u.id !== current.id
            ? `<button class="button-secondary danger" data-user="${index}">Disable</button>` : ''}
        </article>`).join('')}</div>
      </section>
      <section class="panel">
        ${panelHeader('Create staff account', 'Assign access for a member of your care team.')}
        <form id="staff-form" class="work-stack">
          <label class="field">Full name<input required name="fullName" minlength="2" maxlength="120" autocomplete="off"></label>
          <label class="field">Work email<input required name="email" type="email" maxlength="320" autocomplete="off"></label>
          <label class="field">Password<input required name="password" type="password" minlength="12" maxlength="72" autocomplete="new-password">
            <span class="hint">At least 12 characters, up to 72 UTF-8 bytes.</span></label>
          <label class="field">Role<select required name="role">
            <option value="CLINICIAN">Clinician</option><option value="COORDINATOR">Coordinator</option>
            <option value="ADMIN">Administrator (all hospitals)</option>
          </select></label>
          <label class="field">Hospital<select required name="hospitalId">
            <option value="">${hospitals.length ? 'Select a hospital' : 'Create a hospital first'}</option>${hospitalOptions(hospitals)}
          </select></label>
          <button type="submit" class="button-primary">Create account</button>
        </form>
      </section>
    </div>`;
    const feedback = container.querySelector<HTMLElement>('#staff-message')!;
    if (message) notice(feedback, message);
    const form = container.querySelector<HTMLFormElement>('#staff-form')!;
    const hospital = form.querySelector<HTMLSelectElement>('[name=hospitalId]')!;
    const role = form.querySelector<HTMLSelectElement>('[name=role]')!;
    role.onchange = () => { hospital.disabled = role.value === 'ADMIN'; };
    async function save(task: () => Promise<unknown>, success: string) {
      const controls = container.querySelectorAll('button');
      controls.forEach(b => { b.disabled = true; });
      try {
        await task();
        form.reset();
        await reload(success);
      } catch (error) {
        showError(feedback, error);
        controls.forEach(b => { b.disabled = false; });
      }
      feedback.scrollIntoView({ block: 'nearest' });
    }
    form.onsubmit = event => {
      event.preventDefault();
      if (role.value === 'ADMIN' && !window.confirm('Grant administrator access to every hospital?')) return;
      const payload = Object.fromEntries(new FormData(form));
      void save(() => api.post(path, payload), 'Account created.');
    };
    container.querySelectorAll<HTMLButtonElement>('[data-user]').forEach(button => {
      button.onclick = () => {
        const member = users[Number(button.dataset.user)];
        if (!window.confirm(`Disable ${member.email}? Their sign-in access will end. This screen cannot undo it.`)) return;
        void save(() => api.patch(`${path}/${encodeURIComponent(member.id)}/disable`), 'Account disabled.');
      };
    });
  } catch (error) { showError(container, error, reload); }
}
