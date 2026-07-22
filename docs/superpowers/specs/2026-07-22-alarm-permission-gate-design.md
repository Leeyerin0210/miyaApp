# 알람 권한 게이트

작성일: 2026-07-22

## 배경

알람이 제때 울리려면 세 가지 권한이 필요하다.

| 권한 | 없으면 |
|---|---|
| `POST_NOTIFICATIONS` | 포그라운드 서비스 알림을 띄울 수 없다 |
| `SCHEDULE_EXACT_ALARM` | 알람이 정확한 시각에 울리지 않는다 |
| `USE_FULL_SCREEN_INTENT` | 잠금화면 위 알람 화면이 뜨지 않는다 |

셋을 확인하는 `hasAllAlarmPermissions()`는 이미 있다(`AlarmPermissionDialog.kt:44`). 문제는 그 결과를 **강제하지 않는다**는 점이다.

현재 흐름의 결함 두 가지:

**1. 권한 안내가 안내로 끝난다.** 온보딩 마지막에 뜨는 `AlarmPermissionDialog`에는 "나중에" 버튼이 있고, 누르면 `completeOnboarding()`이 호출되어 다시는 묻지 않는다(`MainActivity.kt:228-233`). 권한 없이도 앱을 계속 쓸 수 있고, 유저는 알람이 왜 안 울리는지 모른다. 알람 앱이 핵심 약속을 못 지키는 상태로 도는 셈이다.

더 나쁜 것은 같은 블록의 `ON_RESUME` 관찰자다(`MainActivity.kt:217-226`). 유저가 설정 화면에 다녀오면 **권한을 허용했는지 따지지 않고** 다이얼로그를 닫고 온보딩을 완료 처리한다. 설정에서 아무것도 안 하고 그냥 돌아와도 안내는 영영 사라진다.

**2. 알람 탭이 유저를 설정 화면으로 튕겨낸다.** `AlarmScreen.kt:94-105`는 화면에 진입할 때마다 전체화면 인텐트 권한을 검사하고, 없으면 **아무 설명 없이** `startActivity`로 시스템 설정을 연다. 맥락 없이 화면이 바뀌므로 유저는 무슨 일이 일어났는지 알 수 없고, 탭에 들어올 때마다 반복된다.

## 결정 사항

1. **권한이 없으면 앱 본체에 접근할 수 없다.** 안내가 아니라 차단이다.
2. **게이트는 로그인 이후에 선다.** 로그인·이메일 인증 화면은 예외다.
3. **배터리 최적화 예외는 다루지 않는다.**

## 설계

### 게이트 위치

로그인을 마치고 홈에 진입하기 전에 선다. `MainActivity`의 화면 전환에서 `login`·`email_auth`가 아닌 목적지로 갈 때, 권한이 모자라면 게이트가 다른 모든 화면을 덮는다.

앱이 무엇인지 모르는 상태에서 알람 권한부터 요구하면 거부율만 올라간다. 그래서 로그인 앞이 아니라 뒤에 둔다.

### 화면

닫을 수 없는 전체화면이다. "나중에"가 없다.

```
알람이 제때 울리려면 세 가지가 필요합니다

  ✓ 알림 표시                    허용됨
  ✗ 정확한 알람                  [허용하기]
  ✗ 잠금화면 위 전체화면          [허용하기]

  ─────────────────────────────
  앱 설정 열기
```

허용된 항목도 숨기지 않고 체크 표시로 남긴다. 무엇이 남았는지 한눈에 보이게 하기 위해서다.

### 권한별 요청 방법

| 권한 | 요청 | 적용 버전 |
|---|---|---|
| `POST_NOTIFICATIONS` | 런타임 권한 요청 (`ActivityResultContracts.RequestPermission`) | API 33+ |
| `SCHEDULE_EXACT_ALARM` | `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM` | API 31+ |
| `USE_FULL_SCREEN_INTENT` | `Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT` | API 34+ |

해당 버전 미만에서는 항상 허용된 것으로 취급한다. `hasAllAlarmPermissions()`가 이미 그렇게 동작한다.

### 재검사

`ON_RESUME` 생명주기 관찰자로 다시 확인한다. 유저가 시스템 설정에서 돌아오면 목록이 갱신되고, 셋이 모두 허용되면 게이트가 사라져 원래 화면으로 진입한다.

### "다시 묻지 않음"에 갇히지 않게

`POST_NOTIFICATIONS`를 영구 거부하면 런타임 권한 요청은 시스템 다이얼로그를 띄우지 않고 즉시 거부로 끝난다. 이 상태에서 게이트가 런타임 요청만 제공하면 **유저는 앱을 영영 쓸 수 없다.**

그래서 하단에 **앱 설정 열기**(`ACTION_APPLICATION_DETAILS_SETTINGS`)를 항상 노출한다. 어떤 경우에도 유저가 직접 권한을 켤 경로가 남아 있어야 한다.

### 정리되는 코드

- `AlarmPermissionDialog` → `AlarmPermissionGate`로 교체. `hasAllAlarmPermissions()`는 그대로 살려 게이트 파일로 옮긴다
- `MainActivity`의 `showPermissionDialog` 상태와 관련 분기 제거(`MainActivity.kt:111`, `:215-234`). 게이트는 권한 상태에서 직접 파생되므로 별도 플래그가 필요 없다. 위에서 지적한 `ON_RESUME` 조기 완료 처리도 함께 사라진다
- `AlarmScreen.kt:94-105`의 무단 설정 화면 이동 제거
- 온보딩 코치마크는 그대로 둔다. 마지막 단계에서 다이얼로그를 띄우는 대신, 권한이 모자라면 게이트가 자연히 나타난다

`onboarding_completed` 플래그는 코치마크 투어 용도로 계속 쓴다. 권한과는 분리한다 — 권한은 "한 번 봤으면 끝"이 아니라 매번 확인해야 하는 상태이기 때문이다.

## 테스트

권한 API는 전부 Android 프레임워크라 JVM 단위 테스트로 다룰 수 없다. 상태 판정 로직만 분리해 테스트한다.

`hasAllAlarmPermissions()`를 세 개의 불리언을 받는 순수 함수로 쪼갠다.

```kotlin
data class AlarmPermissionState(
    val notification: Boolean,
    val exactAlarm: Boolean,
    val fullScreenIntent: Boolean,
) {
    val allGranted: Boolean get() = notification && exactAlarm && fullScreenIntent
}
```

프레임워크를 읽어 이 값을 만드는 부분은 얇게 두고, `allGranted` 판정과 "게이트를 보여야 하는가"(권한 부족 + 로그인 화면이 아님)를 테스트한다.

게이트 표시·설정 이동·재검사는 실기기로 확인한다.

## 범위 밖

- **배터리 최적화 예외.** 정확한 알람 권한이 있으면 대부분 기기에서 충분하고, 제조사별 화이트리스트 안내는 별개 문제다. 게이트에 섞으면 화면만 복잡해진다.
- **권한 거부 통계 수집.**
