import { api, type AuthUser } from '../api/client';
import { escapeHtml, panelHeader } from '../components/ui';
import { notice, showError } from '../components/workspace';
import { hospitalOptions, type Hospital } from './hospitals';

interface StaffMember extends AuthUser { enabled: boolean; enrolled: boolean; pending: boolean }
const labels: Record<AuthUser['role'], string> = {
  ADMIN: 'Network operator', CLINIC_ADMIN: 'Clinic administrator', CLINICIAN: 'Clinician',
  RECEPTIONIST: 'Receptionist', COORDINATOR: 'Coordinator',
};

export async function renderStaff(container: HTMLElement, hospitals: Hospital[], current: AuthUser, message = '') {
  const path = '/admin/users';
  const reload = (text = '') => renderStaff(container, hospitals, current, text);
  const network = current.role === 'ADMIN';
  const options = (role = 'RECEPTIONIST') => Object.entries(labels)
    .filter(([id]) => id !== 'ADMIN' && (network || id !== 'CLINIC_ADMIN'))
    .map(([id, title]) => `<option value="${id}" ${id === role ? 'selected' : ''}>${title}</option>`).join('');
  container.innerHTML = '<div class="page-loading" role="status">Loading accounts…</div>';
  try {
    const users = await api.get<StaffMember[]>(path);
    const names = new Map(hospitals.map(h => [h.id, h.name]));
    const cards = users.map((u, i) => {
      const manageable = u.id !== current.id && u.role !== 'ADMIN' && (network || u.role !== 'CLINIC_ADMIN');
      const state = u.pending ? 'Invitation pending' : !u.enabled ? 'Disabled' : u.enrolled ? 'MFA active' : 'Setup needed';
      return `<article class="account-card"><div>
        <strong>${escapeHtml(u.fullName)}${u.id === current.id ? ' (you)' : ''}</strong>
        <small>${escapeHtml(u.email)}</small>
        <small>${labels[u.role]} · ${escapeHtml(u.role === 'ADMIN' ? 'Network setup' : names.get(u.hospitalId ?? '') ?? 'Unassigned')}</small>
        <span class="tag">${state}</span></div>
        ${manageable && (u.enabled || u.pending) ? `<details class="access-actions"><summary>Manage access</summary>
          ${u.enabled ? `<label class="field">New role<select data-role>${options(u.role)}</select></label>
          <button class="button-secondary" data-op="role" data-i="${i}">Change role</button>
          <button class="button-secondary" data-op="revoke" data-i="${i}">Sign out all devices</button>` : ''}
          <button class="button-secondary danger" data-op="disable" data-i="${i}">${u.pending ? 'Cancel invitation' : 'Disable access'}</button>
        </details>` : ''}</article>`;
    });
    container.innerHTML = `<div id="staff-message"></div><div class="work-split">
      <section class="panel">
        ${panelHeader('Staff accounts', `${users.filter(u => u.enabled).length} active · ${users.filter(u => u.pending).length} pending`)}
        <div class="work-list">${cards.join('')}</div>
      </section>
      <section class="panel">
        ${panelHeader('Invite staff', 'Staff verify their own mailbox and set up an authenticator.')}
        ${hospitals.length ? `<form id="staff-form" class="work-stack">
          <label class="field">Full name<input name="fullName" required minlength="2" maxlength="120" autocomplete="off"></label>
          <label class="field">Work email<input name="email" type="email" autocomplete="off" required maxlength="320"></label>
          <label class="field">Clinic<select name="hospitalId" required>${network ? '<option value="">Choose clinic</option>' : ''}${hospitalOptions(hospitals)}</select></label>
          <label class="field">Role<select name="role">${options()}</select></label>
          <p class="hint">The invitation expires in 20 minutes. Staff can request a new code on the sign-in screen.</p>
          ${import.meta.env.MODE === 'development' ? '<p class="hint">Development writes test messages to backend/data/mailbox. Use fictional addresses only.</p>' : ''}
          <button class="button-primary">Send invitation</button>
        </form>` : '<p>Create a clinic before inviting staff.</p>'}
      </section></div>`;
    const feedback = container.querySelector<HTMLElement>('#staff-message')!;
    if (message) notice(feedback, message);
    const form = container.querySelector<HTMLFormElement>('#staff-form');
    form?.addEventListener('submit', async event => {
      event.preventDefault();
      const button = form.querySelector('button')!;
      if (button.disabled) return;
      button.disabled = true;
      try {
        const data = Object.fromEntries(new FormData(form));
        await api.post(path, data);
        await reload('Invitation issued. The account remains inactive until verification.');
      } catch (cause) { showError(feedback, cause); }
      finally { button.disabled = false; }
    });
    container.querySelectorAll<HTMLButtonElement>('[data-op]').forEach(button => {
      button.onclick = async () => {
        const member = users[Number(button.dataset.i)];
        const op = button.dataset.op!;
        const role = button.closest('details')!.querySelector<HTMLSelectElement>('select')?.value;
        const action = op === 'role' ? `Change role to ${labels[role as AuthUser['role']]}` : button.textContent;
        if (!window.confirm(`${action} for ${member.fullName}? All existing sessions will end.`)) return;
        button.disabled = true;
        try {
          await api.patch(`${path}/${encodeURIComponent(member.id)}/${op}`, op === 'role' ? { role } : {});
          await reload('Access updated. Previous sessions have been revoked.');
        } catch (cause) { showError(feedback, cause); }
        finally { button.disabled = false; }
      };
    });
  } catch (cause) { showError(container, cause, reload); }
}
