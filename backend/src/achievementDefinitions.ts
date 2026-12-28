import { existsSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";

export type AchievementDefinition = {
  id: string;
  name: string;
  statKey: string;
  threshold: number;
  points: number;
  order: number;
  description: string;
};

const defsPath = process.env.ACHIEVEMENT_DEFS_PATH ?? "/achievement-source/AchievementDefs.java";

// How each achievement is earned: the last column of docs/achievement.md, the same text the game menu shows (#105).
const textPath = process.env.ACHIEVEMENT_TEXT_PATH ?? join(dirname(defsPath), "achievement.md");

function parseNumericExpression(expression: string) {
  return Number(
    Function(`return (${expression.replaceAll("L", "").replaceAll("_", "").trim()});`)()
  );
}

function readDescriptions() {
  const descriptions = new Map<string, string>();
  if (!existsSync(textPath)) {
    return descriptions;
  }
  for (const line of readFileSync(textPath, "utf8").split(/\r?\n/)) {
    // | `id` | stat | threshold | points | condition | (the title table has fewer columns)
    const cells = line.startsWith("| `") ? line.split("|").slice(1, -1).map((cell) => cell.trim().replaceAll("`", "")) : [];
    if (cells.length === 5 && cells[4]) {
      descriptions.set(cells[0], cells[4]);
    }
  }
  return descriptions;
}

function parseDefinitions(): AchievementDefinition[] {
  if (!existsSync(defsPath)) {
    return [];
  }

  const source = readFileSync(defsPath, "utf8");
  const matches = source.matchAll(
    /add\(defs,\s*"([^"]+)",\s*"((?:[^"\\]|\\.)+)",\s*"([^"]+)",\s*([^,]+),\s*([^)]+)\);/g
  );

  const descriptions = readDescriptions();
  const definitions: AchievementDefinition[] = [];
  let order = 0;

  for (const match of matches) {
    const [, id, rawName, statKey, thresholdExpr, pointsExpr] = match;
    // Java string escapes such as \" in a name.
    const name = rawName.replace(/\\(.)/g, "$1");
    if (id === "all_achievements") {
      continue;
    }

    const threshold = parseNumericExpression(thresholdExpr);
    // hidden achievements have a flag after the points
    const points = parseNumericExpression(pointsExpr.split(",")[0]);

    definitions.push({
      id,
      name,
      statKey,
      threshold,
      points,
      order: order++,
      description: descriptions.get(id) ?? "조건 설명이 없습니다."
    });
  }

  return definitions;
}

const definitions = parseDefinitions();

export function getAchievementDefinitions() {
  return definitions;
}

export function getAchievementDefinitionMap() {
  return new Map(definitions.map((definition) => [definition.id, definition]));
}
