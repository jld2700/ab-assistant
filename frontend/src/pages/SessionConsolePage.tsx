import { useEffect, useMemo, useRef, useState } from "react";
import { api, EpisodicEntry, ExecutionEvent, MemoryContext, SessionListItem, SessionMemory } from "../lib/api";
import { fmtTime, pretty, prettyEvent, smartFormatCompact } from "../lib/format";
import { Badge } from "../components/Badge";
import { Card, CardBody, CardHeader } from "../components/Card";
import { Tabs } from "../components/Tabs";

// Component to display formatted JSON with proper handling of special characters
function FormattedJsonViewer({ data }: { data: unknown }) {
  const formatted = useMemo(() => {
    return smartFormatCompact(data);
  }, [data]);

  return (
    <pre className="whitespace-pre-wrap break-words">{formatted}</pre>
  );
}

function typeVariant(type?: string): "default" | "ok" | "warn" | "err" {
  if (type === "COMPLETED") return "ok";
  if (type === "ERROR") return "err";
  if (type === "WORKFLOW_CANCELLED") return "err";
  if (type === "NEED_USER_INPUT") return "warn";
  return "default";
}

function safeStr(v: unknown): string {
  return typeof v === "string" ? v : "";
}

function pickStr(obj: unknown, key: string): string {
  if (!obj || typeof obj !== "object") return "";
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  return safeStr((obj as any)[key]);
}

function eventMarkers(e: ExecutionEvent): string[] {
  const markers: string[] = [];
  const stepId = pickStr(e.payload, "stepId");
  const toolName = pickStr(e.payload, "toolName");
  const tag = pickStr(e.payload, "tag");
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  const planId = pickStr(e.payload && typeof e.payload === "object" ? (e.payload as any).plan : undefined, "id");

  if (planId) markers.push(`plan=${planId}`);
  if (stepId) markers.push(`step=${stepId}`);
  if (toolName) markers.push(`tool=${toolName}`);
  if (tag) markers.push(`tag=${tag}`);
  if (e.terminal) markers.push("terminal");

  return markers;
}

function eventSummary(e: ExecutionEvent): string {
  const base = safeStr(e.message);
  const toolName = pickStr(e.payload, "toolName");
  const question = pickStr(e.payload, "question");
  const planGoal = (() => {
    const plan = (e.payload && typeof e.payload === "object" ? (e.payload as any).plan : null) as unknown;
    return pickStr(plan, "goal");
  })();
  const tag = pickStr(e.payload, "tag");

  if (e.type === "NEED_USER_INPUT" && question) return question;
  if (e.type === "TOOL_CALL" && toolName) return `call ${toolName}`;
  if (e.type === "TOOL_RESULT" && toolName) return `result ${toolName}`;
  if (e.type === "PLAN_CREATED" && planGoal) return planGoal;
  if (e.type === "LLM_CALL") return tag ? `llm call · ${tag}` : "llm call";
  if (e.type === "LLM_RESULT") return tag ? `llm result · ${tag}` : "llm result";
  if (e.type === "LLM_ERROR") return tag ? `llm error · ${tag}` : "llm error";

  if (base) return base;

  const markers = eventMarkers(e);
  if (markers.length) return markers.join(" · ");

  const keys = e.payload ? Object.keys(e.payload) : [];
  if (keys.length) return `payload: ${keys.slice(0, 4).join(", ")}${keys.length > 4 ? ", ..." : ""}`;

  return "(no message)";
}

export function SessionConsolePage() {
  const [status, setStatus] = useState<string>("idle");
  const [error, setError] = useState<string>("");
  const [sessions, setSessions] = useState<SessionListItem[]>([]);
  const [sessionFilter, setSessionFilter] = useState<string>("");
  const [sessionId, setSessionId] = useState<string>("");

  const [workflows, setWorkflows] = useState<string[]>([]);
  const [workflowId, setWorkflowId] = useState<string>("");
  const [events, setEvents] = useState<ExecutionEvent[]>([]);
  const [flowView, setFlowView] = useState<"session" | "workflow">("session");

  const [tab, setTab] = useState<"flow" | "eventLogs" | "memory" | "episodic" | "context" | "paths">("flow");
  const [memory, setMemory] = useState<SessionMemory | null>(null);
  const [episodic, setEpisodic] = useState<EpisodicEntry[]>([]);
  const [epiQuery, setEpiQuery] = useState<string>("");
  const [context, setContext] = useState<MemoryContext | null>(null);
  const [ctxQuery, setCtxQuery] = useState<string>("");
  const [paths, setPaths] = useState<Record<string, unknown> | null>(null);

  const [eventLogEvents, setEventLogEvents] = useState<ExecutionEvent[]>([]);
  const [eventLogWindowSize, setEventLogWindowSize] = useState<number>(200);
  const [eventLogScrollTop, setEventLogScrollTop] = useState<number>(0);
  const [eventLogOpenIndex, setEventLogOpenIndex] = useState<number>(-1);
  const [eventLogWorkflowFilter, setEventLogWorkflowFilter] = useState<string>("");
  const eventLogListRef = useRef<HTMLDivElement | null>(null);

  const filteredSessions = useMemo(() => {
    const q = sessionFilter.trim().toLowerCase();
    return sessions.filter((s) => !q || String(s.sessionId).toLowerCase().includes(q));
  }, [sessions, sessionFilter]);

  const eventLogWorkflowOptions = useMemo(() => {
    const set = new Set<string>();
    for (const wid of workflows) {
      if (wid) set.add(wid);
    }
    for (const e of eventLogEvents) {
      if (e.workflowId) set.add(e.workflowId);
    }
    return Array.from(set).sort();
  }, [eventLogEvents, workflows]);

  async function refreshSessions() {
    setStatus("loading sessions...");
    setError("");
    try {
      const list = await api.listSessions();
      setSessions(list);
      setStatus("ready");
    } catch (e) {
      setStatus("error");
      const msg = e instanceof Error ? e.message : String(e);
      setError(msg);
      console.error(e);
    }
  }

  async function loadSessionEventLog(nextSessionId: string) {
    if (!nextSessionId) return;
    setStatus("loading session log...");
    setError("");
    try {
      // Load workflows for this session
      const wfs = await api.listWorkflows(nextSessionId);

      // Load events from all workflows
      const allEvts: ExecutionEvent[] = [];
      for (const wf of wfs) {
        const wfEvts = await api.readEvents(wf, 2000).catch(() => [] as ExecutionEvent[]);
        allEvts.push(...wfEvts);
      }
      allEvts.sort((a, b) => a.timestampMs - b.timestampMs);

      setEventLogEvents(allEvts);
      setEventLogScrollTop(0);
      setEventLogOpenIndex(-1);
      setEventLogWorkflowFilter("");
      setStatus("ready");
    } catch (e) {
      setStatus("error");
      const msg = e instanceof Error ? e.message : String(e);
      setError(msg);
      console.error(e);
    }
  }

  async function generateDemo() {
    setStatus("generating demo...");
    setError("");
    try {
      const out = await api.generateExample(12, "排查生产 API p95 延迟升高");
      const sid = typeof out.sessionId === "string" ? out.sessionId : "";
      await refreshSessions();
      if (sid) {
        await loadSession(sid);
      }
      setStatus("ready");
    } catch (e) {
      setStatus("error");
      const msg = e instanceof Error ? e.message : String(e);
      setError(msg);
      console.error(e);
    }
  }

  async function loadSession(nextSessionId: string) {
    setSessionId(nextSessionId);
    setWorkflowId("");
    setWorkflows([]);
    setEvents([]);
    setMemory(null);
    setEpisodic([]);
    setContext(null);
    setPaths(null);
    setEventLogEvents([]);
    setEventLogScrollTop(0);
    setEventLogOpenIndex(-1);
    setEventLogWorkflowFilter("");
    setTab("flow");

    setStatus("loading session...");
    setError("");
    try {
      const [wfs, mem, epi, p] = await Promise.all([
        api.listWorkflows(nextSessionId),
        api.getSessionMemory(nextSessionId).catch(() => null),
        api.getEpisodic(nextSessionId, "", 100).catch(() => [] as EpisodicEntry[]),
        api.getPaths(nextSessionId, "").catch(() => null)
      ]);
      setWorkflows(wfs);
      setMemory(mem);
      setEpisodic(epi);
      setPaths(p);

      const latestWf = wfs.length ? wfs[wfs.length - 1] : "";
      setWorkflowId(latestWf);
      // Default to session-level timeline (aggregates multiple workflows).
      setFlowView("session");

      // Load events from all workflows for this session
      const allEvts: ExecutionEvent[] = [];
      for (const wf of wfs) {
        const wfEvts = await api.readEvents(wf, 2000).catch(() => [] as ExecutionEvent[]);
        allEvts.push(...wfEvts);
      }
      allEvts.sort((a, b) => a.timestampMs - b.timestampMs);
      setEvents(allEvts);
      setEventLogEvents(allEvts);

      if (latestWf) {
        const p2 = await api.getPaths(nextSessionId, latestWf).catch(() => p);
        setPaths(p2);
      }

      setStatus("ready");
    } catch (e) {
      setStatus("error");
      const msg = e instanceof Error ? e.message : String(e);
      setError(msg);
      console.error(e);
    }
  }

  async function loadWorkflow(nextWorkflowId: string) {
    setWorkflowId(nextWorkflowId);
    if (!nextWorkflowId) {
      setEvents([]);
      return;
    }
    setStatus("loading events...");
    setError("");
    try {
      const evts = await api.readEvents(nextWorkflowId, 2000);
      setEvents(evts);
      const p = await api.getPaths(sessionId, nextWorkflowId).catch(() => null);
      setPaths(p);
      setFlowView("workflow");
      setStatus("ready");
    } catch (e) {
      setStatus("error");
      const msg = e instanceof Error ? e.message : String(e);
      setError(msg);
      console.error(e);
    }
  }

  async function loadSessionFlow() {
    if (!sessionId) return;
    setStatus("loading session log...");
    setError("");
    try {
      const evts = await api.readSessionEvents(sessionId, 2000);
      setEvents(evts);
      setFlowView("session");
      setStatus("ready");
    } catch (e) {
      setStatus("error");
      const msg = e instanceof Error ? e.message : String(e);
      setError(msg);
      console.error(e);
    }
  }

  async function loadEpisodic() {
    if (!sessionId) return;
    setStatus("loading episodic...");
    setError("");
    try {
      const epi = await api.getEpisodic(sessionId, epiQuery, 200);
      setEpisodic(epi);
      setStatus("ready");
    } catch (e) {
      setStatus("error");
      const msg = e instanceof Error ? e.message : String(e);
      setError(msg);
      console.error(e);
    }
  }

  async function loadContext() {
    if (!sessionId) return;
    setStatus("loading context...");
    setError("");
    try {
      const ctx = await api.getContext(sessionId, ctxQuery);
      setContext(ctx);
      setStatus("ready");
    } catch (e) {
      setStatus("error");
      const msg = e instanceof Error ? e.message : String(e);
      setError(msg);
      console.error(e);
    }
  }

  useEffect(() => {
    refreshSessions();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (tab !== "eventLogs") return;
    if (!sessionId) return;
    if (eventLogEvents.length) return;
    loadSessionEventLog(sessionId);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tab]);

  useEffect(() => {
    if (tab !== "eventLogs") return;
    if (!sessionId) return;
    if (!eventLogEvents.length) return;
    if (!eventLogListRef.current) return;
    // Newest-first view: keep the scroll at the top (latest) by default.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tab, sessionId, eventLogEvents.length]);

  const eventLogVisibleEvents = useMemo(() => {
    const noThink = eventLogEvents.filter((e) => e.type !== "THINK");
    if (!eventLogWorkflowFilter) return noThink;
    return noThink.filter((e) => e.workflowId === eventLogWorkflowFilter);
  }, [eventLogEvents, eventLogWorkflowFilter]);

  const eventLogDisplayEvents = useMemo(() => {
    // Display newest first for readability.
    return [...eventLogVisibleEvents].reverse();
  }, [eventLogVisibleEvents]);

  useEffect(() => {
    setEventLogOpenIndex(-1);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [eventLogWorkflowFilter]);

  return (
    <div className="min-h-screen">
      <div className="sticky top-0 z-10 border-b border-white/10 bg-slate-950/70 backdrop-blur">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-3 px-4 py-3">
          <div className="flex items-center gap-3">
            <div className="h-2.5 w-2.5 rounded-full bg-sky-400 shadow-[0_0_0_6px_rgba(56,189,248,0.16)]" />
            <div className="text-sm font-semibold tracking-wide">AB Assistant Console</div>
            <Badge>{status}</Badge>
          </div>
          <div className="flex items-center gap-2 text-xs text-slate-300/70">
            <a className="text-sky-300 hover:underline" href="/debug/sessions" target="_blank" rel="noreferrer">
              backend debug page
            </a>
          </div>
        </div>
      </div>

      <div className="mx-auto grid max-w-7xl grid-cols-1 gap-4 px-4 py-4 lg:grid-cols-[360px_1fr]">
        <Card>
          <CardHeader
            title="Sessions"
            right={
              <button
                onClick={refreshSessions}
                className="rounded-xl border border-white/10 bg-white/5 px-3 py-1.5 text-xs text-slate-200 hover:bg-white/10"
              >
                refresh
              </button>
            }
            subtitle={`${filteredSessions.length} sessions`}
          />
          <CardBody className="space-y-3">
            {error ? (
              <div className="rounded-2xl border border-rose-400/20 bg-rose-400/10 px-3 py-2 text-xs text-rose-100">
                <div className="font-semibold">Backend request failed</div>
                <div className="mt-1 whitespace-pre-wrap break-words opacity-90">{error}</div>
                <div className="mt-2 text-rose-100/80">
                  Check backend is running on <code className="rounded bg-black/20 px-1">http://localhost:8080</code>{" "}
                  (or set <code className="rounded bg-black/20 px-1">VITE_BACKEND_URL</code>).
                </div>
              </div>
            ) : null}

            <input
              value={sessionFilter}
              onChange={(e) => setSessionFilter(e.target.value)}
              placeholder="filter sessionId..."
              className="w-full rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-sm text-slate-100 placeholder:text-slate-400/60"
            />

            <div className="max-h-[56vh] overflow-auto rounded-xl border border-white/10">
              {filteredSessions.length === 0 ? (
                <div className="space-y-3 px-3 py-4 text-xs text-slate-300/70">
                  <div>No sessions found.</div>
                  <button
                    onClick={generateDemo}
                    className="rounded-xl border border-sky-400/30 bg-sky-400/10 px-3 py-2 text-xs text-slate-100 hover:bg-sky-400/15"
                  >
                    generate demo session
                  </button>
                </div>
              ) : (
                filteredSessions.map((s) => (
                  <button
                    key={s.sessionId}
                    onClick={() => loadSession(s.sessionId)}
                    className={[
                      "flex w-full items-start justify-between gap-3 border-b border-white/5 px-3 py-3 text-left hover:bg-white/5",
                      s.sessionId === sessionId ? "bg-sky-400/10" : ""
                    ].join(" ")}
                  >
                    <div className="min-w-0">
                      <div className="truncate text-sm font-semibold">{s.sessionId}</div>
                      <div className="mt-1 text-xs text-slate-300/70">{fmtTime(s.updatedAtMs)}</div>
                    </div>
                    <Badge>session</Badge>
                  </button>
                ))
              )}
            </div>

            <div className="space-y-2">
              <div className="text-xs text-slate-300/70">Workflows</div>
              <div className="flex items-center gap-2">
                <select
                  value={workflowId}
                  onChange={(e) => setWorkflowId(e.target.value)}
                  className="w-full rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-sm"
                >
                  <option value="">{workflows.length ? "select workflow..." : "no workflows"}</option>
                  {workflows.map((wf) => (
                    <option key={wf} value={wf}>
                      {wf}
                    </option>
                  ))}
                </select>
                <button
                  onClick={() => loadWorkflow(workflowId)}
                  className="rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-xs text-slate-200 hover:bg-white/10"
                  disabled={!workflowId}
                >
                  load
                </button>
              </div>
              <div className="text-xs text-slate-300/70">{workflows.length} workflows</div>
            </div>
          </CardBody>
        </Card>

        <Card>
          <Tabs
            items={[
              { key: "flow", label: "Flow" },
              { key: "eventLogs", label: "Event Logs" },
              { key: "memory", label: "Memory" },
              { key: "episodic", label: "Episodic" },
              { key: "context", label: "Context" },
              { key: "paths", label: "Paths" }
            ]}
            activeKey={tab}
            onChange={(k) => setTab(k as any)}
          />

          {tab === "flow" ? (
            <CardBody className="space-y-3">
              {!workflowId ? (
                <div className="space-y-3">
                  <div className="text-sm text-slate-300/70">Load a session log or select a workflow to view its timeline.</div>
                  <button
                    onClick={loadSessionFlow}
                    className="rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-xs text-slate-200 hover:bg-white/10"
                    disabled={!sessionId}
                  >
                    load session log
                  </button>
                </div>
              ) : (
                <>
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div>
                      <div className="text-xs text-slate-300/70">view</div>
                      <div className="mt-1 flex flex-wrap items-center gap-2">
                        <button
                          type="button"
                          onClick={loadSessionFlow}
                          className={[
                            "rounded-xl border px-3 py-1.5 text-xs",
                            flowView === "session"
                              ? "border-sky-400/40 bg-sky-400/15 text-slate-100"
                              : "border-white/10 bg-white/5 text-slate-200 hover:bg-white/10"
                          ].join(" ")}
                        >
                          session
                        </button>
                        <button
                          type="button"
                          onClick={() => loadWorkflow(workflowId)}
                          className={[
                            "rounded-xl border px-3 py-1.5 text-xs",
                            flowView === "workflow"
                              ? "border-sky-400/40 bg-sky-400/15 text-slate-100"
                              : "border-white/10 bg-white/5 text-slate-200 hover:bg-white/10"
                          ].join(" ")}
                        >
                          workflow
                        </button>
                        {flowView === "workflow" ? (
                          <span className="text-xs text-slate-300/70">
                            workflowId: <span className="font-semibold text-slate-100">{workflowId}</span>
                          </span>
                        ) : null}
                      </div>
                    </div>
                    <div className="text-xs text-slate-300/70">events: {events.length}</div>
                  </div>

                  <div className="space-y-2">
                    {events.map((e, idx) => (
                      <details
                        key={idx}
                        className="group rounded-2xl border border-white/10 bg-white/5 open:bg-white/7"
                      >
                        <summary className="flex cursor-pointer list-none items-start justify-between gap-3 px-3 py-3">
                          <div className="min-w-0">
                            <div className="flex flex-wrap items-center gap-2">
                              <Badge variant={typeVariant(e.type)}>{e.type}</Badge>
                              <span className="text-xs text-slate-300/70">{fmtTime(e.timestampMs)}</span>
                            </div>
                            <div className="mt-1 truncate text-sm">{e.message || ""}</div>
                          </div>
                          <span className="text-xs text-slate-300/70 group-open:hidden">details</span>
                          <span className="text-xs text-slate-300/70 hidden group-open:inline">collapse</span>
                        </summary>
                        <div className="border-t border-white/10 px-3 py-3 text-xs text-slate-200/90">
                          <FormattedJsonViewer data={e} />
                        </div>
                      </details>
                    ))}
                  </div>
                </>
              )}
            </CardBody>
          ) : null}

          {tab === "eventLogs" ? (
            <CardBody className="space-y-3">
              {!sessionId ? (
                <div className="text-sm text-slate-300/70">Select a session to view its event log.</div>
              ) : (
                <>
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="text-sm font-semibold">Session Event Log</div>
                    <button
                      onClick={() => loadSessionEventLog(sessionId)}
                      className="rounded-xl border border-white/10 bg-white/5 px-3 py-1.5 text-xs text-slate-200 hover:bg-white/10"
                    >
                      refresh
                    </button>
                  </div>

                  <div className="flex flex-wrap items-center gap-2 text-xs text-slate-300/70">
                    <Badge>session: {sessionId}</Badge>
                    <Badge>events: {eventLogDisplayEvents.length}</Badge>
                    {eventLogWorkflowFilter ? <Badge>workflow: {eventLogWorkflowFilter}</Badge> : null}
                  </div>

                  <div className="grid grid-cols-1 gap-3 lg:grid-cols-[300px_1fr]">
                    <div className="space-y-2">
                      <div className="flex items-center justify-between">
                        <div className="text-xs text-slate-300/70">workflows</div>
                        <button
                          type="button"
                          onClick={() => {
                            setEventLogWorkflowFilter("");
                            setEventLogOpenIndex(-1);
                          }}
                          className="rounded-xl border border-white/10 bg-white/5 px-3 py-1.5 text-xs text-slate-200 hover:bg-white/10"
                        >
                          all
                        </button>
                      </div>

                      <div className="max-h-[56vh] overflow-auto rounded-2xl border border-white/10 bg-white/5">
                        <button
                          type="button"
                          onClick={() => setEventLogWorkflowFilter("")}
                          className={[
                            "flex w-full items-center justify-between gap-3 border-b border-white/5 px-3 py-2 text-left hover:bg-white/5",
                            eventLogWorkflowFilter === "" ? "bg-sky-400/10" : ""
                          ].join(" ")}
                        >
                          <div className="min-w-0">
                            <div className="truncate text-sm font-semibold">All workflows</div>
                            <div className="mt-0.5 text-xs text-slate-300/70">{eventLogEvents.length} events</div>
                          </div>
                          <Badge>all</Badge>
                        </button>

                        {eventLogWorkflowOptions.length === 0 ? (
                          <div className="px-3 py-3 text-xs text-slate-300/70">No workflows found for this session.</div>
                        ) : (
                          eventLogWorkflowOptions.map((wf) => (
                            <button
                              key={wf}
                              type="button"
                              onClick={() => {
                                setEventLogWorkflowFilter(wf);
                                setEventLogScrollTop(0);
                                setEventLogOpenIndex(-1);
                                requestAnimationFrame(() => {
                                  if (!eventLogListRef.current) return;
                                  eventLogListRef.current.scrollTop = 0;
                                });
                              }}
                              className={[
                                "flex w-full items-center justify-between gap-3 border-b border-white/5 px-3 py-2 text-left hover:bg-white/5",
                                eventLogWorkflowFilter === wf ? "bg-sky-400/10" : ""
                              ].join(" ")}
                            >
                              <div className="min-w-0">
                                <div className="truncate text-xs font-semibold">{wf}</div>
                              </div>
                              <Badge>workflow</Badge>
                            </button>
                          ))
                        )}
                      </div>
                    </div>

                    <div className="space-y-2">
                      <div className="flex flex-wrap items-center gap-2 rounded-2xl border border-white/10 bg-white/5 px-3 py-2">
                        <div className="text-xs text-slate-300/70">window</div>
                        <select
                          value={String(eventLogWindowSize)}
                          onChange={(e) => setEventLogWindowSize(Number(e.target.value))}
                          className="rounded-xl border border-white/10 bg-white/5 px-3 py-1.5 text-xs"
                        >
                          {[50, 100, 200, 500, 1000, 2000].map((n) => (
                            <option key={n} value={String(n)}>
                              {n}
                            </option>
                          ))}
                        </select>

                        <div className="flex-1" />
                    <button
                      type="button"
                      onClick={() => {
                        setEventLogOpenIndex(-1);
                        requestAnimationFrame(() => {
                          if (!eventLogListRef.current) return;
                          eventLogListRef.current.scrollTop = 0;
                        });
                      }}
                      className="rounded-xl border border-white/10 bg-white/5 px-3 py-1.5 text-xs text-slate-200 hover:bg-white/10"
                      disabled={!eventLogDisplayEvents.length}
                    >
                      latest
                    </button>
                  </div>

                      {eventLogDisplayEvents.length === 0 ? (
                        <div className="rounded-2xl border border-white/10 bg-white/5 px-3 py-4 text-sm text-slate-300/70">
                          No events for current selection.
                        </div>
                      ) : (
                        (() => {
                          const rowH = 56;
                          const detailH = 260;
                          const total = eventLogDisplayEvents.length;
                          const safeWindow = Math.max(1, Math.min(eventLogWindowSize, total || eventLogWindowSize));
                          const hasOpen = eventLogOpenIndex >= 0 && eventLogOpenIndex < total;

                          const indexFromScrollTop = (scrollTop: number): number => {
                            if (!total) return 0;
                            if (!hasOpen) return Math.max(0, Math.min(total - 1, Math.floor(scrollTop / rowH)));
                            const openTop = eventLogOpenIndex * rowH;
                            if (scrollTop < openTop) return Math.max(0, Math.min(total - 1, Math.floor(scrollTop / rowH)));
                            if (scrollTop < openTop + rowH + detailH) return eventLogOpenIndex;
                            return Math.max(0, Math.min(total - 1, Math.floor((scrollTop - detailH) / rowH)));
                          };

                          const topForIndex = (idx: number): number => {
                            if (!hasOpen) return idx * rowH;
                            return idx * rowH + (idx > eventLogOpenIndex ? detailH : 0);
                          };

                          const heightForIndex = (idx: number): number =>
                            rowH + (hasOpen && idx === eventLogOpenIndex ? detailH : 0);

                          const startIndex = indexFromScrollTop(eventLogScrollTop);
                          const endIndex = Math.min(total, startIndex + safeWindow);
                          const overscan = 10;
                          const renderStart = Math.max(0, startIndex - overscan);
                          const renderEnd = Math.min(total, endIndex + overscan);
                          const totalHeight = total * rowH + (hasOpen ? detailH : 0);

                          return (
                            <div>
                              <div
                                ref={eventLogListRef}
                                onScroll={(e) => setEventLogScrollTop((e.target as HTMLDivElement).scrollTop)}
                                className="h-[56vh] overflow-auto rounded-2xl border border-white/10 bg-white/5"
                              >
                                <div style={{ height: totalHeight, position: "relative" }}>
                                  {eventLogDisplayEvents.slice(renderStart, renderEnd).map((evt, localIdx) => {
                                    const idx = renderStart + localIdx;
                                    const top = topForIndex(idx);
                                    const height = heightForIndex(idx);
                                    const markers = eventMarkers(evt);
                                    const isOpen = hasOpen && idx === eventLogOpenIndex;
                                    return (
                                      <div
                                        key={`${evt.timestampMs}-${idx}`}
                                        style={{ position: "absolute", top, left: 0, right: 0, height }}
                                        className={["border-b border-white/5", isOpen ? "bg-sky-400/7" : ""].join(" ")}
                                      >
                                        <button
                                          type="button"
                                          onClick={() => setEventLogOpenIndex((cur) => (cur === idx ? -1 : idx))}
                                          className={[
                                            "flex w-full items-center justify-between gap-3 overflow-hidden px-3 py-2 text-left hover:bg-white/5",
                                            isOpen ? "bg-sky-400/10" : ""
                                          ].join(" ")}
                                          style={{ height: rowH }}
                                        >
                                          <div className="min-w-0 flex-1 overflow-hidden">
                                            <div className="flex items-center gap-2 overflow-hidden whitespace-nowrap">
                                              <Badge variant={typeVariant(evt.type)}>{evt.type}</Badge>
                                              {markers.slice(0, 3).map((m) => (
                                                <Badge key={m}>{m}</Badge>
                                              ))}
                                              <span className="text-xs text-slate-300/70 shrink-0 whitespace-nowrap">
                                                {fmtTime(evt.timestampMs)}
                                              </span>
                                            </div>
                                            <div className="mt-1 truncate text-sm whitespace-nowrap">{eventSummary(evt) || ""}</div>
                                          </div>
                                          <span className="text-xs text-slate-300/70">
                                            #{idx + 1} {isOpen ? "▲" : "▼"}
                                          </span>
                                        </button>

                                        {isOpen ? (
                                          <div className="px-3 pb-3">
                                            <div className="flex items-center justify-between mb-2">
                                              <span className="text-xs text-slate-300/70">Event Details</span>
                                              <button
                                                type="button"
                                                onClick={() => {
                                                  const json = JSON.stringify(evt, null, 2);
                                                  navigator.clipboard.writeText(json);
                                                }}
                                                className="text-xs text-sky-300 hover:text-sky-200 flex items-center gap-1"
                                              >
                                                📋 Copy JSON
                                              </button>
                                            </div>
                                            <div
                                              className="max-h-[240px] overflow-auto rounded-xl border border-white/10 bg-black/20 px-3 py-3 text-xs text-slate-200/90 whitespace-pre-wrap break-words"
                                              style={{ height: detailH - 16 }}
                                            >
                                              <FormattedJsonViewer data={evt} />
                                            </div>
                                          </div>
                                        ) : null}
                                      </div>
                                    );
                                  })}
                                </div>
                              </div>
                              <div className="mt-2 text-xs text-slate-300/70">
                                showing index {total ? `${startIndex + 1}–${endIndex}` : "0"} of {total}
                              </div>
                            </div>
                          );
                        })()
                      )}
                    </div>
                  </div>
                </>
              )}
            </CardBody>
          ) : null}

          {tab === "memory" ? (
            <CardBody className="space-y-3">
              {!sessionId ? (
                <div className="text-sm text-slate-300/70">Select a session to view memory.</div>
              ) : !memory ? (
                <div className="text-sm text-slate-300/70">No SessionMemory for this session.</div>
              ) : (
                <>
                  <div className="grid grid-cols-1 gap-3 lg:grid-cols-3">
                    <div className="rounded-2xl border border-white/10 bg-white/5 p-3">
                      <div className="text-xs text-slate-300/70">messages (full)</div>
                      <div className="mt-1 text-lg font-semibold">{(memory.messages || []).length}</div>
                    </div>
                    <div className="rounded-2xl border border-white/10 bg-white/5 p-3">
                      <div className="text-xs text-slate-300/70">initialMessages</div>
                      <div className="mt-1 text-lg font-semibold">{(memory.initialMessages || []).length}</div>
                    </div>
                    <div className="rounded-2xl border border-white/10 bg-white/5 p-3">
                      <div className="text-xs text-slate-300/70">recentMessages</div>
                      <div className="mt-1 text-lg font-semibold">{(memory.recentMessages || []).length}</div>
                    </div>
                  </div>

                  <details className="rounded-2xl border border-white/10 bg-white/5" open>
                    <summary className="cursor-pointer list-none px-3 py-3 text-sm font-semibold">
                      Middle Summary
                    </summary>
                    <pre className="border-t border-white/10 px-3 py-3 text-xs text-slate-200/90 whitespace-pre-wrap break-words">
                      {pretty(memory.middleSummary || {})}
                    </pre>
                  </details>

                  <details className="rounded-2xl border border-white/10 bg-white/5">
                    <summary className="cursor-pointer list-none px-3 py-3 text-sm font-semibold">
                      initialMessages + recentMessages
                    </summary>
                    <pre className="border-t border-white/10 px-3 py-3 text-xs text-slate-200/90 whitespace-pre-wrap break-words">
                      {pretty({ initialMessages: memory.initialMessages || [], recentMessages: memory.recentMessages || [] })}
                    </pre>
                  </details>

                  <details className="rounded-2xl border border-white/10 bg-white/5">
                    <summary className="cursor-pointer list-none px-3 py-3 text-sm font-semibold">messages (full)</summary>
                    <pre className="border-t border-white/10 px-3 py-3 text-xs text-slate-200/90 whitespace-pre-wrap break-words">
                      {pretty(memory.messages || [])}
                    </pre>
                  </details>
                </>
              )}
            </CardBody>
          ) : null}

          {tab === "episodic" ? (
            <CardBody className="space-y-3">
              {!sessionId ? (
                <div className="text-sm text-slate-300/70">Select a session to view episodic memory.</div>
              ) : (
                <>
                  <div className="flex flex-wrap items-center gap-2">
                    <input
                      value={epiQuery}
                      onChange={(e) => setEpiQuery(e.target.value)}
                      placeholder="query..."
                      className="min-w-[220px] flex-1 rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-sm"
                    />
                    <button
                      onClick={loadEpisodic}
                      className="rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-xs text-slate-200 hover:bg-white/10"
                    >
                      search
                    </button>
                    <Badge>{episodic.length} items</Badge>
                  </div>

                  <div className="space-y-2">
                    {episodic.map((e) => (
                      <details key={e.id} className="rounded-2xl border border-white/10 bg-white/5">
                        <summary className="flex cursor-pointer list-none items-start justify-between gap-3 px-3 py-3">
                          <div className="min-w-0">
                            <div className="flex flex-wrap items-center gap-2">
                              <Badge>{e.eventType}</Badge>
                              {e.stepId ? <Badge>step={e.stepId}</Badge> : null}
                              <span className="text-xs text-slate-300/70">{fmtTime(e.createdAt)}</span>
                            </div>
                            <div className="mt-1 truncate text-sm">{e.text}</div>
                          </div>
                          <span className="text-xs text-slate-300/70">details</span>
                        </summary>
                        <pre className="border-t border-white/10 px-3 py-3 text-xs text-slate-200/90 whitespace-pre-wrap break-words">
                          {pretty(e)}
                        </pre>
                      </details>
                    ))}
                  </div>
                </>
              )}
            </CardBody>
          ) : null}

          {tab === "context" ? (
            <CardBody className="space-y-3">
              {!sessionId ? (
                <div className="text-sm text-slate-300/70">Select a session to view memory context.</div>
              ) : (
                <>
                  <div className="flex flex-wrap items-center gap-2">
                    <input
                      value={ctxQuery}
                      onChange={(e) => setCtxQuery(e.target.value)}
                      placeholder="query hint (optional)..."
                      className="min-w-[220px] flex-1 rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-sm"
                    />
                    <button
                      onClick={loadContext}
                      className="rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-xs text-slate-200 hover:bg-white/10"
                    >
                      load
                    </button>
                  </div>
                  <pre className="rounded-2xl border border-white/10 bg-white/5 px-3 py-3 text-xs text-slate-200/90 whitespace-pre-wrap break-words">
                    {pretty(context || {})}
                  </pre>
                </>
              )}
            </CardBody>
          ) : null}

          {tab === "paths" ? (
            <CardBody>
              {!sessionId ? (
                <div className="text-sm text-slate-300/70">Select a session to view file paths.</div>
              ) : (
                <pre className="rounded-2xl border border-white/10 bg-white/5 px-3 py-3 text-xs text-slate-200/90 whitespace-pre-wrap break-words">
                  {pretty(paths || {})}
                </pre>
              )}
            </CardBody>
          ) : null}
        </Card>
      </div>
    </div>
  );
}
