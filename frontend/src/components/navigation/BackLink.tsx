import { ChevronLeft } from "lucide-react";

export function BackLink({
  label = "뒤로가기",
  onClick
}: {
  label?: string;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      className="inline-flex h-10 w-fit items-center gap-2 text-sm font-medium text-muted-foreground transition hover:text-foreground"
      onClick={onClick}
    >
      <ChevronLeft className="h-4 w-4" />
      <span>{label}</span>
    </button>
  );
}
