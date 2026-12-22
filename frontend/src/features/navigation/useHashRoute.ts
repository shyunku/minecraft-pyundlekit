import { useCallback, useEffect, useState } from "react";
import { buildHashRoute, parseHashRoute, type AppRoute } from "./routes";

export function useHashRoute() {
  const [route, setRoute] = useState<AppRoute>(() => parseHashRoute(window.location.hash));

  useEffect(() => {
    const onHashChange = () => setRoute(parseHashRoute(window.location.hash));
    window.addEventListener("hashchange", onHashChange);
    return () => window.removeEventListener("hashchange", onHashChange);
  }, []);

  const navigate = useCallback((next: AppRoute) => {
    window.location.hash = buildHashRoute(next);
  }, []);

  return { route, navigate };
}
