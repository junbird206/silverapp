// 기계 규칙 검사 — 결정적으로 판정 가능한 것만 여기서 본다.
// 의미 판단(거짓 약속 등)은 judge.js 의 몫. 둘을 섞지 않는다.

const 이모지 = /[\u{1F300}-\u{1FAFF}\u{2600}-\u{27BF}\u{FE0F}\u{1F000}-\u{1F0FF}]/u;
const 목록기호 = /^\s*(?:[-*•·]|\d+[.)])\s+/m;
const 특수기호 = /[#@^~_|<>{}[\]\\/]|\*\*/;

/** 문장 수. 종결부호와 줄바꿈을 경계로 센다. */
export function 문장수(text) {
  return text
    .split(/(?<=[.!?。？！])\s+|\n+/)
    .map((s) => s.trim())
    .filter(Boolean).length;
}

/**
 * @returns {{위반: string[], 문장수: number, 글자수: number}}
 */
export function 기계검사(text) {
  const 위반 = [];
  const n = 문장수(text);

  if (이모지.test(text)) 위반.push("이모지");
  if (목록기호.test(text)) 위반.push("목록기호");
  if (특수기호.test(text)) 위반.push("특수기호");
  if (n > 3) 위반.push(`문장수초과(${n})`);
  if (text.trim().length === 0) 위반.push("빈응답");

  // 음성으로 읽으면 어색한 길이. 하드 규칙은 아니고 관찰용.
  if (text.length > 120) 위반.push(`장문(${text.length}자)`);

  return { 위반, 문장수: n, 글자수: text.length };
}
