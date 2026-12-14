import { ChevronRight, Medal, Send } from "lucide-react";
import { useState } from "react";
import { Button } from "../../components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "../../components/ui/card";

export function GeneralView({
  onOpenAchievements,
  onSendNotice
}: {
  onOpenAchievements: () => void;
  onSendNotice: (message: string) => Promise<void>;
}) {
  const [message, setMessage] = useState("");
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit() {
    const trimmed = message.trim();
    if (!trimmed) {
      return;
    }

    setSubmitting(true);
    try {
      await onSendNotice(trimmed);
      setMessage("");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="space-y-4">
      <Card>
        <CardHeader>
          <CardTitle>공지</CardTitle>
        </CardHeader>
        <CardContent className="space-y-3">
          <textarea
            className="min-h-32 w-full rounded-2xl border border-input bg-background px-4 py-3 text-base md:text-sm outline-none ring-offset-background placeholder:text-muted-foreground focus-visible:ring-2 focus-visible:ring-ring"
            placeholder="전체 플레이어에게 보낼 공지를 입력하세요."
            value={message}
            onChange={(event) => setMessage(event.target.value)}
          />
          <Button onClick={() => void handleSubmit()} disabled={submitting || message.trim().length === 0}>
            <Send className="mr-2 h-4 w-4" />
            공지 전송
          </Button>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>업적 관리</CardTitle>
        </CardHeader>
        <CardContent>
          <button
            type="button"
            className="flex w-full items-center justify-between rounded-2xl border border-border/70 bg-background px-4 py-4 text-left transition hover:border-border"
            onClick={onOpenAchievements}
          >
            <div className="flex items-center gap-3">
              <div className="rounded-2xl bg-emerald-500/10 p-3 text-emerald-600">
                <Medal className="h-5 w-5" />
              </div>
              <div>
                <p className="text-sm font-semibold text-foreground">업적 페이지로 이동</p>
                <p className="text-xs text-muted-foreground">
                  등록 멤버 기준 업적 현황과 달성자를 확인할 수 있습니다.
                </p>
              </div>
            </div>
            <ChevronRight className="h-4 w-4 text-muted-foreground" />
          </button>
        </CardContent>
      </Card>
    </div>
  );
}
