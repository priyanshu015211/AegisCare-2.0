import './styles/main.css';
import './styles/workspace.css';
import { renderShell } from './components/shell';
import { renderDashboard } from './pages/dashboard';
import { renderTriage } from './pages/triage';
import { renderEmergency } from './pages/emergency';
import { renderCoordination } from './pages/coordination';
import { renderAnalytics } from './pages/analytics';
import { renderAdmin } from './pages/admin';
import { renderLanding } from './pages/landing';
import { api, getAccessToken, type AuthUser } from './api/client';
import { renderLogin } from './pages/login';

type Page = (el: HTMLElement, user: AuthUser, signal: AbortSignal) => void | Promise<void>;
const routes: Record<string, Page> = {
  dashboard: renderDashboard,
  triage: renderTriage,
  emergency: renderEmergency,
  coordination: renderCoordination,
  analytics: renderAnalytics,
  admin: renderAdmin,
};

const root = document.querySelector<HTMLElement>('#app')!;
let page = new AbortController();

async function navigate(): Promise<void> {
  const id = location.hash.slice(1);
  page.abort();
  page = new AbortController();
  const { signal } = page;
  document.body.classList.remove('nav-open');
  if (!Object.hasOwn(routes, id)) {
    document.title = 'AegisCare — Care, connected.';
    renderLanding(root);
    const section = document.getElementById(id);
    if (section && id !== 'home') section.scrollIntoView();
    else window.scrollTo(0, 0);
    return;
  }

  window.scrollTo(0, 0);
  if (!getAccessToken()) {
    document.title = 'AegisCare — Care team sign in';
    renderLogin(root, signal);
    return;
  }

  // Remove the previous workspace before waiting for the identity check.
  root.querySelector('#page-content')?.replaceChildren();
  let user: AuthUser;
  try {
    user = await api.get<AuthUser>('/auth/me', signal);
  } catch {
    if (signal.aborted) return;
    root.innerHTML = `<main class="panel m-6" role="alert">
      <h1>Unable to verify your session</h1>
      <p class="my-4">Check your connection and try again.</p>
      <button class="button-primary" id="retry">Retry</button>
      <button class="button-secondary" id="logout">Sign out</button></main>`;
    root.querySelector('#retry')?.addEventListener('click', navigate);
    root.querySelector('#logout')?.addEventListener('click', () => { api.logout(); void navigate(); });
    return;
  }
  if (signal.aborted) return;
  if ((id === 'triage' && user.role === 'COORDINATOR') || (id === 'admin' && user.role !== 'ADMIN')) {
    location.replace('#dashboard');
    return;
  }
  document.title = `AegisCare — ${id[0].toUpperCase()}${id.slice(1)}`;
  const content = renderShell(root, id, user, signal);
  content.tabIndex = -1;
  content.focus({ preventScroll: true });
  await routes[id](content, user, signal);
}

window.addEventListener('hashchange', navigate);
window.addEventListener('aegiscare:auth-expired', navigate);
window.addEventListener('pageshow', event => { if (event.persisted) void navigate(); });
document.addEventListener('visibilitychange', () => {
  if (!document.hidden && root.querySelector('.app-layout') && !getAccessToken()) void navigate();
});
void navigate();
