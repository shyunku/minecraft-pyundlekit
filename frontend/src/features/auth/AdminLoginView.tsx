import type { FormEvent } from "react";
import { Button } from "../../components/ui/button";
import { Card } from "../../components/ui/card";
import { Input } from "../../components/ui/input";
import { Logo } from "../layout/AppShell";

export function AdminLoginView({
  error,
  password,
  submitting,
  onChangePassword,
  onSubmit
}: {
  error: string | null;
  password: string;
  submitting: boolean;
  onChangePassword: (value: string) => void;
  onSubmit: () => void;
}) {
  function submit(event: FormEvent) {
    event.preventDefault();
    if (!submitting && password.trim()) {
      onSubmit();
    }
  }

  return (
    <main className="flex min-h-dvh items-center justify-center px-4 py-8">
      <Card className="w-full max-w-sm p-6">
        <form onSubmit={submit}>
          <Logo size="lg" />
          <h1 className="mt-5 text-2xl font-bold">로그인</h1>
          <label className="mb-1.5 mt-4 block text-sm font-semibold" htmlFor="admin-password">
            관리자 비밀번호
          </label>
          <Input
            id="admin-password"
            type="password"
            autoComplete="current-password"
            autoFocus
            placeholder="비밀번호 입력"
            value={password}
            onChange={(event) => onChangePassword(event.target.value)}
          />
          {error ? (
            <div role="alert" className="mt-3 rounded-lg bg-destructive/10 px-3 py-2 text-sm text-destructive">
              {error}
            </div>
          ) : null}
          <Button type="submit" className="mt-4 w-full" disabled={submitting || password.trim().length === 0}>
            {submitting ? "로그인 중…" : "로그인"}
          </Button>
        </form>
      </Card>
    </main>
  );
}
