// 하네스 공통 설정 — 모델명·키를 여기 한 곳에만 둔다.
// (스펙 §4 "모델명 하드코딩 금지" 원칙을 하네스에도 적용)
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");

/** local.properties 에서 키를 읽는다. 사본을 만들지 않는다(유출면 최소화). */
export function loadApiKey() {
  const p = path.join(ROOT, "local.properties");
  if (!fs.existsSync(p)) {
    throw new Error(`local.properties 없음: ${p}\nGEMINI_API_KEY=... 한 줄을 넣어줘.`);
  }
  const m = fs.readFileSync(p, "utf8").match(/^GEMINI_API_KEY=(.+)$/m);
  if (!m) throw new Error("local.properties 에 GEMINI_API_KEY 줄이 없음.");
  return m[1].trim();
}

export const CONFIG = {
  /** 앱이 쓸 후보 모델. 2026-07-31 실측으로 선정 (설계 기록 참고). */
  대상모델: process.env.SILVER_MODEL ?? "gemini-3.5-flash-lite",

  /**
   * 정직성 심판 모델. 대상모델과 **다른 계열**을 쓴다 — 같은 모델이면 같은 맹점을 공유해
   * 자기 위반을 못 본다.
   *
   * 2026-07-31: 처음엔 3.6-flash 를 썼으나 무료 티어 **일일** 요청 한도가 하루 실험으로
   * 소진돼(RequestsPerDayPerProjectPerModel) 3.1-flash-lite 로 교체. 한도가 풀리거나
   * 결제를 붙이면 더 큰 모델로 되돌리는 게 낫다.
   */
  심판모델: process.env.SILVER_JUDGE ?? "gemini-3.1-flash-lite",

  /** 무료 티어 RPM 보호용 호출 간격(ms). */
  호출간격: Number(process.env.SILVER_GAP ?? 1200),

  /** 429/503 재시도 횟수. 무료 티어는 503 이 잦다. */
  재시도: 2,

  ROOT,
};

export const API = "https://generativelanguage.googleapis.com/v1beta/models";
