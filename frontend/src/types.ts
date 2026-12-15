export type MemberLocation = {
  world: string | null;
  x: number;
  y: number;
  z: number;
  updatedAt?: string;
};

export type RosterMember = {
  uuid: string;
  name: string;
  displayName: string | null;
  whitelisted: boolean;
  operator: boolean;
  firstJoinedAt: string | null;
  lastJoinedAt: string | null;
  lastQuitAt: string | null;
  score: number;
  unlockedAchievements: number;
  online: boolean;
  location: MemberLocation | null;
  health: number | null;
  foodLevel: number | null;
};

export type RosterMemberDetail = RosterMember & {
  initialSpawn: MemberLocation | null;
  stats: Record<string, number>;
};

export type RankingItem = RosterMember & { rank: number };

export type OnlinePlayer = {
  uuid: string;
  name: string;
  displayName: string | null;
  world: string | null;
  x: number | null;
  y: number | null;
  z: number | null;
};

export type ServerStatus = {
  online: boolean;
  tps: number | null;
  minecraftMemoryBytes: number | null;
  minecraftMaxMemoryBytes: number | null;
  hostMemory: { totalBytes: number; availableBytes: number } | null;
  updatedAt: string;
};

export type BackupItem = {
  file: string;
  kind: "hourly" | "daily" | "manual";
  sizeBytes: number;
  createdAt: string;
};

export type BackupList = {
  items: BackupItem[];
  running: boolean;
  available: boolean;
};

export type DashboardData = {
  status: ServerStatus;
  onlineCount: number;
  memberCount: number;
  online: OnlinePlayer[];
  latestBackup: BackupItem | null;
  logs: ServerLogPage;
};

export type ServerState = {
  difficulty: "peaceful" | "easy" | "normal" | "hard";
  booleanGamerules: Record<string, boolean>;
  integerGamerules: Record<string, number>;
  unsupportedGamerules: string[];
  updatedAt: string;
};

export type ServerLogLine = {
  index: number;
  text: string;
};

export type ServerLogPage = {
  items: ServerLogLine[];
  total: number;
  nextBefore: number | null;
};

export type AchievementSummary = {
  unlockedAchievements: number;
  totalAchievements: number;
  completionRate: number;
};

export type AchievementListItem = {
  id: string;
  name: string;
  description: string;
  points: number;
  clearCount: number;
  totalRegisteredMembers: number;
  clearRate: number;
  order: number;
  clearers: Array<{ memberId: string | null; playerName: string }>;
  icon: string | null;
  tier: number;
};

export type AchievementOverview = {
  summary: AchievementSummary;
  items: AchievementListItem[];
};

export type AchievementUnlocker = {
  memberId: string | null;
  playerName: string;
  unlockedAt: string;
  isFirst: boolean;
  awardedPoints: number;
};

export type AchievementDetailData = {
  id: string;
  name: string;
  description: string;
  points: number;
  clearCount: number;
  totalRegisteredMembers: number;
  clearRate: number;
  clearers: AchievementUnlocker[];
};

export type MemberAchievementItem = {
  achievementId: string;
  achievementName: string;
  unlockedAt: string;
  isFirst: boolean;
};

export type MemberAchievementOverview = {
  memberId: string;
  memberName: string;
  summary: AchievementSummary;
  items: MemberAchievementItem[];
};

export type MemberStatisticsItem = {
  key: string;
  label: string;
  value: number | boolean;
  format: "count" | "distance" | "duration" | "score" | "boolean" | "plain";
};

export type MemberStatisticsCategory = {
  id: string;
  title: string;
  items: MemberStatisticsItem[];
};

export type MemberStatisticsOverview = {
  memberId: string;
  memberName: string;
  summary: {
    totalScore: number;
    achievementScore: number;
    activityScore: number;
    unlockedAchievements: number;
    totalAchievements: number;
    completionRate: number;
  };
  categories: MemberStatisticsCategory[];
};

export type TradeItem = { id: string; n: number; name?: string; ench?: boolean; icon: string | null };

export type TradeLogItem = {
  id: number;
  kind: "direct" | "market";
  at: number;
  a: { uuid: string; name: string; items: TradeItem[] };
  b: { uuid: string | null; name: string | null; items: TradeItem[] };
  result: "pending" | "done" | "failed";
  reason: string | null;
  location: string | null;
};

export type MemberReputation = {
  score: number;
  up: number;
  down: number;
  recent: Array<{ at: number; voter: string; voterName: string; value: number }>;
};
