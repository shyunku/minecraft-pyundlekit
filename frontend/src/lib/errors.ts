import { ApiError } from "../api";

export function errorMessage(error: unknown) {
  return error instanceof Error ? error.message : "요청에 실패했습니다.";
}

export function isUnauthorized(error: unknown) {
  return error instanceof ApiError && error.status === 401;
}
