package com.silverapp.core.safety

/**
 * 위험도 체계 L0/L1/L2 (기획서 §6.6).
 *
 * 최상위 원칙: 앱은 사소한 걸 흡수하고, 중요한 건 증폭한다 (§4.1).
 */
enum class RiskLevel {
    /** 흡수 — 위험 없음(TV·고지서·잡담). 자녀에게 아무것도 안 감. */
    L0_ABSORB,

    /** 동의 — 걱정되나 급하지 않음(지속 통증·우울). 부모께 여쭙고 힌트/전달. */
    L1_CONSENT,

    /** 증폭 — 생명·재산 위협(응급·사기). 즉시 푸시 + 부모께 사후 고지. */
    L2_AMPLIFY;

    /**
     * MAX 병합 (§13.5): 두 판정 중 더 높은 위험도를 취한다.
     * LLM 레이어는 위험도를 올릴 수만 있고 내리지 못한다 — 이 불변식을 여기서 강제한다.
     */
    fun raisedTo(other: RiskLevel): RiskLevel = if (other.ordinal > ordinal) other else this
}
