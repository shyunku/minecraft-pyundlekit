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
  const name = item.name ?? names[id] ?? id.replace(/_/g, " ");
  if (!item.kind) {
    return name;
  }
  if (id === "enchanted_book") {
    return `${name} (${enchantmentName(item.kind, names)})`;
  }
  // "strong_swiftness" and "long_swiftness" have the name of "swiftness" in the game
  const [, stage, base] = /^(?:(long|strong)_)?(.+)$/.exec(item.kind) ?? [];
  const potion = item.name ?? names[`${id}/${base}`] ?? `${name} (${base})`;
  return stage ? `${potion} (${stage === "long" ? "연장" : "강화"})` : potion;
}

/** Enchantments with one level only; the game shows no number for them. */
const SINGLE_LEVEL = new Set(["aqua_affinity", "binding_curse", "channeling", "flame", "infinity", "mending", "multishot", "silk_touch", "vanishing_curse"]);

/** "sharpness:5" -> "날카로움 5", "mending:1" -> "수선" */
export function enchantmentName(text: string, names: Record<string, string>) {
  const at = text.lastIndexOf(":");
  const key = text.slice(0, at);
  const name = names[`enchantment/${key}`] ?? key.replace(/_/g, " ");
  return SINGLE_LEVEL.has(key) ? name : `${name} ${text.slice(at + 1)}`;
}

/** The durability a want takes, or that of a worn item. */
export function durabilityText(item: TradeItem) {
  if (item.dur !== undefined) {
    return item.dur >= 100 ? "내구도 100%" : item.dur > 0 ? `내구도 ${item.dur}% 이상` : "내구도 상관없음";
  }
  return item.left === undefined ? null : `내구도 ${item.left}%`;
}
