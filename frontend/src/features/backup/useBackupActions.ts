import { useState } from "react";
import { toast } from "sonner";
import { deleteBackup, startBackup } from "../../api";
import type { BackupItem } from "../../types";
import type { PageActions } from "../data/usePageActions";

export function useBackupActions(actions: PageActions) {
  const [starting, setStarting] = useState(false);

  function start() {
    setStarting(true);
    void actions.run(startBackup, "백업을 시작했습니다. 1~2분 걸립니다.").finally(() => setStarting(false));
  }

  function remove(item: BackupItem, includeRemote: boolean) {
    return actions.run(
      () => deleteBackup(item.kind, item.file, includeRemote),
      (result) => (result.remote === "failed" ? toast.warning : toast.success)(result.message)
    );
  }

  return { starting, start, remove };
}
