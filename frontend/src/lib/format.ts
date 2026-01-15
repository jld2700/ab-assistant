export function fmtTime(ms?: number): string {
  if (!ms) return "";
  try {
    return new Date(ms).toISOString();
  } catch {
    return String(ms);
  }
}

export function clsx(...parts: Array<string | false | null | undefined>): string {
  return parts.filter(Boolean).join(" ");
}

export function pretty(obj: unknown): string {
  try {
    return JSON.stringify(obj, null, 2);
  } catch {
    return String(obj);
  }
}

