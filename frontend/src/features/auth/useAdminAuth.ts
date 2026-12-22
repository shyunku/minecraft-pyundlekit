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
  const expire = useCallback(() => setStatus("unauthenticated"), []);

  async function login() {
    setSubmitting(true);
    setError(null);
    try {
      await loginAdmin(password);
      setPassword("");
      setStatus("authenticated");
    } catch (reason) {
      setError(errorMessage(reason));
    } finally {
      setSubmitting(false);
    }
  }

  async function logout() {
    await logoutAdmin().catch(() => undefined);
    setStatus("unauthenticated");
  }

  return { status, error, password, submitting, setPassword, login, logout, expire };
}
