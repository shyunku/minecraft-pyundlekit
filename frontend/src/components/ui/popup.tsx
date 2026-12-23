import * as Dialog from "@radix-ui/react-dialog";
import { X } from "lucide-react";
import type { ReactNode } from "react";
import { cn } from "../../lib/utils";

/** A popup over the page: a bottom sheet on phones, a window on wider screens. */
export function Popup({
  title,
  header,
  onClose,
  className,
  children
}: {
  /** For screen readers; the header shows its own text. */
  title: string;
  header: ReactNode;
  onClose: () => void;
  className?: string;
  children: ReactNode;
}) {
  return (
    <Dialog.Root open onOpenChange={(open) => !open && onClose()}>
      <Dialog.Portal>
        <Dialog.Overlay className="fixed inset-0 z-40 flex items-end justify-center bg-black/50 md:items-center md:p-6">
          <Dialog.Content
            aria-describedby={undefined}
            // Focus the popup itself: the first button would get a focus ring without anyone pressing Tab.
            onOpenAutoFocus={(event) => {
              event.preventDefault();
              (event.currentTarget as HTMLElement).focus();
            }}
            className={cn(
              "flex h-[94%] w-full flex-col overflow-hidden rounded-t-xl border border-border bg-background shadow-2xl outline-none md:max-h-full md:rounded-xl",
              className
            )}
          >
            <Dialog.Title className="sr-only">{title}</Dialog.Title>
            {header}
            <div className="min-h-0 flex-1 overflow-y-auto p-4 md:p-5">{children}</div>
          </Dialog.Content>
        </Dialog.Overlay>
      </Dialog.Portal>
    </Dialog.Root>
  );
}

export function PopupClose() {
  return (
    <Dialog.Close
      aria-label="닫기"
      className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-muted-foreground hover:bg-accent hover:text-foreground"
    >
      <X className="h-5 w-5" />
    </Dialog.Close>
  );
}

/** A small question box over everything else, also over a popup. */
export function QuestionBox({
  title,
  alert = false,
  busy = false,
  onClose,
  children
}: {
  title: string;
  alert?: boolean;
  /** While true it cannot be closed. */
  busy?: boolean;
  onClose: () => void;
  children: ReactNode;
}) {
  return (
    <Dialog.Root open onOpenChange={(open) => !open && !busy && onClose()}>
      <Dialog.Portal>
        <Dialog.Overlay className="fixed inset-0 z-50 flex items-center justify-center overflow-y-auto bg-black/50 p-4">
          <Dialog.Content
            role={alert ? "alertdialog" : "dialog"}
            aria-describedby={undefined}
            className="w-full max-w-sm rounded-xl border border-border bg-card p-5 shadow-2xl outline-none"
          >
            <Dialog.Title className="text-base font-bold">{title}</Dialog.Title>
            {children}
          </Dialog.Content>
        </Dialog.Overlay>
      </Dialog.Portal>
    </Dialog.Root>
  );
}
