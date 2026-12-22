// Use the schedule response as the time reference. Missing timestamps fail closed.
export function canComplete(start: string, serverTime: string): boolean {
  return Date.parse(start) <= Date.parse(serverTime);
}
