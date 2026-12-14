export type MemberRecord = {
  id: number;
  playerName: string;
  commandTarget: string;
  xuid: string | null;
  isRegistered: boolean;
  isAdmin: boolean;
  isOnline: boolean;
  score: number;
  scoreRank: number | null;
  currentLocation: MemberLocation | null;
  authCode: string | null;
  createdAt: string;
  updatedAt: string;
  registeredAt: string | null;
  lastJoinedAt: string | null;
};

export type MemberLocation = {
  world: string;
  x: number;
  y: number;
  z: number;
};

export type MemberDetail = MemberRecord & {
  nickname: string | null;
  health: number | null;
  foodLevel: number | null;
  initialSpawnLocation: MemberLocation | null;
};

export type MemberSummary = {
  totalMembers: number;
  registeredMembers: number;
  unregisteredMembers: number;
  codePendingMembers: number;
  onlineMembers: number;
  totalOnlineMembers: number;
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
};

export type AchievementOverview = {
  summary: AchievementSummary;
  items: AchievementListItem[];
};

export type AchievementUnlocker = {
  memberId: number | null;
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
  memberId: number;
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
  memberId: number;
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

export type SystemMemoryStatus = {
  usedBytes: number;
  totalBytes: number;
  usageRate: number;
};

export type SystemStatus = {
  memory: SystemMemoryStatus;
  services: {
    backend: boolean;
    minecraft: boolean;
  };
  updatedAt: string;
};
