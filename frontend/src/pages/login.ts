import { api, ApiError, beginSession, type AuthResponse } from '../api/client';
import { escapeHtml } from '../components/ui';

type Screen = 'login' | 'reset' | 'prepare' | 'finish' | 'replace';
interface Setup { secret: string | null; exchange: string }
interface Enrolled { session: AuthResponse; recoveryCodes: string[] }

const emailField = `<label for="login-email">Work email</label>
  <input id="login-email" name="email" type="email" autocomplete="username" maxlength="320" required>`;
const passwordField = `<label for="login-password">Password</label>
  <input id="login-password" name="password" type="password" autocomplete="current-password" maxlength="72" required>`;

function otpField(required: boolean) {
  return `<label for="otp">Authenticator code${required ? '' : ' (if enrolled)'}</label>
    <input id="otp" name="otp" inputmode="numeric" autocomplete="one-time-code" pattern="[0-9]{6}"
      maxlength="6" placeholder="6 digits" ${required ? 'required' : ''}>`;
}

export function renderLogin(root: HTMLElement, signal?: AbortSignal): void {
  const hosted = import.meta.env.MODE !== 'development';
  let setup: Setup | undefined;
  const enter = () => window.dispatchEvent(new Event('hashchange'));
  root.innerHTML = `<main class="auth-screen">
    <section class="auth-card access-card" aria-labelledby="login-title">
      <a class="auth-brand" href="#home" aria-label="AegisCare home"><span class="auth-brand-mark">A</span>
        <span><strong>AegisCare</strong><small>Staff workspace</small></span></a>
      <div class="auth-eyebrow">${escapeHtml(import.meta.env.MODE.toUpperCase())} · SYNTHETIC DATA ONLY</div>
      <div id="identity"></div>
      <div class="auth-footnote">For authorized staff. Sign out on shared devices. Reloading clears this tab’s session.</div>
    </section>
    <aside class="auth-aside"><div class="auth-aside-copy">
      <span class="auth-aside-kicker">CLINIC OPERATIONS</span>
      <h2>One visit at a time.</h2><p>Rehearse appointment scheduling with your care team using fictional records.</p>
    </div></aside>
  </main>`;
  const panel = root.querySelector<HTMLElement>('#identity')!;
  const back = '<button type="button" data-screen="login">Back to sign in</button>';
  const codeButton = '<button type="button" data-screen="prepare">Use a setup or reset code</button>';
  function screen(mode: Screen, note = '') {
    const titles = {
      login: 'Welcome back.', reset: 'Recover access', prepare: 'Check your email',
      finish: setup?.secret ? 'Set up your authenticator' : 'Set a new password', replace: 'Replace a device',
    };
    const captions = {
      login: hosted ? 'First visit? Enter the setup code sent to your work email. Existing staff without an authenticator can use password recovery.'
        : 'For the disposable demo, use the credentials in the terminal and leave the code blank.',
      reset: 'We will send instructions if the account is eligible. A password reset keeps the existing authenticator.',
      prepare: 'Paste the private code from your email within 20 minutes. It can be opened once.',
      finish: setup?.secret ? 'Add AegisCare to an authenticator app using this manual time-based setup key. Complete this step within 10 minutes.'
        : 'Confirm the new password with your existing authenticator within 10 minutes.',
      replace: 'Use your current password and one recovery code. This ends all sessions and sends a replacement setup code to your work email.',
    };
    const actions = { login: 'Sign in', reset: 'Send instructions', prepare: 'Verify code',
      finish: 'Save and sign in', replace: 'Request replacement' };
    let fields = '';
    switch (mode) {
      case 'login': fields = emailField + passwordField + otpField(hosted); break;
      case 'reset': fields = emailField; break;
      case 'prepare': fields = `<label for="code">Email code</label>
        <input id="code" name="code" required autocomplete="off" maxlength="100" spellcheck="false">`; break;
      case 'replace': fields = emailField + passwordField + `<label for="recovery">Recovery code</label>
        <input id="recovery" name="recoveryCode" type="password" autocomplete="off" required maxlength="80">`; break;
      case 'finish':
        fields = (setup?.secret ? `<code class="setup-secret" id="setup-key">${escapeHtml(setup.secret)}</code>` : '') +
          `<label for="new-password">New password · minimum 12 characters</label>
           <input id="new-password" name="password" type="password" autocomplete="new-password" required minlength="12" maxlength="72">
           <label for="confirm-password">Confirm password</label>
           <input id="confirm-password" name="confirm" type="password" autocomplete="new-password" required>` + otpField(true);
    }
    panel.innerHTML = `<h1 id="login-title" tabindex="-1">${titles[mode]}</h1>
      <p class="auth-intro">${captions[mode]}</p>
      ${note ? `<p role="status" class="access-note">${escapeHtml(note)}</p>` : ''}
      <form id="login-form" class="auth-form">
        ${fields}<p id="login-error" class="auth-error" role="alert"></p>
        <button type="submit" class="auth-submit" id="login-submit">${actions[mode]} →</button>
      </form>
      <div class="access-links">
        ${mode === 'login' ? codeButton : back}
        ${mode === 'login' || mode === 'prepare' ? '<button type="button" data-screen="reset">Forgot password or need a new code?</button>' : ''}
        ${mode === 'login' ? '<button type="button" data-screen="replace">Lost your authenticator?</button>' : ''}
      </div>`;
    if (mode !== 'login') panel.querySelector('h1')?.focus();
    const form = panel.querySelector('form')!;
    const error = panel.querySelector<HTMLElement>('#login-error')!;
    const submit = panel.querySelector<HTMLButtonElement>('#login-submit')!;
    const links = [...panel.querySelectorAll<HTMLButtonElement>('[data-screen]')];
    links.forEach(button => { button.onclick = () => { setup = undefined; screen(button.dataset.screen as Screen); }; });
    form.onsubmit = async event => {
      event.preventDefault();
      if (submit.disabled) return;
      const values = new FormData(form);
      const value = (key: string) => String(values.get(key) ?? '');
      const email = value('email').trim();
      const password = value('password');
      const otp = value('otp');
      const controls = [submit, ...links];
      controls.forEach(control => { control.disabled = true; });
      error.textContent = '';
      submit.textContent = 'Please wait…';
      try {
        if (mode === 'login') {
          await api.login(email, password, signal, otp);
          if (!signal?.aborted) enter();
        } else if (mode === 'prepare') {
          setup = await api.post<Setup>('/auth/prepare', { code: value('code').trim() });
          if (!signal?.aborted) screen('finish');
        } else if (mode === 'finish') {
          if (password !== value('confirm')) throw new Error('Passwords do not match.');
          const result = await api.post<Enrolled>('/auth/finish', { exchange: setup?.exchange, password, otp });
          if (signal?.aborted) return;
          setup = undefined;
          beginSession(result.session);
          if (!result.recoveryCodes.length) { enter(); return; }
          panel.innerHTML = `<h1 id="login-title">Save your recovery codes</h1>
            <p class="auth-intro">Keep these codes in a private password manager. They appear once and disappear in two minutes.
            Replacing a device invalidates the entire set.</p>
            <pre class="setup-secret" id="recovery-codes">${escapeHtml(result.recoveryCodes.join('\n'))}</pre>
            <button class="auth-submit" id="saved-codes">I saved my codes →</button>`;
          const timeout = window.setTimeout(() => { if (!signal?.aborted) { api.logout(); enter(); } }, 120000);
          signal?.addEventListener('abort', () => { window.clearTimeout(timeout); panel.replaceChildren(); }, { once: true });
          panel.querySelector<HTMLButtonElement>('#saved-codes')!.onclick = enter;
        } else {
          if (mode === 'reset') await api.post('/auth/request-reset', { email });
          else await api.post('/auth/replace-device', { email, password, recoveryCode: value('recoveryCode').trim() });
          if (!signal?.aborted) screen('prepare', 'If eligible, you will receive a new code. Only the latest code works.');
        }
      } catch (cause) {
        error.textContent = cause instanceof ApiError && cause.status === 401
          ? 'Check your credentials and use a fresh authenticator code.'
          : cause instanceof Error ? cause.message : 'Unable to continue. Try again.';
      } finally {
        controls.forEach(control => { control.disabled = false; });
        submit.textContent = actions[mode] + ' →';
      }
    };
  }
  screen('login');
}
