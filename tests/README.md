# Firestore 보안 규칙 테스트

`firestore.rules`가 숨김 테마를 실제로 가리는지 검증한다. 규칙은 한 줄만 틀려도 조용히 열리거나
조용히 앱을 망가뜨려서, 규칙을 손댔다면 이 테스트를 반드시 돌려야 한다.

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

`rules.test.mjs`의 22개 케이스가 다음을 지킨다.

- `themes` 전체 목록 조회는 거부되고, `unlockMethod == "free"`로 좁힌 조회만 통과한다
- 코드 전용 테마 문서는 개방한 유저에게만 열린다
- `codes`는 로그인 유저도 읽을 수 없다 (문서 ID가 코드 자체라 목록 조회가 곧 전량 유출이다)
- **코드 전용 테마를 스스로 개방하는 쓰기가 막힌다** — 이 설계가 성립하는지를 판정하는 케이스다
- 한 번 생긴 개방 기록은 고칠 수도 지울 수도 없다
- 미개방 테마의 목소리·영상이 읽히지 않는다
