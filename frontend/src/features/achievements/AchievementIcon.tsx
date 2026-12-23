import { Star } from "lucide-react";
import { resolveApiBaseUrl } from "../../api";

const NUMERALS = ["I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"];

// Item textures are 16px pixel art; animated ones are vertical strips, so only the top frame shows.
// Achievements of one stat share an item and show their tier like the in-game menu does.
export function AchievementIcon({ url, tier }: { url: string | null; tier: number }) {
  return (
    <span className="relative inline-flex h-14 w-14 shrink-0 items-center justify-center rounded-xl bg-muted text-muted-foreground/60">
      {url ? (
        <span
          aria-hidden
          className="h-10 w-10"
          style={{
            backgroundImage: `url(${resolveApiBaseUrl()}${url})`,
            backgroundSize: "100% auto",
            backgroundPosition: "top",
            backgroundRepeat: "no-repeat",
            imageRendering: "pixelated"
          }}
        />
      ) : (
        <Star className="h-6 w-6" />
      )}
      {tier > 0 ? (
        <span
          className="absolute bottom-1 right-1.5 text-sm font-bold leading-none text-white"
          style={{ textShadow: "1px 1px 0 #3f3f3f, -1px 0 0 #3f3f3f, 0 -1px 0 #3f3f3f, 1px 0 0 #3f3f3f" }}
        >
          {NUMERALS[tier - 1] ?? tier}
        </span>
      ) : null}
    </span>
  );
}
