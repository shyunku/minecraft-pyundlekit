import { useEffect, useState } from "react";
import type { TradeItem } from "../../types";

let loaded: Promise<Record<string, string>> | null = null;

/** Korean names of vanilla items (made at build time, see scripts/make-item-names.mjs). Empty until loaded. */
export function useItemNames() {
  const [names, setNames] = useState<Record<string, string>>({});
  useEffect(() => {
    loaded ??= fetch(`${import.meta.env.BASE_URL}item-names.json`).then((response) => response.json() as Promise<Record<string, string>>);
    let alive = true;
    loaded.then(
      (value) => alive && setNames(value),
      () => {
        loaded = null;
      }
    );
    return () => {
      alive = false;
    };
  }, []);
  return names;
}

export function itemName(item: TradeItem, names: Record<string, string>) {
  const id = item.id.replace(/^\w+:/, "");
  return item.name ?? names[id] ?? id.replace(/_/g, " ");
}
