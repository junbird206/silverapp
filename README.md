# 실버 보이스 어시스턴트 (SilverApp)

> **어르신에게는 말 편한 친구, 자녀에게는 5초 만의 안심. 조작이 필요 없는 음성 AI.**

기획서: [`docs/실버앱_기획서_v0.4.md`](docs/실버앱_기획서_v0.4.md)

이 리포지토리는 기획서 v0.4의 **Phase 1(친근함)** 착수를 위한 프로젝트 뼈대다. 아키텍처 인터페이스와 도메인 모델을 먼저 세우고, 실제 엔진(STT/LLM/TTS)은 임시 구현(Fake)으로 대체해 두었다.

---

## 빌드 방법

이 프로젝트는 **Android Studio** 로 여는 것을 전제로 한다 (JDK 17 번들 + SDK 관리 + Gradle 래퍼 자동 생성).

1. Android Studio (Ladybug 이상 권장) 로 이 폴더를 연다.
2. 최초 Sync 시 Gradle 래퍼(`gradle-wrapper.jar`)와 `local.properties`(SDK 경로)가 자동 생성된다.
3. `app` 구성으로 Run.

> ⚠️ 현재 개발 머신에는 JDK/SDK/Gradle이 없어 **CLI 빌드 검증은 하지 않았다.** 커맨드라인 빌드를 원하면 JDK 17 + Android SDK 설치 후 `gradle wrapper` 로 래퍼를 생성한다.

### 스택
- Kotlin 2.0.21 + Jetpack Compose (Compose BOM 2024.12.01), Material 3 (§13.1 [결정])
- AGP 8.7.3 / Gradle 8.11.1 / JDK 17 / `minSdk 26`, `targetSdk 35`
- 수동 DI (`di/ServiceLocator`) — Phase 1 이후 Hilt 등으로 교체 가능

---

## 아키텍처 ↔ 기획서 매핑

```
app/src/main/java/com/silverapp/
├── SilverApplication.kt          앱 진입, ServiceLocator 초기화
├── MainActivity.kt               Compose 진입
├── core/
│   ├── voice/                    음성 파이프라인 (§13.2)
│   │   ├── SpeechRecognizer      STT 추상화 — 관대한 입력 침묵 2.5~3초+ (§4.2)
│   │   ├── SpeechSynthesizer     TTS 추상화 — 느리게·따뜻하게 (§13.2)
│   │   ├── VoicePipeline         STT→안전→LLM→TTS + ResponseFillers(§7.2)
│   │   └── DefaultVoicePipeline  Phase 1 핵심 루프 뼈대
│   ├── llm/
│   │   └── LlmClient             LLM 추상화 — 모델명 하드코딩 금지, config 주입 (§13.2)
│   ├── safety/                   위험도 L0/L1/L2 (§6.6, §13.5)
│   │   ├── RiskLevel             raisedTo() 로 MAX 병합 불변식 강제
│   │   ├── RiskClassifier        분류 인터페이스 + 카테고리(§11 A~E)
│   │   ├── RuleBasedRiskClassifier  규칙 레이어 (부록 A 교훈 TODO)
│   │   └── MergingRiskClassifier    LLM은 위험도를 '올리기만' (§13.5)
│   └── memory/
│       └── ConversationMemory    단기 세션 + 장기 요약 (§13.4)
├── domain/persona/               인격 설계 (§7.1)
│   ├── AddressCode               호칭 코드 5종 (아범아/애미야/철수야/선생님/나비야)
│   ├── Persona
│   └── PersonaPromptFactory      ★ 호칭 코드별 시스템 프롬프트 (§15-3, 개발상 최우선)
├── data/
│   └── FakeEngines               STT/LLM/TTS/Memory 임시 구현 — Phase 1에서 교체
├── di/ServiceLocator             수동 DI 조립처
└── ui/
    ├── conversation/             부모 쪽 대화 화면 (§6.1)
    └── theme/                    따뜻한 톤 + 큰 글씨(어르신 가독성)
```

## 지금 동작하는 것 (Fake 기반 데모)
화면 진입 → AI가 먼저 인사(§4.2) → (1.5초 후 STT가 "티비가 안 나와" 발화 시뮬레이션) → 안전 분류 **L0**(부록 A-1 예시) → 응답 지연 마스킹 필러(§7.2) → LLM 뼈대 응답 → 상태 표시. TTS 출력은 Logcat `SilverTTS` 태그로 확인.

## 다음 할 일 (Phase 1)
- [ ] 실제 STT: 안드로이드 `SpeechRecognizer` 연동 (`data/`의 Fake 교체)
- [ ] 실제 TTS: 안드로이드 `TextToSpeech`/클로바 (느리게·따뜻하게)
- [ ] 실제 LLM 클라이언트: 저지연 모델, 모델명은 BuildConfig/원격설정 주입
- [ ] 호칭 코드별 시스템 프롬프트 카피 정련 (§15-3)
- [ ] 대화 종료 시 다음 약속 (§8.1)
- [ ] 홈 위젯 진입 (§12.1 MVP 1순위)

## 안전 회귀 테스트 (Phase 2 착수 시 필수, 부록 A)
- A-1 자모 충돌: "말이 안 나와"(L2) / "잠이 안 와"(L1) / "티비가 안 나와"(L0)
- A-2 짧은 키워드 오탐, A-3 긴 키워드 STT 깨짐 취약성
