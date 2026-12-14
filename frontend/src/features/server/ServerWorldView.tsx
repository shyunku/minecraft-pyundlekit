import { useMemo, useState } from "react";
import { Button } from "../../components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "../../components/ui/card";
import {
  Dialog,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle
} from "../../components/ui/dialog";
import { Input } from "../../components/ui/input";
import {
  booleanGamerules,
  difficulties,
  integerGamerules
} from "./config";
import type { ServerState } from "../../types";

type EditState =
  | { type: "integer"; key: string; value: number }
  | null;

function GameruleSwitch({
  checked,
  disabled,
  onChange
}: {
  checked: boolean;
  disabled?: boolean;
  onChange: (value: boolean) => void;
}) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      disabled={disabled}
      onClick={() => onChange(!checked)}
      className={`relative inline-flex h-7 w-12 items-center rounded-full border transition ${
        checked
          ? "border-emerald-500 bg-emerald-500/90"
          : "border-border bg-muted"
      } ${disabled ? "cursor-not-allowed opacity-50" : ""}`}
    >
      <span
        className={`inline-block h-5 w-5 rounded-full bg-white shadow-sm transition ${
          checked ? "translate-x-6" : "translate-x-1"
        }`}
      />
    </button>
  );
}

export function ServerWorldView({
  serverState,
  onChangeDifficulty,
  onChangeBooleanRule,
  onChangeIntegerRule
}: {
  serverState: ServerState | null;
  onChangeDifficulty: (difficulty: ServerState["difficulty"]) => Promise<void>;
  onChangeBooleanRule: (key: string, value: boolean) => Promise<void>;
  onChangeIntegerRule: (key: string, value: number) => Promise<void>;
}) {
  const [editState, setEditState] = useState<EditState>(null);
  const [numericDraft, setNumericDraft] = useState("");

  const unsupported = useMemo(
    () => new Set(serverState?.unsupportedGamerules ?? []),
    [serverState]
  );

  return (
    <div className="space-y-4">
      <Dialog open={editState !== null} onOpenChange={(open) => !open && setEditState(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>값 변경</DialogTitle>
          </DialogHeader>

          {editState?.type === "integer" ? (
            <div className="space-y-3">
              <p className="text-sm text-muted-foreground">{editState.key}</p>
              <Input
                type="number"
                value={numericDraft}
                onChange={(event) => setNumericDraft(event.target.value)}
              />
            </div>
          ) : null}

          <DialogFooter>
            <Button variant="outline" onClick={() => setEditState(null)}>
              취소
            </Button>
            <Button
              onClick={() => {
                if (!editState) {
                  return;
                }

                const parsed = Number(numericDraft);
                if (Number.isInteger(parsed) && parsed >= 0) {
                  void onChangeIntegerRule(editState.key, parsed);
                  setEditState(null);
                }
              }}
            >
              적용
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <Card>
        <CardHeader>
          <CardTitle>Difficulty</CardTitle>
        </CardHeader>
        <CardContent>
          <select
            className="h-11 w-full rounded-2xl border border-input bg-background px-4 text-base md:text-sm outline-none"
            value={serverState?.difficulty ?? "normal"}
            onChange={(event) => void onChangeDifficulty(event.target.value as ServerState["difficulty"])}
          >
            {difficulties.map((difficulty) => (
              <option key={difficulty} value={difficulty}>
                {difficulty}
              </option>
            ))}
          </select>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>Boolean Gamerules</CardTitle>
        </CardHeader>
        <CardContent className="space-y-3">
          {booleanGamerules.map((rule) => {
            const disabled = unsupported.has(rule.key);
            const value = serverState?.booleanGamerules[rule.key] ?? false;

            return (
              <div key={rule.key} className="flex items-center justify-between gap-3 rounded-2xl border border-border/70 px-4 py-3">
                <div className="min-w-0">
                  <p className="text-sm font-semibold">{rule.label}</p>
                  <p className="text-xs text-muted-foreground">
                    {rule.description}{disabled ? " / 현재 Paper 미지원" : ""}
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  <span className={`text-sm font-semibold ${value ? "text-emerald-600" : "text-muted-foreground"}`}>
                    {value ? "ON" : "OFF"}
                  </span>
                  <GameruleSwitch
                    checked={value}
                    disabled={disabled}
                    onChange={(nextValue) => {
                      void onChangeBooleanRule(rule.key, nextValue);
                    }}
                  />
                </div>
              </div>
            );
          })}
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>Integer Gamerules</CardTitle>
        </CardHeader>
        <CardContent className="space-y-3">
          {integerGamerules.map((rule) => {
            const value = serverState?.integerGamerules[rule.key] ?? rule.defaultValue;

            return (
              <div key={rule.key} className="flex items-center justify-between gap-3 rounded-2xl border border-border/70 px-4 py-3">
                <div className="min-w-0">
                  <p className="text-sm font-semibold">{rule.label}</p>
                  <p className="text-xs text-muted-foreground">
                    {rule.description} (기본 {rule.defaultValue})
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  <span className="text-sm font-semibold text-foreground">{value}</span>
                  <Button
                    variant="outline"
                    size="sm"
                    onClick={() => {
                      setNumericDraft(String(value));
                      setEditState({ type: "integer", key: rule.key, value });
                    }}
                  >
                    수정
                  </Button>
                </div>
              </div>
            );
          })}
        </CardContent>
      </Card>
    </div>
  );
}
