import { clsx } from "../lib/format";

export type TabItem = { key: string; label: string };

export function Tabs(props: { items: TabItem[]; activeKey: string; onChange: (key: string) => void }) {
  return (
    <div className="flex flex-wrap gap-2 border-b border-white/10 px-4 py-3">
      {props.items.map((t) => (
        <button
          key={t.key}
          onClick={() => props.onChange(t.key)}
          className={clsx(
            "rounded-full border px-3 py-1 text-xs transition",
            t.key === props.activeKey
              ? "border-sky-400/40 bg-sky-400/10 text-slate-100"
              : "border-white/10 bg-white/5 text-slate-300 hover:bg-white/10"
          )}
        >
          {t.label}
        </button>
      ))}
    </div>
  );
}

