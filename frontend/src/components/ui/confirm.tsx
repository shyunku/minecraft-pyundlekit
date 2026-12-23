import type { LucideIcon } from "lucide-react";
import { createContext, useCallback, useContext, useState, type ReactNode } from "react";
import { PlayerAvatar } from "./avatar";
import { Button } from "./button";
import { QuestionBox } from "./popup";

export type Question = {
  title: string;
  /** Who or what it is about. */
  about: { member: { uuid: string; label: string } } | { icon: LucideIcon };
  name: string;
  detail: string;
  text: string;
  yes: string;
  danger?: boolean;
  /** An extra choice, on at first; textWhenOff replaces text while it is off. */
  option?: { label: string; textWhenOff: string };
  /** The box closes when this resolves to true. */
  onYes: (option: boolean) => Promise<boolean>;
};

const AskContext = createContext<(question: Question) => void>(() => undefined);

/** Asks before something that others notice or that cannot be undone. */
export function useAsk() {
  return useContext(AskContext);
}

export function AskProvider({ children }: { children: ReactNode }) {
  const [question, setQuestion] = useState<Question | null>(null);
  const [option, setOption] = useState(true);
  const [busy, setBusy] = useState(false);

  const ask = useCallback((next: Question) => {
    setOption(true);
    setQuestion(next);
  }, []);

  async function confirm() {
    if (!question || busy) {
      return;
    }
    setBusy(true);
    try {
      if (await question.onYes(option)) {
        setQuestion(null);
      }
    } finally {
      setBusy(false);
    }
  }

  const Icon = question && "icon" in question.about ? question.about.icon : null;
  return (
    <AskContext.Provider value={ask}>
      {children}
      {question ? (
        <QuestionBox title={question.title} alert busy={busy} onClose={() => setQuestion(null)}>
          <div className="mt-3 flex items-center gap-3 rounded-lg bg-muted p-3">
            {"member" in question.about ? (
              <PlayerAvatar uuid={question.about.member.uuid} label={question.about.member.label} size={32} />
            ) : Icon ? (
              <Icon className="h-5 w-5 shrink-0 text-muted-foreground" />
            ) : null}
            <div className="min-w-0">
              <b className="block truncate text-sm">{question.name}</b>
              <span className="block break-all text-xs text-muted-foreground">{question.detail}</span>
            </div>
          </div>
          <p className="mt-3 text-sm">{question.option && !option ? question.option.textWhenOff : question.text}</p>
          {question.option ? (
            <label className="mt-3 flex cursor-pointer items-center gap-2 text-sm">
              <input type="checkbox" className="h-4 w-4 accent-primary" checked={option} disabled={busy} onChange={(event) => setOption(event.target.checked)} />
              {question.option.label}
            </label>
          ) : null}
          <div className="mt-5 flex justify-end gap-2">
            <Button variant="outline" disabled={busy} onClick={() => setQuestion(null)}>
              취소
            </Button>
            <Button variant={question.danger ? "destructive" : "default"} disabled={busy} onClick={() => void confirm()}>
              {busy ? "잠시만요…" : question.yes}
            </Button>
          </div>
        </QuestionBox>
      ) : null}
    </AskContext.Provider>
  );
}
