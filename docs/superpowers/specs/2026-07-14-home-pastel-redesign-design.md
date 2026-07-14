# 홈 화면 파스텔 리디자인 설계

날짜: 2026-07-14
범위: 홈 화면 + 하단바 (다른 화면은 이후 단계)

## 목표

목업(연보라/화이트 파스텔, 필기체 로고, D-day 카드, 5탭 하단바) 느낌으로 홈 화면을 전면 개편한다.
고딕(골드/블랙) 기본 룩을 파스텔 라벤더 룩으로 교체하되, 서버 동적 테마 시스템(StreamerTheme)은 유지한다.

## 확정 사항 (Q&A)

- 범위: 홈 화면 먼저. 하단바는 5탭(홈/알람/테마/스케줄/마이)으로 이번에 변경.
- 테마: 동적 테마 유지. 불필요한 컬러 역할은 삭제 가능.
- 데이터: 다음 방송 카드는 ScheduleRepository 실연동 + 알림 토글은 방송 알림 전역 설정과 실연동.
  한마디/D-DAY/함께한 시작일은 로컬 고정값(HomeDefaults)으로 분리해 추후 서버 연동 지점을 명확히.
- 자산: 로고 PNG·D-DAY 일러스트 PNG는 사용자가 직접 준비. 그때까지 로고는 필기체 폰트 텍스트,
  일러스트는 벡터 placeholder. 파일명 규칙 고정(logo_miya, img_dday_*)해서 드롭인 교체.
- 캐릭터 이미지: 기존처럼 테마 mainImageUrl 사용.

## 색상 토큰 (MiyaColors 기본값 교체)

역할 8개(background/surfaceA/onSurfaceA/surfaceB/onSurfaceB/primary/secondary/neutral)는 유지.

| 역할 | 라이트 | 다크 | 용도 |
|---|---|---|---|
| background | #F7F5FB | #17141F | 화면 배경 |
| surfaceA | #FFFFFF | #221E2E | 카드 배경 |
| onSurfaceA | #3A3444 | #EDE9F5 | 본문 텍스트 |
| surfaceB | #EFEAF8 | #2C2740 | 배지/보조 배경 |
| onSurfaceB | #6B5FA8 | #C5B8EE | 보조 텍스트 |
| primary | #8E7CC3 | #A995DE | 강조 숫자/활성 탭/버튼 |
| secondary | #B9A8E8 | #8E7CC3 | LIVE 배지/포인트 |
| neutral | #A79FB5 | #7A7390 | 비활성/캡션 |

- 미사용 고딕 상수(Color.kt)는 삭제.
- 타이포: 홈은 PretendardTypography 기준. 테마 fontType 시스템은 그대로.

## 홈 화면 구성 (위→아래)

1. 상단 바 — 좌: 로고(임시 필기체 텍스트, 추후 logo_miya 이미지) + 태그라인. 우: 종(→알람 탭), 톱니(→마이 탭).
2. 히어로 — 테마 mainImageUrl 캐릭터 이미지 + 하단 그라데이션 블렌드.
3. 함께한 날 카운터 — "미야와 함께한 N일째" + "YYYY.MM.DD부터 함께했어요". 시작일 로컬 상수(2024.10.25).
4. 미야의 한마디 카드 — 말풍선 스타일, 문구는 로컬 목록에서 날짜(dayOfYear) 로테이션.
5. 다음 방송 카드 — LIVE 배지 + "다음 방송 예정", 오늘/내일/M.D 표기 + 시각 + 제목.
   우측 알약 버튼 = 방송 알림 전역 토글(BroadcastSettingsRepository.setEnabled + BroadcastAlarmScheduler.sync).
   카드 탭 → 스케줄 탭. 예정 방송 없으면 빈 상태 문구.
6. D-DAY 섹션 — 2열 카드(제목/날짜/D-n/일러스트 슬롯). 데이터는 HomeDefaults 로컬 리스트.
7. 하단 여백 (하단바 겹침 고려).

## 하단바 & 내비게이션

- 5탭: 홈(home)/알람(alarm)/테마(gallery)/스케줄(schedule)/마이(profile). 한글 라벨.
- 스타일: 플랫 화이트 바(부양 카드형 제거), 활성 탭 primary 색 + 볼드.
- MainActivity: schedule을 탭으로 승격(하단바 표시 조건에서 제외 삭제), 홈의 "스케줄 보기" 버튼 제거.

## 데이터/파일 구성

- `ui/home/HomeDefaults.kt` — 시작일, 태그라인, 한마디 목록, D-DAY 목록(+일러스트 리소스 매핑),
  다음 방송 선택 순수 함수 `selectNextBroadcast(schedules, now)`.
- `HomeUiState` 확장: nextBroadcast, broadcastAlarmEnabled, quote, ddayItems, meetingStartDate.
- `ui/components/SoftComponents.kt` — SoftCard/알약 버튼/섹션 헤더 (홈 전용 새 스타일, 타 화면은 추후).
- placeholder 벡터: `res/drawable/img_dday_birthday.xml`, `img_dday_live.xml`.
- 테스트: selectNextBroadcast·한마디 로테이션 단위 테스트.
