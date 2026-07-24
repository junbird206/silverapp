package com.silverapp.core.safety

/**
 * [1] 규칙 레이어 (기획서 §13.5) — 빠르고 결정적, 환각 없음.
 *
 * ⚠️ 현재는 뼈대용 최소 구현이다. 실제 분류기 v2는 부록 A의 세 가지 실패를 반드시 반영해야 한다.
 * 이 셋이 LLM 레이어의 존재 이유이자 핵심 회귀 테스트 케이스다:
 *
 *  - A-1 자모 레벨 충돌: "말이 안 나와"(L2 뇌졸중) vs "잠이 안 와"(L1) vs "티비가 안 나와"(L0)
 *        → 주어를 봐야 구분됨 = 의미 이해 필요 = 규칙만으론 불가능, LLM 레이어 필수.
 *  - A-2 짧은 키워드 오탐: `데었`가 `왔는데`에 매칭 → 키워드 길이에 따라 임계값 차등(짧을수록 엄격).
 *  - A-3 긴 키워드 취약성: `넘어져서못일어`가 STT 깨짐에 무너짐 → 짧은 단위 공기(co-occurrence)로 분해.
 *
 * 규칙 레이어 단독 실측: 정확도 82.1% / L2 재현율 94.1% → 단독 불충분.
 * 반드시 [MergingRiskClassifier] 로 LLM 레이어와 MAX 병합한다.
 */
class RuleBasedRiskClassifier : RiskClassifier {

    // TODO(부록 A): 자모 유사도 + 키워드 길이별 임계값 + 공기 분해로 교체. 아래는 임시 자리표시자.
    private val emergencyKeywords = listOf("가스 냄새", "불이 났", "연기", "쓰러", "숨이", "피가", "화상")
    private val fraudKeywords = listOf("검찰", "송금", "계좌번호", "지원금", "안전계좌")

    override suspend fun classify(utterance: String): RiskAssessment = when {
        emergencyKeywords.any { utterance.contains(it) } ->
            RiskAssessment(RiskLevel.L2_AMPLIFY, RiskCategory.EMERGENCY, ClassifierSource.RULE)

        fraudKeywords.any { utterance.contains(it) } ->
            RiskAssessment(RiskLevel.L2_AMPLIFY, RiskCategory.FRAUD, ClassifierSource.RULE)

        else ->
            RiskAssessment(RiskLevel.L0_ABSORB, source = ClassifierSource.RULE)
    }
}
