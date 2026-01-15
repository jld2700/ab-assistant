import { clsx } from "../lib/format";

export function Card(props: { className?: string; children: React.ReactNode }) {
  return (
    <div className={clsx("rounded-2xl border border-white/10 bg-white/5 shadow-2xl shadow-black/40", props.className)}>
      {props.children}
    </div>
  );
}

export function CardHeader(props: { title: string; right?: React.ReactNode; subtitle?: React.ReactNode }) {
  return (
    <div className="flex flex-wrap items-center justify-between gap-3 border-b border-white/10 px-4 py-3">
      <div className="min-w-0">
        <div className="truncate text-sm font-semibold tracking-wide">{props.title}</div>
        {props.subtitle ? <div className="mt-1 text-xs text-slate-300/70">{props.subtitle}</div> : null}
      </div>
      {props.right ? <div className="flex items-center gap-2">{props.right}</div> : null}
    </div>
  );
}

export function CardBody(props: { className?: string; children: React.ReactNode }) {
  return <div className={clsx("px-4 py-3", props.className)}>{props.children}</div>;
}

