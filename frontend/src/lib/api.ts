export type SessionListItem = {
  sessionId: string;
  updatedAtMs?: number;
};

export type ExecutionEvent = {
  workflowId: string;
  timestampMs: number;
  type: string;
  message?: string;
  payload?: Record<string, unknown>;
  terminal?: boolean;
};

export type SessionMessage = { role: string; text: string; ts: number };

export type MiddleSummary = {
  bullets?: string[];
  pendingClarifications?: string[];
  constraints?: string[];
};

export type SessionMemory = {
  sessionId: string;
  ownerId?: string;
  version?: number;
  updatedAt?: number;
  initialMessages?: SessionMessage[];
  recentMessages?: SessionMessage[];
  messages?: SessionMessage[];
  middleSummary?: MiddleSummary;
};

export type EpisodicEntry = {
  id: string;
  ownerId: string;
  sessionId: string;
  workflowId: string;
  stepId?: string;
  createdAt: number;
  eventType: string;
  importance?: number;
  text: string;
  evidenceRef?: unknown;
};

export type MemoryContext = Record<string, unknown>;

async function requestJson<T>(url: string): Promise<T> {
  const res = await fetch(url, { method: "GET" });
  const text = await res.text();
  if (!res.ok) {
    throw new Error(`${res.status} ${res.statusText}: ${text}`);
  }
  return JSON.parse(text) as T;
}

async function requestJsonWithMethod<T>(url: string, method: "GET" | "POST"): Promise<T> {
  const res = await fetch(url, { method });
  const text = await res.text();
  if (!res.ok) {
    throw new Error(`${res.status} ${res.statusText}: ${text}`);
  }
  return JSON.parse(text) as T;
}

export const api = {
  listSessions: () => requestJson<SessionListItem[]>("/api/debug/sessions"),
  listEventLogs: () => requestJson<string[]>("/api/debug/event-logs"),
  listWorkflows: (sessionId: string) =>
    requestJson<string[]>(`/api/debug/sessions/workflows?sessionId=${encodeURIComponent(sessionId)}`),
  readEvents: (workflowId: string, limit = 2000) =>
    requestJson<ExecutionEvent[]>(
      `/api/debug/event-logs/read?workflowId=${encodeURIComponent(workflowId)}&limit=${encodeURIComponent(String(limit))}`
    ),
  readSessionEvents: (sessionId: string, limit = 2000) =>
    requestJson<ExecutionEvent[]>(
      `/api/debug/session-logs/read?sessionId=${encodeURIComponent(sessionId)}&limit=${encodeURIComponent(String(limit))}`
    ),
  getSessionMemory: (sessionId: string) =>
    requestJson<SessionMemory>(`/api/debug/memory/session?sessionId=${encodeURIComponent(sessionId)}`),
  getEpisodic: (sessionId: string, q = "", limit = 100) =>
    requestJson<EpisodicEntry[]>(
      `/api/debug/memory/episodic?sessionId=${encodeURIComponent(sessionId)}&q=${encodeURIComponent(q)}&limit=${encodeURIComponent(
        String(limit)
      )}`
    ),
  getContext: (sessionId: string, query = "") =>
    requestJson<MemoryContext>(
      `/api/debug/memory/context?sessionId=${encodeURIComponent(sessionId)}&query=${encodeURIComponent(query)}`
    ),
  getPaths: (sessionId: string, workflowId?: string) =>
    requestJson<Record<string, unknown>>(
      `/api/debug/sessions/paths?sessionId=${encodeURIComponent(sessionId)}&workflowId=${encodeURIComponent(workflowId || "")}`
    ),
  generateExample: (turns = 12, topic?: string) => {
    const q = new URLSearchParams();
    q.set("turns", String(turns));
    if (topic && topic.trim()) {
      q.set("topic", topic.trim());
    }
    return requestJsonWithMethod<Record<string, unknown>>(`/api/debug/memory/example?${q.toString()}`, "POST");
  }
};
