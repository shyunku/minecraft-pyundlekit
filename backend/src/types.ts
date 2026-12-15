export type MemberLocation = {
  world: string;
  x: number;
  y: number;
  z: number;
};

export type AchievementSummary = {
  unlockedAchievements: number;
  totalAchievements: number;
  completionRate: number;
};

export type AchievementListRecord = {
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

export type AchievementUnlockRecord = {
  memberId: string | null;
  playerName: string;
  unlockedAt: string;
  isFirst: boolean;
  awardedPoints: number;
};

export type AchievementDetailRecord = {
  id: string;
  name: string;
  description: string;
  points: number;
  clearCount: number;
  totalRegisteredMembers: number;
  clearRate: number;
  clearers: AchievementUnlockRecord[];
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
