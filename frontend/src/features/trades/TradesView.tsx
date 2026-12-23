import { ArrowLeftRight, RefreshCw } from "lucide-react";
import { useMemo, useState } from "react";
import { PlayerAvatar } from "../../components/ui/avatar";
import { Button } from "../../components/ui/button";
import { Card } from "../../components/ui/card";
import { Input, SearchInput } from "../../components/ui/input";
import { Empty, PageTitle, Segment, Tag, type Tone } from "../../components/ui/parts";
import { cn } from "../../lib/utils";
import type { TradeItem, TradeLogItem } from "../../types";
import { formatDate } from "../members/formatters";
import { durabilityText, enchantmentName, itemName, useItemNames } from "./itemNames";

const KIND = { all: "전체", direct: "직접", market: "자유시장" } as const;
const RESULT = { all: "전체", pending: "대기", done: "체결", failed: "결렬" } as const;
const RESULT_TONE: Record<TradeLogItem["result"], Tone> = { pending: "warn", done: "ok", failed: "bad" };
const PAGE = 30;
const NO_FILTER = { kind: "all" as keyof typeof KIND, result: "all" as keyof typeof RESULT, query: "", from: "", to: "" };

type Names = Record<string, string>;

export function TradesView({ items, onRefresh }: { items: TradeLogItem[] | null; onRefresh: () => Promise<void> }) {
  const names = useItemNames();
  const [filter, setFilter] = useState(NO_FILTER);
  const [count, setCount] = useState(PAGE);
  const [refreshing, setRefreshing] = useState(false);

  function change(next: Partial<typeof NO_FILTER>) {
    setFilter((current) => ({ ...current, ...next }));
    setCount(PAGE);
  }

  const filtered = useMemo(() => {
    const text = filter.query.trim().toLowerCase();
    const from = filter.from ? new Date(`${filter.from}T00:00:00`).getTime() : -Infinity;
    const to = filter.to ? new Date(`${filter.to}T23:59:59.999`).getTime() : Infinity;
    return (items ?? []).filter(
      (trade) =>
        (filter.kind === "all" || trade.kind === filter.kind) &&
        (filter.result === "all" || trade.result === filter.result) &&
        trade.at >= from &&
        trade.at <= to &&
        [trade.a.name, trade.b.name ?? "", ...[...trade.a.items, ...trade.b.items].map((item) => itemName(item, names))]
          .join(" ")
          .toLowerCase()
          .includes(text)
    );
  }, [items, names, filter]);
  const shown = filtered.slice(0, count);

  return (
    <div>
      <PageTitle
        note="직접 거래와 자유시장 · 최근 500건"
        right={
          <>
            <span className="self-center text-xs text-muted-foreground">1분마다 새로 불러옴</span>
            <Button
              variant="outline"
              size="sm"
              disabled={refreshing}
              onClick={() => {
                setRefreshing(true);
                void onRefresh().finally(() => setRefreshing(false));
              }}
            >
              <RefreshCw className={cn("h-4 w-4", refreshing && "animate-spin")} />
              새로고침
            </Button>
          </>
        }
      >
        거래
      </PageTitle>
      <div className="mb-3 flex flex-wrap items-center gap-2">
        <SearchInput value={filter.query} onChange={(query) => change({ query })} placeholder="이름·물건 검색" inputClassName="bg-card" />
        <Segment label="거래 방식" options={KIND} value={filter.kind} onChange={(kind) => change({ kind })} />
        <Segment label="거래 결과" options={RESULT} value={filter.result} onChange={(result) => change({ result })} />
        <div className="flex w-full items-center gap-1 text-sm text-muted-foreground sm:w-auto">
          <Input
            type="date"
            aria-label="시작 날짜"
            value={filter.from}
            onChange={(event) => change({ from: event.target.value })}
            className="flex-1 bg-card px-2 sm:w-36 sm:flex-none"
          />
          ~
          <Input
            type="date"
            aria-label="끝 날짜"
            value={filter.to}
            onChange={(event) => change({ to: event.target.value })}
            className="flex-1 bg-card px-2 sm:w-36 sm:flex-none"
          />
        </div>
      </div>
      {items === null ? (
        <Card>
          <Empty>불러오는 중…</Empty>
        </Card>
      ) : shown.length === 0 ? (
        <Card>
          <Empty>{items.length === 0 ? "아직 거래 기록이 없습니다." : "조건에 맞는 거래가 없습니다."}</Empty>
          {items.length === 0 ? null : (
            <div className="-mt-6 pb-8 text-center">
              <Button variant="outline" size="sm" onClick={() => change(NO_FILTER)}>
                조건 지우기
              </Button>
            </div>
          )}
        </Card>
      ) : (
        <>
          <TradeTable trades={shown} names={names} />
          <div className="grid gap-3 md:hidden">
            {shown.map((trade) => (
              <TradeCard key={trade.id} trade={trade} names={names} />
            ))}
          </div>
          {filtered.length > shown.length ? (
            <div className="mt-3 text-center">
              <Button variant="outline" onClick={() => setCount(count + PAGE)}>
                더 보기 ({filtered.length - shown.length}개 남음)
              </Button>
            </div>
          ) : null}
        </>
      )}
    </div>
  );
}

function TradeTable({ trades, names }: { trades: TradeLogItem[]; names: Names }) {
  return (
    <Card className="hidden md:block">
      <table className="w-full text-sm">
        <thead className="text-left text-xs text-muted-foreground">
          <tr className="border-b border-border [&>th]:py-2.5 [&>th]:font-semibold">
            <th className="pl-4 pr-3">시간</th>
            <th className="px-3">먼저 건 사람과 준 물건</th>
            <th />
            <th className="px-3">상대와 준 물건</th>
            <th className="pl-3 pr-4">결과</th>
          </tr>
        </thead>
        <tbody>
          {trades.map((trade) => (
            <tr key={trade.id} className="border-b border-border align-top last:border-b-0">
              <td className="whitespace-nowrap py-3 pl-4 pr-3 text-muted-foreground">
                <span className="mb-1 block">{formatDate(trade.at)}</span>
                <Tag>{KIND[trade.kind]}</Tag>
              </td>
              <td className="w-[33%] px-3 py-3">
                <Side person={trade.a} names={names} />
              </td>
              <td className="w-6 py-3 text-muted-foreground">
                <ArrowLeftRight className="mt-0.5 h-4 w-4" />
              </td>
              <td className="w-[33%] px-3 py-3">
                <Side person={trade.b} names={names} />
              </td>
              <td className="py-3 pl-3 pr-4">
                <Tag tone={RESULT_TONE[trade.result]}>{RESULT[trade.result]}</Tag>
                {[trade.reason, trade.location].filter(Boolean).map((text) => (
                  <span key={text} className="mt-1 block whitespace-nowrap text-xs text-muted-foreground">
                    {text}
                  </span>
                ))}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </Card>
  );
}

function TradeCard({ trade, names }: { trade: TradeLogItem; names: Names }) {
  const notes = [trade.reason, trade.location].filter(Boolean);
  return (
    <Card className="p-3">
      <div className="mb-2 flex items-center gap-2 text-xs text-muted-foreground">
        <span>{formatDate(trade.at)}</span>
        <Tag>{KIND[trade.kind]}</Tag>
        <span className="ml-auto">
          <Tag tone={RESULT_TONE[trade.result]}>{RESULT[trade.result]}</Tag>
        </span>
      </div>
      <div className="grid grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)] items-start gap-2">
        <Side person={trade.a} names={names} />
        <ArrowLeftRight className="mt-0.5 h-4 w-4 text-muted-foreground" />
        <Side person={trade.b} names={names} />
      </div>
      {notes.length > 0 ? <p className="mt-2 border-t border-border pt-2 text-xs text-muted-foreground">{notes.join(" · ")}</p> : null}
    </Card>
  );
}

/** One side of a trade. A market offer that nobody took yet has no person, only what the seller wants. */
function Side({ person, names }: { person: { uuid: string | null; name: string | null; items: TradeItem[] }; names: Names }) {
  return (
    <div className="min-w-0">
      <p className="mb-1 flex items-center gap-1.5 text-sm">
        {person.uuid && person.name ? (
          <>
            <PlayerAvatar uuid={person.uuid} label={person.name} size={20} />
            <b className="truncate">{person.name}</b>
          </>
        ) : (
          <span className="text-muted-foreground">원하는 물건</span>
        )}
      </p>
      {person.items.length === 0 ? (
        <span className="text-xs text-muted-foreground">물건 없음</span>
      ) : (
        <span className="flex flex-wrap gap-1">
          {person.items.map((item, index) => (
            <Item key={index} item={item} names={names} />
          ))}
        </span>
      )}
    </div>
  );
}

function Item({ item, names }: { item: TradeItem; names: Names }) {
  const name = itemName(item, names);
  const durability = durabilityText(item);
  const enchantments = item.enchs?.map((text) => enchantmentName(text, names)).join(", ") ?? (item.ench ? "마법 부여" : "");
  return (
    <span className="inline-flex max-w-full items-center gap-1.5 rounded-md border border-border bg-background py-0.5 pl-1 pr-2 text-xs">
      {item.icon ? (
        // Animated textures are vertical strips: only the top frame shows.
        <span
          aria-hidden
          className="inline-block h-5 w-5 shrink-0"
          style={{ backgroundImage: `url(${item.icon})`, backgroundSize: "100% auto", backgroundRepeat: "no-repeat", imageRendering: "pixelated" }}
        />
      ) : (
        <span aria-hidden className="inline-block h-5 w-5 shrink-0 rounded-sm bg-muted" />
      )}
      <span className={cn("min-w-0 truncate", enchantments && "text-primary")} title={enchantments ? `${name} (${enchantments})` : name}>
        {name}
      </span>
      <b>×{item.n}</b>
      {durability ? <span className="shrink-0 text-muted-foreground">{durability}</span> : null}
    </span>
  );
}
