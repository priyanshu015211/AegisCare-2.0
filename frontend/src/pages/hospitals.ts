import { escapeHtml } from '../components/ui';

export interface Hospital {
  id: string;
  name: string;
  city: string;
  totalBeds: number;
  currentOccupancy: number;
  erCapacity: number;
  erOccupancy: number;
  ambulances: number;
  hasEmergency: boolean;
  hasIcu: boolean;
}

export function hospitalOptions(hospitals: Hospital[]) {
  return hospitals.map(h => `<option value="${escapeHtml(h.id)}">${escapeHtml(h.name)} · ${escapeHtml(h.city)}</option>`).join('');
}
