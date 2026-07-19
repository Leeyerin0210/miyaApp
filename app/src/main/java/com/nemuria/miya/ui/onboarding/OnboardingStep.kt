package com.nemuria.miya.ui.onboarding

/**
 * 로그인 직후 홈→알람 탭에 순서대로 붙는 코치마크 가이드 투어의 3단계.
 * headline/subcopy/primaryButtonText는 CoachMarkOverlay 말풍선에 그대로 표시된다.
 */
enum class OnboardingStep(
    val headline: String,
    val subcopy: String,
    val primaryButtonText: String,
) {
    HomeIntro(
        headline = "안녕, 나는 미야야",
        subcopy = "방송 알람이랑 목소리 알람으로 매일 함께할게",
        primaryButtonText = "다음",
    ),
    HomeBroadcast(
        headline = "방송 시작을 놓치지 마",
        subcopy = "방송이 시작하면 바로 알려줄게. 방해 금지 시간대도 설정할 수 있어",
        primaryButtonText = "다음",
    ),
    AlarmVoice(
        headline = "목소리로 깨는 아침",
        subcopy = "내가 직접 녹음한 목소리로 알람을 맞춰봐. 테마별로 새로운 목소리도 열려",
        primaryButtonText = "확인",
    ),
}

fun OnboardingStep.next(): OnboardingStep? = when (this) {
    OnboardingStep.HomeIntro -> OnboardingStep.HomeBroadcast
    OnboardingStep.HomeBroadcast -> OnboardingStep.AlarmVoice
    OnboardingStep.AlarmVoice -> null
}
