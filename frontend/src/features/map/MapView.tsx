import { ExternalLink, Maximize2 } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { Button } from "../../components/ui/button";
import { Empty, PageTitle } from "../../components/ui/parts";

// BlueMap is served by Caddy under /map/ only for a logged-in admin.
const MAP_URL = "/map/";

export function MapView() {
  const frameBox = useRef<HTMLDivElement>(null);
  const [state, setState] = useState<"checking" | "ok" | "signed-out" | "off">("checking");

  // A frame can't tell why it stays empty, so look at the answer first.
  useEffect(() => {
    let alive = true;
    fetch(MAP_URL, { credentials: "include" }).then(
      (response) => alive && setState(response.ok ? "ok" : response.status === 401 ? "signed-out" : "off"),
      () => alive && setState("off")
    );
    return () => {
      alive = false;
    };
  }, []);

  return (
    <div className="flex h-full min-h-[420px] flex-col">
      <PageTitle
        note="지금 접속자 위치 · 관리자만 볼 수 있음"
        right={
          <>
            <Button variant="outline" size="sm" asChild>
              <a href={MAP_URL} target="_blank" rel="noopener noreferrer">
                <ExternalLink className="h-4 w-4" />새 탭
              </a>
            </Button>
            <Button variant="outline" size="sm" disabled={state !== "ok"} onClick={() => void frameBox.current?.requestFullscreen?.()}>
              <Maximize2 className="h-4 w-4" />
              전체 화면
            </Button>
          </>
        }
      >
        지도
      </PageTitle>
      <div ref={frameBox} className="flex min-h-0 flex-1 items-center justify-center overflow-hidden rounded-xl border border-border bg-card">
        {state === "ok" ? (
          <iframe src={MAP_URL} title="지금 접속자 지도" className="h-full w-full border-0" allow="fullscreen" />
        ) : (
          <Empty>
            {state === "checking"
              ? "불러오는 중…"
              : state === "signed-out"
                ? "로그인이 풀려서 지도를 볼 수 없습니다. 로그아웃한 뒤 다시 로그인해 주세요."
                : "지도가 꺼져 있습니다. 마크 서버가 켜져 있는지 확인해 주세요."}
          </Empty>
        )}
      </div>
    </div>
  );
}
