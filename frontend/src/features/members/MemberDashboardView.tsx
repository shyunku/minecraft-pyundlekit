import {
  Activity,
  BadgeCheck,
  CircleAlert,
  Copy,
  Plus,
  Search,
  Trash2,
  UserRoundCheck
} from "lucide-react";
import { animate, motion, useMotionValue } from "framer-motion";
import { useEffect, useRef, useState } from "react";
import { Button } from "../../components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "../../components/ui/card";
import {
  Dialog,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  DialogTrigger
} from "../../components/ui/dialog";
import { Input } from "../../components/ui/input";
import { Label } from "../../components/ui/label";
import { Tabs, TabsList, TabsTrigger } from "../../components/ui/tabs";
import type { MemberRecord, MemberSummary } from "../../types";
import { formatDate, formatRelativeTime, formatScore } from "./formatters";

function RegisteredIcon() {
  return <BadgeCheck className="h-4 w-4 shrink-0 text-emerald-500" />;
}

function UnregisteredIcon() {
  return <CircleAlert className="h-4 w-4 shrink-0 text-amber-500" />;
}

function AuthCodeChip({
  value,
  onCopy
}: {
  value: string;
  onCopy: () => void;
}) {
  return (
    <button
      type="button"
      onClick={onCopy}
      className="flex h-9 items-center gap-2 rounded-xl bg-transparent font-mono font-semibold transition-opacity hover:opacity-80"
      style={{
        letterSpacing: 0,
        fontSize: "1.2rem",
        padding: 0,
        color: "#9a56ff",
        marginRight: "0.5rem"
      }}
    >
      <Copy className="h-4 w-4 shrink-0" />
      {value}
    </button>
  );
}

type MemberDashboardViewProps = {
  confirmDeleteMember: MemberRecord | null;
  dialogOpen: boolean;
  error: string | null;
  filteredMembers: MemberRecord[];
  loading: boolean;
  memberView: "all" | "registered" | "unregistered";
  newPlayerName: string;
  query: string;
  submitting: boolean;
  summary: MemberSummary | null;
  onChangeDialogOpen: (open: boolean) => void;
  onChangeMemberView: (value: "all" | "registered" | "unregistered") => void;
  onChangeNewPlayerName: (value: string) => void;
  onChangeQuery: (value: string) => void;
  onCloseDeleteConfirm: () => void;
  onConfirmDelete: () => void;
  onCreateMember: () => void;
  onDeleteUnregistered: (memberId: number) => void;
  onCopyAuthCode: (value: string) => void;
  onOpenDeleteConfirm: (member: MemberRecord) => void;
  onOpenMemberDetail: (memberId: number) => void;
};

function ScoreRankBadge({
  isOnline,
  rank
}: {
  isOnline: boolean;
  rank: number;
}) {
  return (
    <span
      className={`ml-[5px] inline-flex h-4 w-4 shrink-0 items-center justify-center rounded-[3px] text-[10px] font-semibold leading-none text-white shadow-sm ${
        isOnline ? "bg-emerald-600" : "bg-muted-foreground/60"
      }`}
    >
      {rank}
    </span>
  );
}

function LastJoinedBadge({
  backgroundClassName,
  lastJoinedAt,
  now
}: {
  backgroundClassName: string;
  lastJoinedAt: string | null;
  now: Date;
}) {
  const label = formatRelativeTime(lastJoinedAt, now);

  if (!label) {
    return null;
  }

  return (
    <span
      className={`inline-flex shrink-0 items-center rounded-[3px] px-1 py-0.5 text-[10px] font-medium leading-none text-white ${backgroundClassName}`}
    >
      {label}
    </span>
  );
}

function SwipeableMemberRow({
  member,
  now,
  onCopyAuthCode,
  onDeleteUnregistered,
  onOpenDeleteConfirm,
  onOpenMemberDetail
}: {
  member: MemberRecord;
  now: Date;
  onCopyAuthCode: (value: string) => void;
  onDeleteUnregistered: (memberId: number) => void;
  onOpenDeleteConfirm: (member: MemberRecord) => void;
  onOpenMemberDetail: (memberId: number) => void;
}) {
  const x = useMotionValue(0);
  const suppressTapRef = useRef(false);
  const nameColorClassName = member.isOnline ? "text-emerald-600" : "text-muted-foreground/60";
  const badgeBackgroundClassName = member.isRegistered
    ? member.isOnline
      ? "bg-emerald-600"
      : "bg-muted-foreground/60"
    : "bg-foreground";

  function handleDelete() {
    if (member.isRegistered) {
      onOpenDeleteConfirm(member);
      return;
    }

    onDeleteUnregistered(member.id);
  }

  return (
    <Card className="overflow-hidden border-border/80">
      <div className="relative overflow-hidden">
        <div className="pointer-events-none absolute inset-y-0 right-0 flex w-24 items-center justify-center gap-1 bg-destructive text-destructive-foreground">
          <Trash2 className="h-4 w-4" />
          <span className="text-xs font-semibold">삭제</span>
        </div>
        <motion.div
          drag="x"
          dragConstraints={{ left: -96, right: 0 }}
          dragElastic={0.05}
          dragDirectionLock
          style={{ x }}
          className={`relative z-10 flex w-full items-center justify-between gap-3 bg-card p-3 ${
            member.isRegistered ? "cursor-pointer" : ""
          }`}
          onTap={(event) => {
            const target = event.target as HTMLElement | null;
            if (suppressTapRef.current || target?.closest("button")) {
              return;
            }

            if (member.isRegistered) {
              onOpenMemberDetail(member.id);
            }
          }}
          onDragEnd={(_event, info) => {
            suppressTapRef.current = Math.abs(info.offset.x) > 8;
            window.setTimeout(() => {
              suppressTapRef.current = false;
            }, 0);

            if (info.offset.x <= -72) {
              handleDelete();
            }

            void animate(x, 0, {
              type: "spring",
              stiffness: 420,
              damping: 34
            });
          }}
        >
          <div className="min-w-0 flex-1">
            {member.isRegistered ? (
              <div className="flex min-w-0 items-center gap-2">
                {member.score > 0 && member.scoreRank !== null ? (
                  <ScoreRankBadge isOnline={member.isOnline} rank={member.scoreRank} />
                ) : null}
                <p
                  className={`truncate text-left text-sm font-semibold ${nameColorClassName}`}
                >
                  {member.playerName}
                </p>
                <RegisteredIcon />
                {!member.isOnline ? (
                  <LastJoinedBadge
                    backgroundClassName={badgeBackgroundClassName}
                    lastJoinedAt={member.lastJoinedAt}
                    now={now}
                  />
                ) : null}
              </div>
            ) : (
              <div className="space-y-1">
                <div className="flex items-center gap-2">
                  <p className="ml-[5px] truncate text-sm font-semibold text-foreground">
                    {member.playerName}
                  </p>
                  <UnregisteredIcon />
                  {!member.isOnline ? (
                    <LastJoinedBadge
                      backgroundClassName={badgeBackgroundClassName}
                      lastJoinedAt={member.lastJoinedAt}
                      now={now}
                    />
                  ) : null}
                </div>
              </div>
            )}
          </div>

          <div className="flex shrink-0 items-center gap-3">
            {member.isRegistered ? (
              <span
                className={`text-sm font-bold ${
                  member.isOnline ? "text-emerald-600" : "text-muted-foreground/60"
                }`}
              >
                {formatScore(member.score)}
              </span>
            ) : null}

            {!member.isRegistered && member.authCode ? (
              <AuthCodeChip
                value={member.authCode}
                onCopy={() => onCopyAuthCode(member.authCode!)}
              />
            ) : null}
          </div>
        </motion.div>
      </div>
    </Card>
  );
}

export function MemberDashboardView({
  confirmDeleteMember,
  dialogOpen,
  error,
  filteredMembers,
  loading,
  memberView,
  newPlayerName,
  query,
  submitting,
  summary,
  onChangeDialogOpen,
  onChangeMemberView,
  onChangeNewPlayerName,
  onChangeQuery,
  onCloseDeleteConfirm,
  onConfirmDelete,
  onCreateMember,
  onDeleteUnregistered,
  onCopyAuthCode,
  onOpenDeleteConfirm,
  onOpenMemberDetail
}: MemberDashboardViewProps) {
  const [now, setNow] = useState(() => new Date());
  const metrics = [
    {
      label: "현재 온라인",
      leftValue: summary?.onlineMembers ?? 0,
      rightValue: summary?.totalOnlineMembers ?? 0,
      icon: Activity,
      iconClassName: "bg-emerald-500/10 text-emerald-600",
      accentClassName:
        (summary?.onlineMembers ?? 0) > 0 ? "text-emerald-600" : "text-muted-foreground"
    },
    {
      label: "전체 멤버",
      leftValue: summary?.registeredMembers ?? 0,
      rightValue: summary?.totalMembers ?? 0,
      icon: UserRoundCheck,
      iconClassName: "bg-sky-500/10 text-sky-600",
      accentClassName:
        (summary?.registeredMembers ?? 0) > 0 ? "text-sky-600" : "text-muted-foreground"
    }
  ];

  useEffect(() => {
    const intervalId = window.setInterval(() => {
      setNow(new Date());
    }, 1000);

    return () => {
      window.clearInterval(intervalId);
    };
  }, []);

  return (
    <div className="space-y-4">
      <Dialog open={confirmDeleteMember !== null} onOpenChange={(open) => !open && onCloseDeleteConfirm()}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>등록 해제 확인</DialogTitle>
          </DialogHeader>
          <p className="text-sm text-muted-foreground">
            {confirmDeleteMember
              ? `${confirmDeleteMember.playerName} 멤버를 삭제하고, 접속 중이면 즉시 내보냅니다.`
              : "선택한 멤버를 삭제합니다."}
          </p>
          <DialogFooter>
            <Button variant="outline" type="button" onClick={onCloseDeleteConfirm}>
              취소
            </Button>
            <Button variant="destructive" type="button" onClick={onConfirmDelete}>
              확인
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <section className="grid grid-cols-2 gap-3">
        {metrics.map((metric) => (
          <Card key={metric.label} className="overflow-hidden">
            <CardContent className="flex items-center justify-between p-5">
              <div className="space-y-1">
                <p className="text-sm text-muted-foreground">{metric.label}</p>
                <p className="text-2xl font-semibold tracking-tight">
                  <span className={metric.accentClassName}>{metric.leftValue}</span>
                  <span className="mx-1 text-muted-foreground">/</span>
                  <span>{metric.rightValue}</span>
                </p>
              </div>
              <div className={`rounded-2xl p-3 ${metric.iconClassName}`}>
                <metric.icon className="h-5 w-5" />
              </div>
            </CardContent>
          </Card>
        ))}
      </section>

      <Card>
        <CardHeader className="space-y-4">
          <CardTitle>멤버 관리</CardTitle>

          <div className="flex items-center gap-3">
            <div className="relative min-w-0 flex-1">
              <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
              <Input
                className="pl-9"
                value={query}
                onChange={(event) => onChangeQuery(event.target.value)}
                placeholder="이름, XUID, 인증 코드 검색"
              />
            </div>

            <Dialog open={dialogOpen} onOpenChange={onChangeDialogOpen}>
              <DialogTrigger asChild>
                <Button className="shrink-0">
                  <Plus className="mr-2 h-4 w-4" />
                  신규
                </Button>
              </DialogTrigger>
              <DialogContent>
                <DialogHeader>
                  <DialogTitle>신규 멤버 추가</DialogTitle>
                </DialogHeader>
                <div className="space-y-2">
                  <Label htmlFor="player-name">플레이어 이름</Label>
                  <Input
                    id="player-name"
                    value={newPlayerName}
                    onChange={(event) => onChangeNewPlayerName(event.target.value)}
                    placeholder="예: NewPlayer123"
                  />
                </div>
                <DialogFooter>
                  <Button variant="outline" onClick={() => onChangeDialogOpen(false)} type="button">
                    닫기
                  </Button>
                  <Button onClick={onCreateMember} disabled={submitting}>
                    제출
                  </Button>
                </DialogFooter>
              </DialogContent>
            </Dialog>
          </div>

          <Tabs
            value={memberView}
            onValueChange={(value) => onChangeMemberView(value as "all" | "registered" | "unregistered")}
          >
            <TabsList className="grid grid-cols-3">
              <TabsTrigger value="all">전체</TabsTrigger>
              <TabsTrigger value="registered">등록 유저</TabsTrigger>
              <TabsTrigger value="unregistered">미등록 유저</TabsTrigger>
            </TabsList>
          </Tabs>
        </CardHeader>

        <CardContent className="space-y-3">
          {loading ? (
            <div className="rounded-2xl border border-dashed border-border bg-muted/40 p-5 text-sm text-muted-foreground">
              멤버 목록을 불러오는 중입니다.
            </div>
          ) : null}

          {error ? (
            <div className="rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-700">
              {error}
            </div>
          ) : null}

          {filteredMembers.map((member) => (
            <SwipeableMemberRow
              key={member.id}
              member={member}
              now={now}
              onCopyAuthCode={onCopyAuthCode}
              onDeleteUnregistered={onDeleteUnregistered}
              onOpenDeleteConfirm={onOpenDeleteConfirm}
              onOpenMemberDetail={onOpenMemberDetail}
            />
          ))}

          {!loading && filteredMembers.length === 0 ? (
            <div className="rounded-2xl border border-dashed border-border bg-muted/40 p-5 text-sm text-muted-foreground">
              조건에 맞는 멤버가 없습니다.
            </div>
          ) : null}
        </CardContent>
      </Card>
    </div>
  );
}
