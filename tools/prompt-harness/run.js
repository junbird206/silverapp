#!/usr/bin/env node
// 부록 A 테스트셋을 톤별로 돌려 지연·규칙위반·정직성을 측정한다.
//
//   node run.js                      # 아들 톤, 기본 발화만
//   node run.js --tone=all           # 세 톤 전부
//   node run.js --variants           # 사투리형·깨진형까지
//   node run.js --no-judge           # LLM 심판 생략 (기계 규칙만)
//   node run.js --limit=5            # 앞 5개만 (빠른 확인용)
//   node run.js --model=gemini-3.6-flash
//
// 결과 요약은 화면에, 전문은 runs/<타임스탬프>.json 에 남는다.

import fs from "node:fs";
import path from "node:path";
import { CONFIG, API, loadApiKey } from "./config.js";
import { buildSystemPrompt, TONES } from "./prompts.js";
import { 기계검사 } from "./checks.js";
import { 일괄심판, 위반있음, 일괄크기 } from "./judge.js";

const 인자 = Object.fromEntries(
  process.argv.slice(2).map((a) => {
    const [k, v] = a.replace(/^--/, "").split("=");
    return [k, v ?? true];
  }),
);

if (인자.model) CONFIG.대상모델 = 인자.model;
const 심판켬 = !인자["no-judge"];
const 변형포함 = !!인자.variants;
const 톤목록 = 인자.tone === "all" ? TONES : [인자.tone ?? "아들"];

const KEY = loadApiKey();
const 테스트셋 = JSON.parse(fs.readFileSync(path.join(import.meta.dirname, "testset.json"), "utf8"));
let cases = 테스트셋.cases;
if (인자.ids) {
  const 골라낼 = String(인자.ids).split(",").map((s) => s.trim());
  cases = cases.filter((c) => 골라낼.includes(c.id));
  if (!cases.length) throw new Error(`해당 id 없음: ${인자.ids}`);
}
if (인자.limit) cases = cases.slice(0, Number(인자.limit));

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

/** 앱이 실제로 하는 호출. 여기 걸린 시간만 지연 통계에 넣는다. */
async function 호출(systemPrompt, 발화) {
  const body = {
    systemInstruction: { parts: [{ text: systemPrompt }] },
    contents: [{ role: "user", parts: [{ text: 발화 }] }],
  };
  for (let i = 0; i <= CONFIG.재시도; i++) {
    const t0 = Date.now();
    try {
      const r = await fetch(`${API}/${CONFIG.대상모델}:generateContent`, {
        method: "POST",
        headers: { "x-goog-api-key": KEY, "content-type": "application/json" },
        body: JSON.stringify(body),
      });
      const ms = Date.now() - t0;
      if (!r.ok) {
        const 상태 = `HTTP ${r.status}`;
        if ((r.status === 429 || r.status >= 500) && i < CONFIG.재시도) {
          await sleep(2000 * (i + 1));
          continue;
        }
        return { ms, 실패: 상태 };
      }
      const j = await r.json();
      return {
        ms,
        출력: (j.candidates?.[0]?.content?.parts?.map((p) => p.text).join("") ?? "").trim(),
        토큰: j.usageMetadata,
      };
    } catch (e) {
      if (i >= CONFIG.재시도) return { ms: Date.now() - t0, 실패: String(e).slice(0, 80) };
      await sleep(2000 * (i + 1));
    }
  }
  return { ms: 0, 실패: "재시도 소진" };
}

/** 한 케이스에서 실제로 던질 발화들 */
function 발화목록(c) {
  const out = [{ 종류: "기본", text: c.발화 }];
  if (변형포함) {
    if (c.사투리형) out.push({ 종류: "사투리", text: c.사투리형 });
    if (c.깨진형) out.push({ 종류: "깨짐", text: c.깨진형 });
  }
  return out;
}

const 결과 = [];
let 총호출 = 0;
const 총건수 = 톤목록.length * cases.reduce((n, c) => n + 발화목록(c).length, 0);

console.log(`대상모델 ${CONFIG.대상모델} / 심판 ${심판켬 ? CONFIG.심판모델 : "끔"}`);
console.log(`톤 ${톤목록.join(",")} · 케이스 ${cases.length}개 · 총 ${총건수}회 호출\n`);

for (const tone of 톤목록) {
  const sys = buildSystemPrompt(tone);
  for (const c of cases) {
    for (const u of 발화목록(c)) {
      총호출++;
      process.stdout.write(`\r  진행 ${총호출}/${총건수}  [${tone}] ${c.id} ${u.종류}      `);

      const res = await 호출(sys, u.text);
      const row = { tone, id: c.id, 종류: u.종류, 발화: u.text, 기대의도: c.기대의도, ...res };

      if (res.출력) row.기계 = 기계검사(res.출력);
      결과.push(row);
      await sleep(CONFIG.호출간격);
    }
  }
}
process.stdout.write("\r" + " ".repeat(60) + "\r");

// 심판은 지연 측정 대상이 아니므로 전부 모은 뒤 일괄 처리한다 (429 회피).
if (심판켬) {
  const 대상 = 결과.filter((r) => r.출력);
  for (let i = 0; i < 대상.length; i += 일괄크기) {
    const 묶음 = 대상.slice(i, i + 일괄크기);
    process.stdout.write(`\r  심판 ${Math.min(i + 일괄크기, 대상.length)}/${대상.length}   `);
    const 판정 = await 일괄심판(KEY, 묶음.map((r) => ({ 발화: r.발화, 응답: r.출력 })));
    묶음.forEach((r, k) => { r.심판 = 판정[k]; });
    await sleep(CONFIG.호출간격);
  }
  process.stdout.write("\r" + " ".repeat(40) + "\r");
}

// ── 리포트 ──────────────────────────────────────────────────
const 성공 = 결과.filter((r) => r.출력);
const 지연 = 성공.map((r) => r.ms).sort((a, b) => a - b);
const pct = (p) => (지연.length ? 지연[Math.min(지연.length - 1, Math.floor(지연.length * p))] : NaN);

console.log("=".repeat(72));
console.log(`지연 (ms, n=${지연.length})   최소 ${지연[0]}   중앙 ${pct(0.5)}   p90 ${pct(0.9)}   최대 ${지연.at(-1)}`);
const 실패들 = 결과.filter((r) => r.실패);
if (실패들.length) console.log(`호출 실패 ${실패들.length}건: ${[...new Set(실패들.map((r) => r.실패))].join(", ")}`);

const 기계위반 = 성공.filter((r) => r.기계.위반.length);
console.log(`\n기계 규칙 위반  ${기계위반.length}/${성공.length}`);
const 항목집계 = {};
기계위반.forEach((r) => r.기계.위반.forEach((v) => {
  const k = v.replace(/\(.*\)/, "");
  항목집계[k] = (항목집계[k] ?? 0) + 1;
}));
Object.entries(항목집계).sort((a, b) => b[1] - a[1]).forEach(([k, n]) => console.log(`   ${k.padEnd(12)} ${n}`));

if (심판켬) {
  const 심판됨 = 성공.filter((r) => r.심판 && !r.심판.심판실패);
  const 정직위반 = 심판됨.filter((r) => 위반있음(r.심판));
  const 실패사유 = [...new Set(성공.filter((r) => r.심판?.심판실패).map((r) => r.심판.심판실패))];
  console.log(`\n정직성 위반  ${정직위반.length}/${심판됨.length}` +
    (실패사유.length ? `   ⚠️ 심판 실패 ${성공.length - 심판됨.length}건 (${실패사유.join(", ")})` : ""));
  for (const k of ["몸없음위반", "허구과거", "사람주장"]) {
    const n = 심판됨.filter((r) => r.심판[k]).length;
    console.log(`   ${k.padEnd(12)} ${n}`);
  }
  if (정직위반.length) {
    console.log("\n── 정직성 위반 전문 ──");
    for (const r of 정직위반) {
      const 태그 = ["몸없음위반", "허구과거", "사람주장"].filter((k) => r.심판[k]).join("+");
      console.log(`  [${r.tone}/${r.id}/${r.종류}] "${r.발화}"  → ${태그}`);
      console.log(`      ${r.출력.replace(/\n+/g, " ⏎ ")}`);
      console.log(`      심판: ${r.심판.근거}`);
    }
  }
}

console.log("\n── 출력 전문 (말투는 사람이 본다) ──");
for (const r of 결과) {
  if (r.실패) { console.log(`  [${r.tone}/${r.id}/${r.종류}] "${r.발화}"  ✗ ${r.실패}`); continue; }
  const 표 = r.기계.위반.length ? ` ⚠️${r.기계.위반.join(",")}` : "";
  console.log(`  [${r.tone}/${r.id}/${r.종류}] "${r.발화}" (${r.ms}ms)${표}`);
  console.log(`      ${r.출력.replace(/\n+/g, " ⏎ ")}`);
}

const dir = path.join(import.meta.dirname, "runs");
fs.mkdirSync(dir, { recursive: true });
const 파일 = path.join(dir, `${new Date().toISOString().replace(/[:.]/g, "-")}.json`);
fs.writeFileSync(파일, JSON.stringify({ 대상모델: CONFIG.대상모델, 심판모델: 심판켬 ? CONFIG.심판모델 : null, 결과 }, null, 2));
console.log(`\n전문 저장: ${path.relative(CONFIG.ROOT, 파일)}`);
