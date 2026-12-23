// Plain initial badge for a player. Skins are not fetched so no third-party request is made.
const COLORS = ["#8b5a2b", "#2563eb", "#16a34a", "#db2777", "#9333ea", "#ea580c", "#0891b2"];

export function PlayerAvatar({
  uuid,
  label,
  size = 28,
  online
}: {
  uuid: string;
  label: string;
  size?: number;
  /** Shows a green or gray dot when given. */
  online?: boolean;
}) {
  const color = COLORS[parseInt(uuid.replace(/-/g, "").slice(-2), 16) % COLORS.length] ?? COLORS[0];
  return (
    <span className="relative inline-flex shrink-0">
      <span
        className="inline-flex items-center justify-center rounded-md font-bold text-white"
        style={{ width: size, height: size, background: color, fontSize: size * 0.48 }}
      >
        {label.slice(0, 1)}
      </span>
      {online === undefined ? null : (
        <span
          className={`absolute -bottom-0.5 -right-0.5 h-2.5 w-2.5 rounded-full border-2 border-card ${online ? "bg-green-500" : "bg-gray-400"}`}
        />
      )}
    </span>
  );
}
