import { useMemo } from "react";
import { toast } from "sonner";
import type { Refresh } from "./usePageData";
import type { RequestErrors } from "./useRequestErrors";

export type PageActions = {
  /** Runs a change, shows the result and reloads the page. Resolves to false when it failed. */
  run: <T>(action: () => Promise<T>, success: string | ((result: T) => void)) => Promise<boolean>;
  reportError: (error: unknown) => void;
};

export function usePageActions(refresh: Refresh, errors: RequestErrors): PageActions {
  return useMemo(
    () => ({
      run: async (action, success) => {
        try {
          const result = await action();
          if (typeof success === "string") {
            toast.success(success);
          } else {
            success(result);
          }
          await refresh();
          return true;
        } catch (error) {
          errors.reportAction(error);
          return false;
        }
      },
      reportError: errors.reportAction
    }),
    [refresh, errors]
  );
}
