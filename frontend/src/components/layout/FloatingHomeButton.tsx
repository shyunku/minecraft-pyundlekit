import { UsersRound } from "lucide-react";

export function FloatingHomeButton({
  onlineRegisteredMembers,
  onClick
}: {
  onlineRegisteredMembers: number;
  onClick: () => void;
}) {
  const isOnline = onlineRegisteredMembers > 0;
  const buttonClassName = isOnline
    ? "border-orange-300/70 bg-orange-500/95 text-white hover:bg-orange-500"
    : "border-sky-500/50 bg-sky-600/90 text-white hover:bg-sky-600";

  return (
    <button
      type="button"
      onClick={onClick}
      aria-label="멤버 홈으로 이동"
      className={`fixed bottom-20 left-4 z-40 inline-flex h-12 items-center gap-1.5 rounded-full border px-4 shadow-lg backdrop-blur transition sm:bottom-24 sm:left-6 ${buttonClassName}`}
    >
      <UsersRound className="h-[18px] w-[18px]" strokeWidth={2.2} />
      <span className="text-sm font-semibold">
        {onlineRegisteredMembers}
      </span>
    </button>
  );
}
