# Firestore·Storage 보안 규칙 테스트

`firestore.rules`와 `storage.rules`가 의도대로 열고 닫는지 검증한다. 규칙은 한 줄만 틀려도 조용히
열리거나 조용히 앱을 망가뜨려서, 규칙을 손댔다면 이 테스트를 반드시 돌려야 한다.

## 실행

```bash
cd tests
npm install     # 최초 1회
npm test
```

Firestore 에뮬레이터를 띄우고 테스트를 돌린 뒤 알아서 내린다. 실제 Firebase 프로젝트에는 닿지
않으므로 로그인도 자격증명도 필요 없다.

## Java가 필요하다

에뮬레이터는 Java로 돌아간다. `java`를 찾지 못한다는 에러가 나면 Android Studio에 딸려 오는 JDK를
PATH에 얹으면 된다.

```powershell
# Windows PowerShell
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
npm test
```

```bash
# macOS / Linux
export PATH="$JAVA_HOME/bin:$PATH"
npm test
```

## 무엇을 고정하고 있나

규칙이 지키는 것은 두 가지다 — **읽기에는 세션이 필요하고, 쓰기는 관리자만 한다.**

- `rules.test.mjs` (21개)
  - `themes`·`voices`·`videos`는 로그인한 유저에게 전부 열리고, 비인증에게는 닫힌다
  - **`draft` 테마도 서버는 가리지 않는다** — 앱이 거르는 표시일 뿐이라는 사실을 못박아, 감춰야
    할 것을 draft에 맡기는 일을 막는다
  - 걷어낸 한정 테마 계층(`codes`·`rateLimits`·`users`·`unlocks`)은 관리자를 포함해 아무도 읽거나
    쓰지 못한다. 규칙에서 지웠을 뿐 옛 데이터는 남아 있을 수 있어서다
- `storage-rules.test.mjs` (13개) — 파일 읽기는 로그인 여부 하나로 정해지고, 규칙에 적지 않은
  경로는 관리자도 못 연다
- `admin-access.test.mjs` (4개) — 관리자 웹의 `orderBy('order')` 전체 조회가 통과한다.
  `npm test`에 들어 있지 않아 따로 돌린다

한정 테마가 있던 시절(~2026-12-02)에는 Storage 규칙이 Firestore를 짚어 판정했고, 에뮬레이터가
실물의 조회 한도(두 번)를 재현하지 않아 "여기가 통과해도 실물에서 막힐 수 있다"는 경고가 붙어
있었다. 지금 규칙은 Firestore를 짚지 않으므로 그 차이가 없다.
