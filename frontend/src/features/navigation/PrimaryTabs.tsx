import { BellRing, Map, UsersRound, Wrench } from "lucide-react";
import { TabsList, TabsTrigger } from "../../components/ui/tabs";

const tabs = [
  { value: "members", label: "멤버", icon: UsersRound },
  { value: "management", label: "관리", icon: Wrench },
  { value: "server", label: "월드", icon: Map },
  { value: "general", label: "일반", icon: BellRing }
] as const;

export function PrimaryTabs({
  value,
  onChange
}: {
  value: "members" | "management" | "server" | "general";
  onChange: (value: "members" | "management" | "server" | "general") => void;
}) {
  return (
    <TabsList className="grid grid-cols-4">
      {tabs.map((tab) => (
        <TabsTrigger
          key={tab.value}
          value={tab.value}
          onClick={() => onChange(tab.value)}
          className="gap-1.5 px-2.5"
        >
          <tab.icon className="h-4 w-4" />
          <span>{tab.label}</span>
        </TabsTrigger>
      ))}
    </TabsList>
  );
}
