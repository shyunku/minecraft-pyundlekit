import { ExternalLink, Maximize2 } from "lucide-react";
import { useRef } from "react";
import { Button } from "../../components/ui/button";

// BlueMap is served by Caddy under /map/ only for a logged-in admin.
const MAP_URL = "/map/";

export function MapView() {
  const frameBox = useRef<HTMLDivElement>(null);

  return (
    <div className="flex h-full min-h-[480px] flex-col">
      <div className="mb-4 flex flex-wrap items-center gap-2">
        <h1 className="flex items-baseline gap-2 text-xl font-bold">
          지도
          <span className="text-sm font-normal text-muted-foreground">실시간 접속자 위치 · 관리자만 볼 수 있음</span>
        </h1>
        <div className="ml-auto flex gap-2">
          <Button type="button" variant="outline" asChild>
            <a href={MAP_URL} target="_blank" rel="noopener noreferrer">
              <ExternalLink className="h-4 w-4" />
              새 탭
            </a>
          </Button>
          <Button type="button" onClick={() => void frameBox.current?.requestFullscreen?.()}>
            <Maximize2 className="h-4 w-4" />
            전체화면
          </Button>
        </div>
      </div>
      <div ref={frameBox} className="min-h-0 flex-1 overflow-hidden rounded-xl border border-border bg-card">
        <iframe src={MAP_URL} title="실시간 지도" className="h-full w-full border-0" allow="fullscreen" />
      </div>
    </div>
  );
}
