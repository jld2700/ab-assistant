import { clsx } from "../lib/format";

export function Badge(props: { variant?: "default" | "ok" | "warn" | "err"; children: React.ReactNode }) {
  const v = props.variant || "default";
  return (
    <span
      className={clsx(
        "inline-flex items-center rounded-full border px-2 py-0.5 text-xs",
        v === "default" && "border-white/15 bg-white/5 text-slate-200",
        v === "ok" && "border-emerald-400/30 bg-emerald-400/10 text-emerald-100",
        v === "warn" && "border-amber-400/30 bg-amber-400/10 text-amber-100",
        v === "err" && "border-rose-400/30 bg-rose-400/10 text-rose-100"
      )}
    >
      {props.children}
    </span>
  );
}

