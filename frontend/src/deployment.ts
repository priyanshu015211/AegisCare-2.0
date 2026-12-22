export function matchesRuntime(mode: string, apiOrigin: string, reported: string): boolean {
  if (mode !== reported) return false;
  if (mode === 'development') return true;
  if (mode !== 'staging' && mode !== 'production') return false;
  if (!apiOrigin) return true; // Same-origin proxy.
  try {
    const url = new URL(apiOrigin);
    return url.protocol === 'https:' && url.origin === apiOrigin;
  } catch {
    return false;
  }
}

export function visibleInMode(id: string, mode: string): boolean {
  return mode === 'development' || id === 'coordination' || id === 'admin';
}

export function canOpen(id: string, role: string, mode: string): boolean {
  if (!visibleInMode(id, mode)) return false;
  if (id === 'admin') return role === 'ADMIN' || role === 'CLINIC_ADMIN';
  if (id === 'coordination') return mode === 'development' || role !== 'ADMIN';
  return role === 'ADMIN' || role === 'CLINICIAN';
}
