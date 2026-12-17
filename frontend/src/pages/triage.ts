import { api, type AuthUser, type AnalyzeResponse } from '../api/client';
import { panelHeader, severityBadge, escapeHtml } from '../components/ui';
import { enableDictation, enablePlayback } from '../components/voice';
import { heading, showError } from '../components/workspace';
import { hospitalOptions, type Hospital } from './hospitals';
import { parseSymptoms } from '../triage-input';

export async function renderTriage(container: HTMLElement, user: AuthUser, signal: AbortSignal) {
  const isAdmin = user.role === 'ADMIN';
  let hospitals: Hospital[] = [];
  if (isAdmin) {
    container.innerHTML = '<p class="page-loading" role="status">Loading hospitals…</p>';
    try {
      hospitals = await api.get<Hospital[]>('/admin/hospitals', signal);
      if (signal.aborted) return;
    } catch (cause) {
      showError(container, cause, () => renderTriage(container, user, signal));
      return;
    }
    if (!hospitals.length) {
      container.innerHTML = `<section class="panel">${panelHeader('Add a hospital first', 'Each assessment must belong to a facility.')}
        <a href="#admin" class="button-primary">Open administration</a></section>`;
      return;
    }
  }
  const empty = '<p class="hint">Save an assessment to see the recorded score and explanation.</p>';
  container.innerHTML = heading('Patient triage', 'Prototype scoring for synthetic cases only. A qualified professional must review any clinical decision.') + `
    <div class="work-split triage-grid">
      <section class="panel">
        ${panelHeader('New assessment', 'One submission creates one session.')}
        <form id="triage-form" class="work-stack" autocomplete="off">
          ${isAdmin ? `<label class="field">Hospital<select name="hospitalId" required>
            ${hospitals.length > 1 ? '<option value="">Select a hospital</option>' : ''}${hospitalOptions(hospitals)}
          </select></label>` : ''}
          <label class="field">Patient ID<input name="patientId" required maxlength="64" placeholder="e.g. DEMO-01"></label>
          <label class="field">Duration (optional)<input name="duration" maxlength="100" placeholder="e.g. 2 hours"></label>
          <label class="field">Symptoms<textarea name="symptoms" required rows="4" maxlength="1400" placeholder="Separate symptoms with commas"></textarea>
            <span class="hint">Up to 12 distinct symptoms, 100 characters each.</span></label>
          <div class="work-line">
            <button type="button" id="mic" class="button-secondary">Dictate</button>
            <span id="voice-status" role="status" class="hint">Optional Google Cloud speech</span>
          </div>
          <div id="triage-error"></div>
          <button id="save" type="submit" class="button-primary">Save assessment</button>
        </form>
      </section>
      <section class="panel" id="results" aria-live="polite">
        ${panelHeader('Assessment results')}${empty}
      </section>
    </div>`;
  const form = container.querySelector('form')!;
  const error = form.querySelector<HTMLElement>('#triage-error')!;
  const submit = form.querySelector<HTMLButtonElement>('#save')!;
  const mic = form.querySelector<HTMLButtonElement>('#mic')!;
  const field = form.querySelector('textarea')!;
  const results = container.querySelector<HTMLElement>('#results')!;
  let playback = new AbortController();
  signal.addEventListener('abort', () => playback.abort(), { once: true });
  enableDictation(mic, form.querySelector('#voice-status')!, field, submit, signal);

  function resetResults() {
    playback.abort();
    playback = new AbortController();
    results.innerHTML = panelHeader('Assessment results') + empty;
    error.replaceChildren();
  }
  form.oninput = resetResults;
  form.onsubmit = async event => {
    event.preventDefault();
    if (submit.disabled) return;
    const data = new FormData(form);
    const patientId = String(data.get('patientId')).trim();
    const duration = String(data.get('duration')).trim();
    const hospitalId = data.get('hospitalId');
    resetResults();
    const controls = form.querySelectorAll<HTMLButtonElement | HTMLInputElement>('input,textarea,select,button:not(:disabled)');
    try {
      if (!patientId) throw new Error('Enter a patient ID.');
      const symptoms = parseSymptoms(field.value);
      controls.forEach(control => { control.disabled = true; });
      submit.textContent = 'Saving…';
      const response = await api.post<AnalyzeResponse>('/ai/analyze', { patientId, duration, hospitalId, symptoms });
      if (signal.aborted) return;
      const analysis = response.analysis;
      form.reset();
      results.innerHTML = `<div class="work-stack">
        <div>${panelHeader('Assessment saved', `Patient ${patientId}`)}
          <div class="work-line">${severityBadge(analysis.severity)}<strong>Score ${Number(analysis.risk_score)} / 100</strong></div>
        </div>
        <div><h3>Rule-based explanation</h3><p>${escapeHtml(analysis.reasoning)}</p></div>
        <div><h3>Sample follow-up</h3><p>${escapeHtml(analysis.follow_up_question)}</p></div>
        <div>${analysis.escalation_needed || analysis.risk_score >= 70
          ? '<a class="button-primary" href="#emergency">View review queue →</a>'
          : '<p class="hint">The demo rules did not flag this assessment. The score cannot rule out an emergency.</p>'}</div>
        <div class="work-line"><button class="button-secondary" type="button">Read aloud</button>
          <span class="hint" id="speech" role="status"></span></div>
      </div>`;
      enablePlayback(results.querySelector('button')!, results.querySelector('#speech')!,
        `${analysis.reasoning} ${analysis.follow_up_question}`, playback.signal);
    } catch (cause) {
      showError(error, cause);
    } finally {
      controls.forEach(control => { control.disabled = false; });
      submit.textContent = 'Save assessment';
    }
  };
}
