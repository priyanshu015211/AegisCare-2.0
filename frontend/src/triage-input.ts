export function parseSymptoms(raw: string): string[] {
  const unique = new Map<string, string>();
  for (const value of raw.split(',')) {
    const text = value.trim();
    if (text.length > 100) throw new Error('Limit each symptom to 100 characters.');
    if (text && !unique.has(text.toLowerCase())) unique.set(text.toLowerCase(), text);
  }
  if (!unique.size) throw new Error('Enter at least one symptom.');
  if (unique.size > 12) throw new Error('Enter up to 12 distinct symptoms.');
  return [...unique.values()];
}
