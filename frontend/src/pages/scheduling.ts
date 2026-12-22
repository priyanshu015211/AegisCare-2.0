import { api, type AuthUser, type Doctor } from '../api/client';
import { escapeHtml } from '../components/ui';
import { showError } from '../components/workspace';
import { hospitalOptions, type Hospital } from './hospitals';

export function enableScheduling(target: HTMLElement, user: AuthUser, doctors: Doctor[], hospitals: Hospital[],
  reload: (message: string) => Promise<void>) {
  const available = doctors.filter(doctor => doctor.status === 'available' && doctor.hospital_id);
  const names = new Map(hospitals.map(h => [h.id, h.name]));
  const options = available.map(doctor => {
    const facility = names.get(doctor.hospital_id);
    return `<option value="${escapeHtml(doctor.id)}">${escapeHtml(doctor.full_name)}${facility ? ' · ' + escapeHtml(facility) : ''}</option>`;
  }).join('');
  target.innerHTML = `<details class="schedule-form">
    <summary>New appointment</summary>
    ${available.length ? `<form class="work-stack mt-4" id="booking">
      <p class="hint">Use a patient ID recorded at the selected doctor’s hospital. Each visit reserves 30 minutes.</p>
      <div class="field-grid">
        <label class="field">Patient ID<input required name="patientCode" maxlength="64" autocomplete="off"></label>
        <label class="field">Visit type<select name="appointmentType"><option value="in_person">In person</option>
          <option value="video">Video</option><option value="phone">Phone</option></select></label>
        <label class="field wide">Available doctor<select name="doctorId" required><option value="">Choose a doctor</option>${options}</select></label>
        <label class="field wide">Start time (local)<input type="datetime-local" name="start" required></label>
      </div>
      <div class="form-feedback"></div>
      <button class="button-primary" type="submit">Book appointment</button>
    </form>` : '<p class="hint mt-3">No doctors are available. An administrator can add a doctor to this hospital.</p>'}
  </details>
  ${(user.role === 'ADMIN' || user.role === 'CLINIC_ADMIN') ? `<details class="schedule-form">
    <summary>Add doctor to roster</summary>
    <form id="roster" class="work-stack mt-4">
      <p class="hint">Creates an available doctor for scheduling. Sign-in accounts are managed in Administration.</p>
      <label class="field">Doctor name<input name="fullName" maxlength="120" required></label>
      <div class="field-grid">
        <label class="field">Specialty<input name="specialty" maxlength="100" required></label>
        <label class="field">Department<input name="department" maxlength="100" required></label>
      </div>
      <label class="field">Hospital<select name="hospitalId" required>
        <option value="">Choose a hospital</option>${hospitalOptions(hospitals)}</select></label>
      <div class="form-feedback"></div>
      <button class="button-primary" type="submit">Add doctor</button>
    </form>
  </details>` : ''}`;

  target.querySelectorAll('form').forEach(form => {
    form.onsubmit = async event => {
      event.preventDefault();
      const data = new FormData(form);
      const error = form.querySelector<HTMLElement>('.form-feedback')!;
      const submit = form.querySelector('button')!;
      if (submit.disabled) return;
      submit.disabled = true;
      error.replaceChildren();
      try {
        if (form.id === 'booking') {
          const start = new Date(String(data.get('start')));
          if (!(start.getTime() > Date.now())) throw new Error('Choose a future appointment time.');
          data.delete('start');
          data.set('scheduledAt', start.toISOString());
          await api.post('/coordination/appointments', Object.fromEntries(data));
          await reload('Visit booked and awaiting confirmation.');
        } else {
          await api.post('/admin/doctors', Object.fromEntries(data));
          await reload('Doctor added to the roster.');
        }
      } catch (cause) {
        showError(error, cause);
      } finally { submit.disabled = false; }
    };
  });
}
