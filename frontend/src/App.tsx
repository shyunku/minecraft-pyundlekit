import { Toaster } from "sonner";
import { AdminLoginView } from "./features/auth/AdminLoginView";
import { useAdminAuth } from "./features/auth/useAdminAuth";
import { useLiveEvents } from "./features/data/useLiveEvents";
import { usePageActions } from "./features/data/usePageActions";
import { usePageData } from "./features/data/usePageData";
import { usePolling } from "./features/data/usePolling";
import { useRequestErrors } from "./features/data/useRequestErrors";
import { AppShell } from "./features/layout/AppShell";
import { useTheme } from "./features/layout/useTheme";
import { formatBytes } from "./features/members/formatters";
import { ActivePage } from "./features/navigation/ActivePage";
import { getSection, type AppRoute } from "./features/navigation/routes";
import { useHashRoute } from "./features/navigation/useHashRoute";

export default function App() {
  const { dark, toggleTheme } = useTheme();
  const { route, navigate } = useHashRoute();
  const auth = useAdminAuth();
  const authenticated = auth.status === "authenticated";
  const errors = useRequestErrors(auth.expire);
  const { data, refresh } = usePageData(route, authenticated, errors);
  const { logRefreshToken, refreshLogs } = useLiveEvents(authenticated, refresh);
  const actions = usePageActions(refresh, errors);
  usePolling(authenticated, refresh);

  const status = data.dashboard?.status;

  return (
    <>
      <Toaster position="top-right" closeButton richColors theme={dark ? "dark" : "light"} />
      {auth.status === "checking" ? (
        <div className="flex min-h-screen items-center justify-center text-sm text-muted-foreground">불러오는 중…</div>
      ) : auth.status === "unauthenticated" ? (
        <AdminLoginView
          error={auth.error}
          password={auth.password}
          submitting={auth.submitting}
          onChangePassword={auth.setPassword}
          onSubmit={() => void auth.login()}
        />
      ) : (
        <AppShell
          section={getSection(route)}
          serverOnline={status ? status.online : null}
          onlineCount={data.dashboard?.onlineCount ?? 0}
          hostAvailableText={status?.hostMemory ? formatBytes(status.hostMemory.availableBytes) : null}
          dark={dark}
          onToggleTheme={toggleTheme}
          onNavigate={(next) => navigate({ section: next } as AppRoute)}
          onLogout={() => void auth.logout()}
        >
          <ActivePage
            route={route}
            data={data}
            actions={actions}
            logRefreshToken={logRefreshToken}
            onLogsChanged={refreshLogs}
            navigate={navigate}
          />
        </AppShell>
      )}
    </>
  );
}
