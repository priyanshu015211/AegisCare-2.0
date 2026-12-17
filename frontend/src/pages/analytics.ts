import { api, type VolumePoint } from '../api/client';
import { panelHeader, severityColor, escapeHtml, statTile } from '../components/ui';
import { heading, showError, refreshButton } from '../components/workspace';
import { lineChart, barChart } from '../components/charts';

export async function renderAnalytics(container: HTMLElement) {
  container.innerHTML = '<div class="page-loading" role="status">Loading analytics…</div>';
  try {
    const [volume, distribution] = await Promise.all([
      api.get<VolumePoint[]>('/analytics/volume-trend'),
      api.get<Record<string, number>>('/analytics/escalation-frequency'),
    ]);
    const hours = volume.map(v => ({ label: v.hour, value: Number(v.patients) }));
    const categories = Object.entries(distribution).map(([label, value]) => ({ label, value: Number(value) }));
    const total = hours.reduce((sum, h) => sum + h.value, 0);
    const peak = Math.max(0, ...hours.map(h => h.value));
    const recent = total ? hours.find(h => h.value === peak)?.label : null;
    const rows = volume.map(item => `<tr>
      <td>${escapeHtml(item.bucket_start.slice(0, 10))}</td>
      <td>${escapeHtml(item.hour)}</td><td>${Number(item.patients)}</td></tr>`).join('');
    container.innerHTML = heading('Analytics', 'Session volume by UTC hour and the full assessment history.', refreshButton) + `
      <div class="grid grid-cols-1 sm:grid-cols-3 gap-4 mb-5">
        ${statTile('Recent sessions', String(total), 'Current hour and previous 23 hours')}
        ${statTile('Peak hour', recent ?? '—', peak ? `${peak} sessions · first peak in UTC` : 'No recent sessions')}
        ${statTile('All assessments', String(categories.reduce((n, row) => n + row.value, 0)), 'Across all recorded days')}
      </div>
      <div class="work-split">
        <section class="panel">
          ${panelHeader('Hourly activity', 'The final hour is still in progress. Hover over a point for its count.')}
          ${hours.length && total ? lineChart(hours) : '<p class="hint mb-5">No sessions during this period.</p>'}
          <details><summary class="text-sm mt-3">View hourly counts in UTC</summary>
            <div class="table-scroll mt-3"><table class="data-table"><thead><tr>
              <th>Date</th><th>Hour</th><th>Sessions</th></tr></thead><tbody>${rows}</tbody></table></div>
          </details>
        </section>
        <section class="panel">
          ${panelHeader('Severity distribution', 'All recorded sessions, including resolved reviews.')}
          ${categories.some(row => row.value > 0)
            ? barChart(categories, { color: severityColor('low'), width: 360, height: 194 })
            : '<p class="hint">No assessments recorded.</p>'}
          <div class="work-list">${categories.map(row => `<article>
            <span>${escapeHtml(row.label)}</span><strong>${row.value}</strong></article>`).join('')}</div>
        </section>
      </div>`;
    container.querySelector<HTMLButtonElement>('#refresh')!.onclick = () => void renderAnalytics(container);
  } catch (error) {
    showError(container, error, () => renderAnalytics(container));
  }
}
