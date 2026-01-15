export type SseMessage = {
  event?: string;
  data?: string;
  id?: string;
  retry?: number;
};

type ParsedFrame = { event?: string; data?: string };

function parseFrame(raw: string): ParsedFrame | null {
  const lines = raw.split(/\r?\n/);
  let eventName = "";
  const dataLines: string[] = [];

  for (const line of lines) {
    if (!line || line.startsWith(":")) continue;
    const idx = line.indexOf(":");
    const field = (idx >= 0 ? line.slice(0, idx) : line).trim();
    const value = idx >= 0 ? line.slice(idx + 1).replace(/^ /, "") : "";

    if (field === "event") eventName = value;
    if (field === "data") dataLines.push(value);
  }

  if (!eventName && dataLines.length === 0) return null;
  return { event: eventName || undefined, data: dataLines.length ? dataLines.join("\n") : undefined };
}

/**
 * Read a fetch() Response body as SSE.
 *
 * Note: backend uses POST + text/event-stream (EventSource can't POST), so we parse manually.
 */
export async function readSseStream(
  res: Response,
  onMessage: (msg: ParsedFrame) => void,
  options?: { signal?: AbortSignal }
): Promise<void> {
  if (!res.body) {
    throw new Error("response body is empty");
  }
  const reader = res.body.getReader();
  const decoder = new TextDecoder("utf-8");

  let buffer = "";
  while (true) {
    if (options?.signal?.aborted) {
      try {
        reader.cancel();
      } catch {}
      return;
    }

    const { value, done } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });

    // SSE frames are separated by blank line.
    let idx = buffer.indexOf("\n\n");
    while (idx >= 0) {
      const rawFrame = buffer.slice(0, idx);
      buffer = buffer.slice(idx + 2);
      const parsed = parseFrame(rawFrame);
      if (parsed) onMessage(parsed);
      idx = buffer.indexOf("\n\n");
    }
  }

  // flush leftover frame if any
  const leftover = buffer.trim();
  if (leftover) {
    const parsed = parseFrame(leftover);
    if (parsed) onMessage(parsed);
  }
}

