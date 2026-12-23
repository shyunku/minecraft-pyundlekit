import { Flame, Moon, Swords, type LucideIcon } from "lucide-react";
import type { ReactNode } from "react";
import { toast } from "sonner";
import { runEventAction } from "../../api";
import { Button } from "../../components/ui/button";
import { Card, CardTitle } from "../../components/ui/card";
import { useAsk, type Question } from "../../components/ui/confirm";
import { Empty, PageTitle, Tag, type Tone } from "../../components/ui/parts";
import type { EventAction, EventRecord, EventsData, EventStatus } from "../../types";
import type { PageActions } from "../data/usePageActions";
import { formatDate } from "../members/formatters";

function minutesText(seconds: number) {
  return seconds >= 60 ? `${Math.floor(seconds / 60)}분 ${seconds % 60}초` : `${seconds}초`;
}

export function EventsPage({ data, actions }: { data: EventsData | null; actions: PageActions }) {
  return (
    <div>
      <PageTitle>이벤트</PageTitle>
      <div className="grid items-start gap-3 lg:grid-cols-[1fr_1.3fr]">
        <Card className="p-4">
          <CardTitle right={data?.status ? <span className="text-xs text-muted-foreground">5초마다 확인</span> : null}>지금</CardTitle>
          {data?.status ? (
            <Now status={data.status} actions={actions} />
          ) : (
            <Empty>
              {data === null
                ? "불러오는 중…"
                : data.state === "offline"
                  ? "마크 서버가 꺼져 있거나 대답하지 않습니다."
                  : "마크 서버의 편들 플러그인이 아직 예전 버전이라 볼 수 없습니다."}
            </Empty>
          )}
        </Card>
        <Card className="p-4">
          <CardTitle>지난 기록</CardTitle>
          <div className="mt-1 text-sm">
            {data?.items.length === 0 ? <Empty>아직 기록이 없습니다.</Empty> : null}
            {data?.items.map((item) => (
              <PastEvent key={item.id} item={item} />
            ))}
          </div>
        </Card>
      </div>
    </div>
  );
}

function Now({ status, actions }: { status: EventStatus; actions: PageActions }) {
  const ask = useAsk();
  const { blood, meteor, arenas } = status;

  function askFor(action: EventAction, question: Omit<Question, "onYes">) {
    ask({
      ...question,
      onYes: () => actions.run(() => runEventAction(action), (result) => toast.success(result.message))
    });
  }

  const people = arenas.reduce((sum, arena) => sum + arena.people.length, 0);
  return (
    <div className="mt-2 grid gap-2">
      <Line
        icon={Moon}
        title="블러드문"
        tag={blood.on ? <Tag tone="bad">떠 있음</Tag> : <Tag>없음</Tag>}
        detail={
          blood.on
            ? `${minutesText(blood.left)} 남음`
            : blood.unlocked
              ? `다음 밤 확률 ${blood.chance}%${blood.night ? "" : " · 지금은 게임 안이 낮"}`
              : "누가 네더에 처음 가면 나오기 시작함"
        }
      >
        {blood.on ? (
          <Button
            variant="outline"
            size="sm"
            onClick={() =>
              askFor("blood-stop", {
                title: "블러드문을 멈출까요?",
                about: { icon: Moon },
                name: "블러드문",
                detail: "오버월드 전체",
                text: "하늘과 몬스터가 평소로 돌아갑니다.",
                yes: "멈춤"
              })
            }
          >
            멈춤
          </Button>
        ) : (
          <Button
            variant="outline"
            size="sm"
            disabled={!blood.night}
            title={blood.night ? undefined : "게임 안이 밤일 때만 시작할 수 있습니다"}
            onClick={() =>
              askFor("blood-start", {
                title: "블러드문을 시작할까요?",
                about: { icon: Moon },
                name: "블러드문",
                detail: "오버월드 전체",
                text: "지금 접속한 모두에게 바로 시작됩니다. 게임 안이 밤일 때만 시작할 수 있습니다.",
                yes: "시작"
              })
            }
          >
            시작
          </Button>
        )}
      </Line>
      <Line
        icon={Flame}
        title="운석"
        tag={
          meteor.falling ? (
            <Tag tone="warn">떨어지는 중</Tag>
          ) : (
            <Tag>{{ planned: "오늘 예정", fallen: "오늘 떨어짐", none: "오늘 없음" }[meteor.today]}</Tag>
          )
        }
        detail={meteor.cores > 0 ? `안 캔 운석 ${meteor.cores}개` : "남은 운석 없음"}
      >
        <Button
          variant="outline"
          size="sm"
          disabled={status.overworld === 0 || meteor.falling}
          title={status.overworld === 0 ? "오버월드에 사람이 있어야 합니다" : undefined}
          onClick={() =>
            askFor("meteor", {
              title: "운석을 지금 떨어뜨릴까요?",
              about: { icon: Flame },
              name: "운석",
              detail: "오버월드에 있는 접속자 근처",
              text: "하늘에 운석이 보이고 구덩이가 생깁니다. 되돌릴 수 없습니다.",
              yes: "떨어뜨리기"
            })
          }
        >
          떨어뜨리기
        </Button>
      </Line>
      <Line
        icon={Swords}
        title="보스 아레나"
        tag={arenas.length > 0 ? <Tag tone="ok">{arenas.length}개</Tag> : <Tag>없음</Tag>}
        detail={
          arenas.length === 0
            ? "열린 곳이 없음"
            : arenas.map((arena, index) => (
                <span key={index} className="block">
                  {arena.boss} · {arena.people.join(", ")} ·{" "}
                  {arena.state === "opening" ? "준비 중" : arena.state === "done" ? "끝남" : `${arena.left ?? "-"} 남음`}
                </span>
              ))
        }
      >
        {arenas.length > 0 ? (
          <Button
            variant="outline"
            size="sm"
            onClick={() =>
              askFor("arenas-close", {
                title: "열린 아레나를 모두 닫을까요?",
                about: { icon: Swords },
                name: `아레나 ${arenas.length}개`,
                detail: `${[...new Set(arenas.map((arena) => arena.boss))].join(", ")} · 안에 ${people}명`,
                text: "싸움이 바로 끝나고 안에 있던 사람은 밖으로 나옵니다. 인장은 돌려줍니다.",
                yes: "모두 닫기",
                danger: true
              })
            }
          >
            모두 닫기
          </Button>
        ) : null}
      </Line>
    </div>
  );
}

function Line({ icon: Icon, title, tag, detail, children }: { icon: LucideIcon; title: string; tag: ReactNode; detail: ReactNode; children?: ReactNode }) {
  return (
    <div className="flex min-w-0 items-center gap-3 rounded-lg border border-border p-3">
      <span className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-muted text-muted-foreground">
        <Icon className="h-5 w-5" />
      </span>
      <div className="min-w-0 flex-1">
        <p className="flex flex-wrap items-center gap-1.5 text-sm font-bold">
          {title}
          {tag}
        </p>
        <p className="text-xs text-muted-foreground">{detail}</p>
      </div>
      {children}
    </div>
  );
}

/** What the right end of a record says. */
function outcome(item: EventRecord): [string, Tone] {
  const [first, ...others] = item.people;
  const who = first ? `${first}${others.length > 0 ? ` 외 ${others.length}명` : ""} · ` : "";
  switch (item.result) {
    case "killed":
      return [`${who}${minutesText(Math.round(((item.endedAt ?? item.startedAt) - item.startedAt) / 1000))}`, "ok"];
    case "failed":
      return [`${who}실패`, "bad"];
    case "closed":
      return [`${who}중간에 닫힘`, "mute"];
    case "dawn":
      return ["아침까지 감", "mute"];
    case "stopped":
      return ["중간에 멈춤", "mute"];
    case "mined":
      return ["다 캠", "mute"];
    default:
      return item.kind === "blood" ? ["지금 떠 있음", "bad"] : ["아직 안 캠", "warn"];
  }
}

function PastEvent({ item }: { item: EventRecord }) {
  const [text, tone] = outcome(item);
  return (
    <div className="flex flex-wrap items-center gap-x-3 gap-y-1 border-b border-border py-2.5 last:border-b-0">
      <span className="text-xs text-muted-foreground">{formatDate(item.startedAt)}</span>
      <b className="whitespace-nowrap">{item.kind === "boss" ? `보스 · ${item.name}` : item.name}</b>
      <span className="ml-auto" title={item.people.join(", ") || undefined}>
        <Tag tone={tone}>{text}</Tag>
      </span>
    </div>
  );
}
