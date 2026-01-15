import { useEffect, useMemo, useRef, useState } from "react";
import { Badge } from "../components/Badge";
import { Card, CardBody, CardHeader } from "../components/Card";
import { clsx, fmtTime, pretty } from "../lib/format";
import { api } from "../lib/api";
import { readSseStream } from "../lib/sse";

type ExecutionEvent = {
  workflowId: string;
  timestampMs: number;
  type: string;
  message?: string;
  payload?: Record<string, unknown>;
  terminal?: boolean;
};

type ChatRequest = {
  sessionId?: string;
  workflowId?: string;
  message: string;
  context?: Record<string, unknown>;
  metadata?: Record<string, unknown>;
};

type TimelineItem = { eventName: string; event: ExecutionEvent };

const STORAGE_SESSION_ID = "abassistant.chat.sessionId";
const STORAGE_WORKFLOW_ID = "abassistant.chat.workflowId";
const STORAGE_RECENT_SESSIONS = "abassistant.chat.recentSessionIds";
const STORAGE_TIMELINE_PREFIX = "abassistant.chat.timeline.";

function randomSessionId() {
  const a = crypto.getRandomValues(new Uint32Array(2));
  return `ui-${a[0].toString(16)}${a[1].toString(16)}`;
}

function variantForType(type?: string) {
  if (type === "COMPLETED") return "ok";
  if (type === "ERROR") return "err";
  if (type === "WORKFLOW_CANCELLED") return "err";
  if (type === "NEED_USER_INPUT") return "warn";
  return "default";
}

export function ChatPage() {
  const [sessionId, setSessionId] = useState<string>(() => {
    try {
      const stored = localStorage.getItem(STORAGE_SESSION_ID);
      return stored && stored.trim() ? stored.trim() : randomSessionId();
    } catch {
      return randomSessionId();
    }
  });
  const [workflowId, setWorkflowId] = useState<string>(() => {
    try {
      const stored = localStorage.getItem(STORAGE_WORKFLOW_ID);
      return stored && stored.trim() ? stored.trim() : "";
    } catch {
      return "";
    }
  });
  const [recentSessionIds, setRecentSessionIds] = useState<string[]>(() => {
    try {
      const raw = localStorage.getItem(STORAGE_RECENT_SESSIONS);
      if (!raw) return [];
      const parsed = JSON.parse(raw) as unknown;
      if (!Array.isArray(parsed)) return [];
      return parsed.filter((x) => typeof x === "string" && x.trim()).map((x) => x.trim());
    } catch {
      return [];
    }
  });
  const [message, setMessage] = useState<string>("");
  const [status, setStatus] = useState<"idle" | "streaming" | "error">("idle");
  const [error, setError] = useState<string>("");
  const [timeline, setTimeline] = useState<TimelineItem[]>([]);
  const [showOlder, setShowOlder] = useState<boolean>(false);

  const abortRef = useRef<AbortController | null>(null);

  const currentWorkflowId = useMemo(() => (workflowId || "").trim(), [workflowId]);
  const needUserInput = useMemo(() => {
    let lastNeed = -1;
    let lastReply = -1;
    for (let i = 0; i < timeline.length; i++) {
      const t = timeline[i]?.event?.type;
      if (t === "NEED_USER_INPUT") lastNeed = i;
      if (t === "USER_REPLY_RECEIVED") lastReply = i;
    }
    return lastNeed >= 0 && lastNeed > lastReply;
  }, [timeline]);

  function reset() {
    abortRef.current?.abort();
    abortRef.current = null;
    setTimeline([]);
    setError("");
    setStatus("idle");
  }

  function rememberSessionId(sid: string) {
    const v = sid.trim();
    if (!v) return;
    setRecentSessionIds((prev) => {
      const next = [v, ...prev.filter((x) => x !== v)].slice(0, 20);
      try {
        localStorage.setItem(STORAGE_RECENT_SESSIONS, JSON.stringify(next));
      } catch {
        // ignore
      }
      return next;
    });
  }

  async function loadHistoryFromBackend() {
    let wid = currentWorkflowId;
    if (!wid) {
      const sid = sessionId.trim();
      if (!sid) return;
      const wfs = await api.listWorkflows(sid);
      wid = wfs.length ? wfs[wfs.length - 1] : "";
      if (!wid) return;
      setWorkflowId(wid);
    }
    setStatus("idle");
    setError("");
    try {
      const events = await api.readEvents(wid, 2000);
      const items: TimelineItem[] = (events || []).map((ev) => ({ eventName: ev.type, event: ev as any }));
      setTimeline(items);
      try {
        localStorage.setItem(STORAGE_TIMELINE_PREFIX + wid, JSON.stringify(items.slice(-500)));
      } catch {
        // ignore
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
      setStatus("error");
    }
  }

  async function send() {
    const text = message.trim();
    if (!text) return;
    // Avoid multiple concurrent SSE streams for the same workflowId: the backend supports multiple
    // subscribers, but UX is clearer if the UI keeps only one active stream.
    abortRef.current?.abort();
    abortRef.current = null;
    setMessage("");
    setStatus("streaming");
    setError("");

    const controller = new AbortController();
    abortRef.current = controller;

    const widForRequest = needUserInput ? currentWorkflowId : "";
    const body: ChatRequest = {
      sessionId: sessionId.trim() || undefined,
      workflowId: widForRequest || undefined,
      message: text,
      context: {},
      metadata: { client: "ui", ts: Date.now() }
    };
    rememberSessionId(sessionId);

    try {
      const res = await fetch("/chat/stream", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(body),
        signal: controller.signal
      });

      if (!res.ok) {
        const t = await res.text();
        throw new Error(`${res.status} ${res.statusText}: ${t}`);
      }

      await readSseStream(
        res,
        (msg) => {
          if (!msg.data) return;
          try {
            const ev = JSON.parse(msg.data) as ExecutionEvent;
            // Server echoes workflowId on every event; capture it once for continuation/replay.
            if (ev.workflowId && !currentWorkflowId) {
              setWorkflowId(ev.workflowId);
            }
            setTimeline((prev) => [...prev, { eventName: msg.event || ev.type || "message", event: ev }]);
            // Backend closes the SSE stream on NEED_USER_INPUT/COMPLETED/ERROR.
            // `terminal` is not part of the JSON payload anymore, so rely on type + stream end.
            if (ev.type === "COMPLETED" || ev.type === "ERROR" || ev.type === "WORKFLOW_CANCELLED") {
              controller.abort();
              abortRef.current = null;
              setStatus("idle");
              setWorkflowId("");
            }
          } catch {
            // ignore malformed SSE payload
          }
        },
        { signal: controller.signal }
      );
      // Stream ended normally (e.g. NEED_USER_INPUT). Allow user to send the next message.
      abortRef.current = null;
      setStatus("idle");
    } catch (e) {
      if (controller.signal.aborted) {
        setStatus("idle");
        return;
      }
      setStatus("error");
      setError(e instanceof Error ? e.message : String(e));
    }
  }

  // Persist sessionId and timeline snapshots for "refresh recovery".
  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_SESSION_ID, sessionId);
    } catch {
      // ignore
    }
  }, [sessionId]);

  useEffect(() => {
    const wid = currentWorkflowId;
    if (!wid) return;
    if (!timeline.length) return;
    try {
      localStorage.setItem(STORAGE_TIMELINE_PREFIX + wid, JSON.stringify(timeline.slice(-500)));
    } catch {
      // ignore
    }
  }, [currentWorkflowId, timeline]);

  // Restore timeline from localStorage when sessionId changes (or after refresh).
  useEffect(() => {
    const wid = currentWorkflowId;
    if (!wid) return;
    try {
      const raw = localStorage.getItem(STORAGE_TIMELINE_PREFIX + wid);
      if (!raw) return;
      const parsed = JSON.parse(raw) as unknown;
      if (!Array.isArray(parsed)) return;
      // Only apply if we don't already have a timeline in memory.
      if (timeline.length === 0) {
        setTimeline(parsed as TimelineItem[]);
      }
    } catch {
      // ignore
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [currentWorkflowId]);

  useEffect(() => {
    try {
      if (currentWorkflowId) {
        localStorage.setItem(STORAGE_WORKFLOW_ID, currentWorkflowId);
      } else {
        localStorage.removeItem(STORAGE_WORKFLOW_ID);
      }
    } catch {
      // ignore
    }
  }, [currentWorkflowId]);

  const lastNeedUserInput = useMemo(() => {
    for (let i = timeline.length - 1; i >= 0; i--) {
      if (timeline[i].event.type === "NEED_USER_INPUT") return timeline[i].event;
    }
    return null;
  }, [timeline]);

  const lastAnswer = useMemo(() => {
    for (let i = timeline.length - 1; i >= 0; i--) {
      const ev = timeline[i].event;
      if (ev.type === "COMPLETED") {
        const answer = (ev.payload?.answer as string | undefined) || ev.message || "";
        return answer;
      }
    }
    return "";
  }, [timeline]);

  const timelineNewestFirst = useMemo(() => [...timeline].reverse(), [timeline]);
  const timelineVisibleMax = 30;
  const visibleTimeline = useMemo(() => timelineNewestFirst.slice(0, timelineVisibleMax), [timelineNewestFirst]);
  const olderTimeline = useMemo(() => timelineNewestFirst.slice(timelineVisibleMax), [timelineNewestFirst]);

  return (
    <div className="min-h-screen">
      <div className="sticky top-0 z-10 border-b border-white/10 bg-slate-950/70 backdrop-blur">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-3 px-4 py-3">
          <div className="flex items-center gap-3">
            <div className="h-2.5 w-2.5 rounded-full bg-sky-400 shadow-[0_0_0_6px_rgba(56,189,248,0.16)]" />
            <div className="text-sm font-semibold tracking-wide">Chat (SSE)</div>
            <Badge>{status}</Badge>
          </div>
          <div className="flex items-center gap-2 text-xs text-slate-300/70">
            <span className="text-slate-400">workflow</span>
            <code className="rounded bg-white/5 px-2 py-1">{currentWorkflowId || "-"}</code>
            <a className="text-sky-300 hover:underline" href="/sessions">
              sessions
            </a>
          </div>
        </div>
      </div>

      <div className="mx-auto grid max-w-7xl grid-cols-1 gap-4 px-4 py-4 lg:grid-cols-[420px_1fr]">
        <Card>
          <CardHeader
            title="Input"
            subtitle={
              <span>
                Same endpoint for first question + follow-up. Keep a stable <code className="rounded bg-white/5 px-1">sessionId</code>.
              </span>
            }
            right={
              <button
                onClick={reset}
                className="rounded-xl border border-white/10 bg-white/5 px-3 py-1.5 text-xs text-slate-200 hover:bg-white/10"
              >
                clear
              </button>
            }
          />
          <CardBody className="space-y-3">
            {error ? (
              <div className="rounded-2xl border border-rose-400/20 bg-rose-400/10 px-3 py-2 text-xs text-rose-100">
                <div className="font-semibold">Request failed</div>
                <div className="mt-1 whitespace-pre-wrap break-words opacity-90">{error}</div>
              </div>
            ) : null}

            <div className="space-y-2">
              <div className="text-xs text-slate-300/70">sessionId</div>
              <div className="flex gap-2">
                <input
                  value={sessionId}
                  onChange={(e) => setSessionId(e.target.value)}
                  className="w-full rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-sm text-slate-100 placeholder:text-slate-400/60"
                  placeholder="sessionId..."
                />
                <button
                  onClick={() => {
                    const sid = randomSessionId();
                    setSessionId(sid);
                    setWorkflowId("");
                    setTimeline([]);
                    setError("");
                    setStatus("idle");
                    rememberSessionId(sid);
                  }}
                  className="rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-xs text-slate-200 hover:bg-white/10"
                >
                  new
                </button>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <button
                  onClick={() => {
                    // Start a new workflow on next send (but keep sessionId).
                    setWorkflowId("");
                    setTimeline([]);
                    setError("");
                    setStatus("idle");
                  }}
                  className="rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-xs text-slate-200 hover:bg-white/10"
                >
                  new workflow
                </button>
                <button
                  onClick={loadHistoryFromBackend}
                  className="rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-xs text-slate-200 hover:bg-white/10"
                  disabled={!sessionId.trim()}
                >
                  load history
                </button>
                <span className="text-xs text-slate-300/70">
                  from <code className="rounded bg-white/5 px-1">data/executions/&lt;workflowId&gt;.jsonl</code>
                </span>
              </div>
              {recentSessionIds.length ? (
                <div className="flex flex-wrap items-center gap-2">
                  <span className="text-xs text-slate-300/70">recent:</span>
                  {recentSessionIds.slice(0, 6).map((sid) => (
                    <button
                      key={sid}
                      onClick={() => {
                        setSessionId(sid);
                        setTimeline([]);
                        setError("");
                        setStatus("idle");
                        rememberSessionId(sid);
                      }}
                      className="rounded-full border border-white/10 bg-white/5 px-2 py-1 text-xs text-slate-200 hover:bg-white/10"
                      title={sid}
                    >
                      {sid}
                    </button>
                  ))}
                </div>
              ) : null}
            </div>

            <div className="space-y-2">
              <div className="flex items-center justify-between">
                <div className="text-xs text-slate-300/70">message</div>
                {needUserInput ? (
                  <Badge variant="warn">NEED_USER_INPUT</Badge>
                ) : (
                  <Badge variant="default">ask / reply</Badge>
                )}
              </div>
              <textarea
                value={message}
                onChange={(e) => setMessage(e.target.value)}
                rows={5}
                className="w-full resize-none rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-sm text-slate-100 placeholder:text-slate-400/60"
                placeholder={needUserInput ? "Reply to the clarifying question..." : "Ask something..."}
              />
              <div className="flex items-center gap-2">
                <button
                  onClick={send}
                  disabled={status === "streaming" || !message.trim()}
                  className={clsx(
                    "rounded-xl border px-3 py-2 text-xs",
                    status === "streaming" || !message.trim()
                      ? "cursor-not-allowed border-white/10 bg-white/5 text-slate-400"
                      : "border-sky-400/30 bg-sky-400/10 text-slate-100 hover:bg-sky-400/15"
                  )}
                >
                  send (POST /chat/stream)
                </button>
                {status === "streaming" ? (
                  <button
                    onClick={() => abortRef.current?.abort()}
                    className="rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-xs text-slate-200 hover:bg-white/10"
                  >
                    stop
                  </button>
                ) : null}
              </div>
            </div>

            {lastNeedUserInput ? (
              <div className="rounded-2xl border border-amber-400/20 bg-amber-400/10 p-3 text-sm text-amber-100">
                <div className="flex items-center justify-between gap-2">
                  <div className="font-semibold">Clarifying question</div>
                  <span className="text-xs opacity-80">{fmtTime(lastNeedUserInput.timestampMs)}</span>
                </div>
                <div className="mt-2 whitespace-pre-wrap break-words">
                  {(lastNeedUserInput.payload?.question as string | undefined) || lastNeedUserInput.message || ""}
                </div>
              </div>
            ) : null}

            {lastAnswer ? (
              <div className="rounded-2xl border border-emerald-400/20 bg-emerald-400/10 p-3 text-sm text-emerald-100">
                <div className="flex items-center justify-between gap-2">
                  <div className="font-semibold">Latest answer</div>
                </div>
                <div className="mt-2 whitespace-pre-wrap break-words">{lastAnswer}</div>
              </div>
            ) : null}
          </CardBody>
        </Card>

        <Card>
          <CardHeader title="Timeline (SSE events)" subtitle={`${timeline.length} events`} />
          <CardBody className="space-y-2">
            {timeline.length === 0 ? (
              <div className="text-sm text-slate-300/70">No events yet. Send a message to start streaming.</div>
            ) : (
              <>
                <div className="max-h-[70vh] space-y-2 overflow-auto pr-1">
                  {visibleTimeline.map((t, idx) => (
                    <details
                      key={idx}
                      className="group rounded-2xl border border-white/10 bg-white/5 open:bg-white/7"
                      open={idx === 0}
                    >
                      <summary className="flex cursor-pointer list-none items-start justify-between gap-3 px-3 py-3">
                        <div className="min-w-0">
                          <div className="flex flex-wrap items-center gap-2">
                            <Badge variant={variantForType(t.event.type) as any}>{t.event.type}</Badge>
                            <span className="text-xs text-slate-300/70">{fmtTime(t.event.timestampMs)}</span>
                          </div>
                          <div className="mt-1 truncate text-sm">{t.event.message || ""}</div>
                        </div>
                        <span className="text-xs text-slate-300/70 group-open:hidden">details</span>
                        <span className="text-xs text-slate-300/70 hidden group-open:inline">collapse</span>
                      </summary>
                      <pre className="border-t border-white/10 px-3 py-3 text-xs text-slate-200/90 whitespace-pre-wrap break-words">
                        {pretty(t.event)}
                      </pre>
                    </details>
                  ))}

                  {olderTimeline.length ? (
                    <div className="rounded-2xl border border-white/10 bg-white/5">
                      <button
                        type="button"
                        onClick={() => setShowOlder((v) => !v)}
                        className="flex w-full items-center justify-between gap-3 px-3 py-3 text-left"
                      >
                        <div className="text-sm font-semibold">Older events</div>
                        <div className="flex items-center gap-2">
                          <Badge>{olderTimeline.length}</Badge>
                          <span className="text-xs text-slate-300/70">{showOlder ? "collapse" : "expand"}</span>
                        </div>
                      </button>
                      {showOlder ? (
                        <div className="border-t border-white/10 px-3 py-3">
                          <div className="space-y-2">
                            {olderTimeline.map((t, idx) => (
                              <details
                                key={`older-${idx}`}
                                className="group rounded-2xl border border-white/10 bg-white/5 open:bg-white/7"
                              >
                                <summary className="flex cursor-pointer list-none items-start justify-between gap-3 px-3 py-3">
                                  <div className="min-w-0">
                                    <div className="flex flex-wrap items-center gap-2">
                                      <Badge variant={variantForType(t.event.type) as any}>{t.event.type}</Badge>
                                      <span className="text-xs text-slate-300/70">{fmtTime(t.event.timestampMs)}</span>
                                    </div>
                                    <div className="mt-1 truncate text-sm">{t.event.message || ""}</div>
                                  </div>
                                  <span className="text-xs text-slate-300/70 group-open:hidden">details</span>
                                  <span className="text-xs text-slate-300/70 hidden group-open:inline">collapse</span>
                                </summary>
                                <pre className="border-t border-white/10 px-3 py-3 text-xs text-slate-200/90 whitespace-pre-wrap break-words">
                                  {pretty(t.event)}
                                </pre>
                              </details>
                            ))}
                          </div>
                        </div>
                      ) : null}
                    </div>
                  ) : null}
                </div>
              </>
            )}
          </CardBody>
        </Card>
      </div>
    </div>
  );
}
