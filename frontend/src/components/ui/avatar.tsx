// Plain initial badge for a player. Skins are not fetched so no third-party request is made.
const COLORS = ["#8b5a2b", "#2563eb", "#16a34a", "#db2777", "#9333ea", "#ea580c", "#0891b2"];

export function PlayerAvatar({ uuid, label, size = 24 }: { uuid: string; label: string; size?: number }) {
  const color = COLORS[parseInt(uuid.replace(/-/g, "").slice(-2), 16) % COLORS.length] ?? COLORS[0];
  return (
    <span
      className="inline-flex shrink-0 items-center justify-center rounded font-bold text-white"
      style={{ width: size, height: size, background: color, fontSize: size * 0.5 }}
    >
      {label.slice(0, 1)}
    </span>
  );
}
