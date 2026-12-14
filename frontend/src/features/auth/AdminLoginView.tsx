import { ShieldCheck } from "lucide-react";
import { Button } from "../../components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "../../components/ui/card";
import { Input } from "../../components/ui/input";

type AdminLoginViewProps = {
  error: string | null;
  password: string;
  submitting: boolean;
  onChangePassword: (value: string) => void;
  onSubmit: () => void;
};

export function AdminLoginView({
  error,
  password,
  submitting,
  onChangePassword,
  onSubmit
}: AdminLoginViewProps) {
  return (
    <div className="flex min-h-screen items-center justify-center px-4 py-8 sm:px-6">
      <Card className="w-full max-w-md border-border/80 bg-card/95 shadow-2xl backdrop-blur">
        <CardHeader className="space-y-3">
          <div className="flex items-center gap-3 text-primary">
            <div className="rounded-2xl bg-primary/12 p-3">
              <ShieldCheck className="h-6 w-6" />
            </div>
            <div>
              <CardTitle className="text-2xl">관리자 로그인</CardTitle>
              <p className="mt-1 text-sm text-muted-foreground">
                root 비밀번호로 관리자 페이지에 로그인합니다.
              </p>
            </div>
          </div>
        </CardHeader>
        <CardContent className="space-y-4">
          <div className="space-y-2">
            <label className="text-sm font-medium text-foreground" htmlFor="root-password">
              Root 비밀번호
            </label>
            <Input
              id="root-password"
              autoComplete="current-password"
              placeholder="비밀번호 입력"
              type="password"
              value={password}
              onChange={(event) => onChangePassword(event.target.value)}
              onKeyDown={(event) => {
                if (event.key === "Enter") {
                  event.preventDefault();
                  onSubmit();
                }
              }}
            />
          </div>
          {error ? (
            <div className="rounded-xl border border-destructive/20 bg-destructive/10 px-3 py-2 text-sm text-destructive">
              {error}
            </div>
          ) : null}
          <Button
            className="w-full"
            disabled={submitting || password.trim().length === 0}
            onClick={onSubmit}
          >
            {submitting ? "로그인 중..." : "로그인"}
          </Button>
        </CardContent>
      </Card>
    </div>
  );
}
