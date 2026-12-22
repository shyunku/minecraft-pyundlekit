import { useMemo, useRef } from "react";
import { toast } from "sonner";
import { errorMessage, isUnauthorized } from "../../lib/errors";

export type RequestErrors = {
  /** For something the user just did: always shown. */
  reportAction: (error: unknown) => void;
  /** For loading and polling: the same message is shown once until a refresh works again. */
  reportRefresh: (error: unknown) => void;
  clearRefresh: () => void;
};

export function useRequestErrors(onUnauthorized: () => void): RequestErrors {
  const shown = useRef(new Set<string>());

  return useMemo(() => {
    function reportAction(error: unknown) {
      if (isUnauthorized(error)) {
        onUnauthorized();
        return;
      }
      const message = errorMessage(error);
      shown.current.add(message);
      toast.error(message);
    }

    return {
      reportAction,
      reportRefresh: (error) => {
        if (!shown.current.has(errorMessage(error))) {
          reportAction(error);
        }
      },
      clearRefresh: () => shown.current.clear()
    };
  }, [onUnauthorized]);
}
