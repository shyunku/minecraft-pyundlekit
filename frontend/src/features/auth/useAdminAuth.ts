import { useCallback, useEffect, useState } from "react";
import { fetchAuthSession, loginAdmin, logoutAdmin } from "../../api";
import { errorMessage } from "../../lib/errors";

type AuthStatus = "checking" | "authenticated" | "unauthenticated";

export function useAdminAuth() {
  const [status, setStatus] = useState<AuthStatus>("checking");
  const [error, setError] = useState<string | null>(null);
  const [password, setPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    fetchAuthSession()
      .then((session) => setStatus(session.authenticated ? "authenticated" : "unauthenticated"))
      .catch((reason) => {
        setError(errorMessage(reason));
        setStatus("unauthenticated");
      });
  }, []);

  // Back to the login screen when the server no longer accepts the session.
  const expire = useCallback(() => {
    setError("로그인 시간이 끝났습니다. 다시 로그인해 주세요.");
    setStatus("unauthenticated");
  }, []);

  async function login() {
    setSubmitting(true);
    setError(null);
    try {
      await loginAdmin(password);
      setPassword("");
      setStatus("authenticated");
    } catch (reason) {
      setPassword("");
      setError(errorMessage(reason));
    } finally {
      setSubmitting(false);
    }
  }

  async function logout() {
    await logoutAdmin().catch(() => undefined);
    setError(null);
    setStatus("unauthenticated");
  }

  return { status, error, password, submitting, setPassword, login, logout, expire };
}
