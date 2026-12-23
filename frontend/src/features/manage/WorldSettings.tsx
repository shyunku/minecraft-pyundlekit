import { useState } from "react";
import { Button } from "../../components/ui/button";
import { Card, CardTitle } from "../../components/ui/card";
import { Input } from "../../components/ui/input";
import { Switch } from "../../components/ui/parts";
import { QuestionBox } from "../../components/ui/popup";
import { cn } from "../../lib/utils";
import type { ServerState } from "../../types";
import { booleanGamerules, integerGamerules } from "../server/config";

type Difficulty = ServerState["difficulty"];
type IntegerRule = (typeof integerGamerules)[number];

const DIFFICULTY: Record<Difficulty, string> = { peaceful: "평화로움", easy: "쉬움", normal: "보통", hard: "어려움" };

export function DifficultyCard({
  value,
  onChange
}: {
  value: Difficulty | null;
  onChange: (difficulty: Difficulty, label: string) => Promise<boolean>;
}) {
  const [busy, setBusy] = useState(false);
  return (
    <Card className="p-4">
      <CardTitle>난이도</CardTitle>
      <div className="mt-2 grid grid-cols-4 gap-1 rounded-lg border border-border bg-background p-0.5">
        {(Object.keys(DIFFICULTY) as Difficulty[]).map((key) => (
          <button
            key={key}
            type="button"
            aria-pressed={value === key}
            disabled={busy || value === null}
            onClick={() => {
              if (value !== key) {
                setBusy(true);
                void onChange(key, DIFFICULTY[key]).finally(() => setBusy(false));
              }
            }}
            className={cn(
              "h-8 rounded-md text-[13px] font-semibold disabled:opacity-50",
              value === key ? "bg-primary text-primary-foreground" : "text-muted-foreground hover:text-foreground"
            )}
          >
            {DIFFICULTY[key]}
          </button>
        ))}
      </div>
    </Card>
  );
}

const LINE = "flex items-center gap-3 border-b border-border last:border-b-0";

export function GameRulesCard({
  state,
  onChange
}: {
  state: ServerState | null;
  onChange: (key: string, value: boolean | number, message: string) => Promise<boolean>;
}) {
  const [busyKey, setBusyKey] = useState<string | null>(null);
  const [editing, setEditing] = useState<IntegerRule | null>(null);
  const supported = booleanGamerules.filter((rule) => !state?.unsupportedGamerules.includes(rule.key));

  return (
    <Card className="p-4">
      <CardTitle right={<span className="text-xs text-muted-foreground">누르면 바로 바뀝니다</span>}>게임 규칙</CardTitle>
      {state ? (
        <div className="mt-1">
          {integerGamerules.map((rule) => (
            <div key={rule.key} className={cn(LINE, "py-2.5")}>
              <RuleName title={rule.title} note={`${rule.key} · 기본 ${rule.defaultValue}`} />
              <b className="text-sm tabular-nums">{state.integerGamerules[rule.key] ?? rule.defaultValue}</b>
              <Button variant="outline" size="sm" onClick={() => setEditing(rule)}>
                수정
              </Button>
            </div>
          ))}
          {supported.map((rule) => {
            const on = state.booleanGamerules[rule.key] ?? false;
            return (
              <div key={rule.key} className={cn(LINE, "py-2")}>
                <RuleName title={rule.title} note={rule.key} />
                <span className={cn("text-xs", on ? "font-semibold" : "text-muted-foreground")}>{on ? "켜짐" : "꺼짐"}</span>
                <Switch
                  on={on}
                  busy={busyKey === rule.key}
                  label={rule.title}
                  onChange={(next) => {
                    setBusyKey(rule.key);
                    void onChange(rule.key, next, `${rule.title}: ${next ? "켜짐" : "꺼짐"}`).finally(() => setBusyKey(null));
                  }}
                />
              </div>
            );
          })}
        </div>
      ) : (
        <p className="py-6 text-center text-sm text-muted-foreground">불러오는 중…</p>
      )}
      {editing && state ? (
        <NumberBox
          rule={editing}
          value={state.integerGamerules[editing.key] ?? editing.defaultValue}
          onClose={() => setEditing(null)}
          onSave={(value) => onChange(editing.key, value, `${editing.title}: ${value}`)}
        />
      ) : null}
    </Card>
  );
}

function RuleName({ title, note }: { title: string; note: string }) {
  return (
    <div className="min-w-0 flex-1">
      <p className="text-sm font-semibold">{title}</p>
      <p className="truncate font-mono text-[11px] text-muted-foreground">{note}</p>
    </div>
  );
}

function NumberBox({
  rule,
  value,
  onClose,
  onSave
}: {
  rule: IntegerRule;
  value: number;
  onClose: () => void;
  onSave: (value: number) => Promise<boolean>;
}) {
  const [draft, setDraft] = useState(String(value));
  const [wrong, setWrong] = useState(false);
  const [busy, setBusy] = useState(false);

  async function save() {
    if (!/^\d{1,9}$/.test(draft.trim())) {
      setWrong(true);
      return;
    }
    setBusy(true);
    try {
      if (await onSave(Number(draft))) {
        onClose();
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <QuestionBox title={rule.title} busy={busy} onClose={onClose}>
      <form
        onSubmit={(event) => {
          event.preventDefault();
          void save();
        }}
      >
        <p className="mb-3 mt-1 text-sm text-muted-foreground">기본값은 {rule.defaultValue}입니다. 0 이상의 숫자를 적어 주세요.</p>
        <Input
          value={draft}
          inputMode="numeric"
          aria-label={rule.title}
          aria-invalid={wrong}
          onChange={(event) => {
            setDraft(event.target.value);
            setWrong(false);
          }}
        />
        {wrong ? <p className="mt-2 text-sm text-destructive">0 이상의 숫자만 넣을 수 있습니다.</p> : null}
        <div className="mt-5 flex justify-end gap-2">
          <Button variant="outline" disabled={busy} onClick={onClose}>
            취소
          </Button>
          <Button type="submit" disabled={busy}>
            적용
          </Button>
        </div>
      </form>
    </QuestionBox>
  );
}
