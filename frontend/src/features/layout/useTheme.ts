import { useCallback, useEffect, useState } from "react";

const THEME_KEY = "pyundle-admin-theme";

export function useTheme() {
  const [dark, setDark] = useState(() => localStorage.getItem(THEME_KEY) === "dark");

  useEffect(() => {
    document.documentElement.classList.toggle("dark", dark);
    localStorage.setItem(THEME_KEY, dark ? "dark" : "light");
  }, [dark]);

  const toggleTheme = useCallback(() => setDark((value) => !value), []);

  return { dark, toggleTheme };
}
