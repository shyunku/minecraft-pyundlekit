import { RefreshCw } from "lucide-react";
import { useCallback, useEffect, useMemo, useState } from "react";
import { fetchTrades } from "../../api";
import { Button } from "../../components/ui/button";
import { Card } from "../../components/ui/card";
import { Input } from "../../components/ui/input";
import type { TradeItem, TradeLogItem } from "../../types";
import { PageTitle } from "../layout/AppShell";

const KIND = { all: "전체", direct: "직접", market: "자유시장" } as const;
const RESULT = { all: "전체", pending: "대기", done: "체결", failed: "결렬" } as const;
const RESULT_CLASS = {
  pending: "text-amber-500",
  done: "text-emerald-500",
  failed: "text-red-500"
} as const;

function formatTime(at: number) {
  return new Date(at).toLocaleString("ko-KR", { month: "2-digit", day: "2-digit", hour: "2-digit", minute: "2-digit" });
}

function itemLabel(item: TradeItem) {
  const base = item.name ?? item.id.replace(/^minecraft:/, "");
  return `${base} ×${item.n}${item.ench ? " (마법)" : ""}`;
}

function Items({ items }: { items: TradeItem[] }) {
  if (items.length === 0) {
    return <span className="text-muted-foreground">-</span>;
  }
  return (
    <div className="flex flex-wrap gap-1">
      {items.map((item, index) => (
        <span key={index} title={itemLabel(item)} className="relative inline-flex h-8 w-8 items-center justify-center rounded border border-border bg-muted/40">
          {item.icon ? (
            <img src={item.icon} alt={itemLabel(item)} className="h-6 w-6" style={{ imageRendering: "pixelated" }} />
          ) : (
            <span className="text-[9px] leading-tight">{item.id.replace(/^minecraft:/, "").slice(0, 6)}</span>
          )}
          {item.n > 1 ? <span className="absolute bottom-0 right-0.5 text-[10px] font-bold text-white [text-shadow:1px_1px_0_#000]">{item.n}</span> : null}
        </span>
      ))}
    </div>
  );
}

export function TradesView() {
  const [items, setItems] = useState<TradeLogItem[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [kind, setKind] = useState<keyof typeof KIND>("all");
  const [result, setResult] = useState<keyof typeof RESULT>("all");
  const [query, setQuery] = useState("");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");

  const load = useCallback(() => {
    setError(null);
    fetchTrades()
      .then((data) => setItems(data.items))
      .catch((reason: unknown) => setError(reason instanceof Error ? reason.message : String(reason)));
  }, []);

  useEffect(load, [load]);

  const filtered = useMemo(() => {
    if (!items) {
      return [];
    }
    const text = query.trim().toLowerCase();
    const fromAt = from ? new Date(`${from}T00:00:00`).getTime() : null;
    const toAt = to ? new Date(`${to}T23:59:59.999`).getTime() : null;
    return items.filter((trade) => {
      if (kind !== "all" && trade.kind !== kind) return false;
      if (result !== "all" && trade.result !== result) return false;
      if (fromAt !== null && trade.at < fromAt) return false;
      if (toAt !== null && trade.at > toAt) return false;
      if (!text) return true;
      const haystack = [trade.a.name, trade.b.name ?? "", ...trade.a.items.map(itemLabel), ...trade.b.items.map(itemLabel)]
        .join(" ")
        .toLowerCase();
      return haystack.includes(text);
    });
  }, [items, kind, result, query, from, to]);

  return (
    <div>
      <PageTitle note="직접 거래와 자유시장 제안 기록 · 최근 500건">거래</PageTitle>
      <Card className="mb-3 flex flex-wrap items-center gap-3 p-3">
        <Segment label="방식" options={KIND} value={kind} onChange={setKind} />
        <Segment label="결과" options={RESULT} value={result} onChange={setResult} />
        <Input className="w-56" value={query} onChange={(event) => setQuery(event.target.value)} placeholder="이름·물건 검색" />
        <div className="flex items-center gap-1 text-sm text-muted-foreground">
          <Input type="date" className="w-40" value={from} onChange={(event) => setFrom(event.target.value)} />
          ~
          <Input type="date" className="w-40" value={to} onChange={(event) => setTo(event.target.value)} />
        </div>
        <Button type="button" variant="outline" className="ml-auto" onClick={load}>
          <RefreshCw className="h-4 w-4" />
          새로고침
        </Button>
      </Card>
      <Card className="overflow-x-auto">
        {error ? (
          <p className="p-6 text-center text-sm text-red-500">{error}</p>
        ) : !items ? (
          <p className="p-6 text-center text-sm text-muted-foreground">불러오는 중…</p>
        ) : filtered.length === 0 ? (
          <p className="p-6 text-center text-sm text-muted-foreground">거래 기록이 없습니다.</p>
        ) : (
          <table className="w-full text-sm">
            <thead className="text-left text-xs text-muted-foreground">
              <tr className="border-b border-border">
                <th className="px-3 py-2">시간</th>
                <th className="px-3 py-2">방식</th>
                <th className="px-3 py-2">거래자</th>
                <th className="px-3 py-2">거래 물품</th>
                <th className="px-3 py-2">거래 물품</th>
                <th className="px-3 py-2">거래자</th>
                <th className="px-3 py-2">결과</th>
                <th className="px-3 py-2">위치</th>
              </tr>
            </thead>
            <tbody>
              {filtered.map((trade) => (
                <tr key={trade.id} className="border-b border-border last:border-b-0 align-top">
                  <td className="whitespace-nowrap px-3 py-2 text-muted-foreground">{formatTime(trade.at)}</td>
                  <td className="whitespace-nowrap px-3 py-2">{KIND[trade.kind]}</td>
                  <td className="whitespace-nowrap px-3 py-2 font-semibold">{trade.a.name}</td>
                  <td className="px-3 py-2"><Items items={trade.a.items} /></td>
                  <td className="px-3 py-2">
                    {trade.kind === "market" && trade.result !== "done" ? <span className="mb-1 block text-xs text-muted-foreground">원하는 물건</span> : null}
                    <Items items={trade.b.items} />
                  </td>
                  <td className="whitespace-nowrap px-3 py-2 font-semibold">{trade.b.name ?? <span className="text-muted-foreground">-</span>}</td>
                  <td className="whitespace-nowrap px-3 py-2">
                    <span className={`font-semibold ${RESULT_CLASS[trade.result]}`}>{RESULT[trade.result]}</span>
                    {trade.reason ? <span className="block text-xs text-muted-foreground">{trade.reason}</span> : null}
                  </td>
                  <td className="whitespace-nowrap px-3 py-2 text-muted-foreground">{trade.location ?? "-"}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </Card>
    </div>
  );
}

function Segment<K extends string>({
  label,
  options,
  value,
  onChange
}: {
  label: string;
  options: Record<K, string>;
  value: K;
  onChange: (value: K) => void;
}) {
  return (
    <div className="flex items-center gap-1 text-sm">
      <span className="mr-1 text-muted-foreground">{label}</span>
      {(Object.keys(options) as K[]).map((key) => (
        <Button key={key} type="button" size="sm" variant={value === key ? "default" : "outline"} onClick={() => onChange(key)}>
          {options[key]}
        </Button>
      ))}
    </div>
  );
}
