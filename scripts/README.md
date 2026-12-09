# 운영 스크립트

Firebase를 건드리는 스크립트(`seed-firestore.mjs`, `migrate-voice-packs.mjs`, `seed-dummy-voicepacks.mjs`, `revoke-storage-tokens.mjs`)는
서비스 계정 키가 필요하다. **`extract-schedule-assets.mjs`는 키가 필요 없다** — 로컬
PSD 파일만 읽는다.

## 준비 (Firebase 스크립트에만 해당)
1. Firebase 콘솔에서 **`miya-app-42753`** 프로젝트를 연다 → 프로젝트 설정 → 서비스 계정 → 새 비공개 키 생성.
2. 받은 JSON을 `scripts/service-account.json`으로 저장 (커밋 금지, .gitignore 처리됨).
3. `npm install`

> 이 키는 보안 규칙을 전부 우회한다. 저장소에 들어가면 그 프로젝트 전체가 열린다.

**프로젝트를 반드시 확인할 것.** 콘솔에 프로젝트가 여러 개면 다른 프로젝트의 키를 받기 쉽다.
실제로 그런 적이 있어서 `revoke-storage-tokens.mjs`는 `app/google-services.json`의 프로젝트와
대조해 어긋나면 멈춘다(`--force`로만 넘어간다). 버킷 안에 미야가 쓰지 않는 경로가 보여도 멈춘다.
토큰 폐기는 되돌릴 수 없다.

---

## Firestore 시드 (`npm run seed`)

`seed-data.json`의 `REPLACE_ME` URL(mainImage/audioUrl)을 실제 Storage URL로 교체한 뒤 실행한다.

`merge` 방식이라 여러 번 실행해도 안전하다. 테마/목소리/코드를 추가하려면 `seed-data.json`에 항목을 넣고 다시 실행한다.

---

## 테마·보이스팩 분리 (`npm run migrate-voice-packs`)

테마가 목소리·영상 묶음을 겸하던 데이터를 `voicePacks` 컬렉션으로 옮긴다. 기본은
**미리 보기**라 아무것도 쓰지 않고 바꿀 내용만 출력한다. 확인한 뒤 `--apply`를 붙여 실행한다.

```
npm run migrate-voice-packs            # 미리 보기
npm run migrate-voice-packs -- --apply # 실제로 쓰기
```

보이스팩은 원래 테마와 같은 ID로 만들어지므로 목소리·영상의 `themeId` 값이 그대로
`packId`가 된다. 여러 번 실행해도 이미 옮긴 것은 건너뛴다.

---

## Storage 다운로드 토큰 폐기 (`npm run revoke-tokens`)

**한 번만 돌리는 마이그레이션이다.** 예전 어드민이 `getDownloadURL()`로 발급한
`?token=` URL을 무효화한다. 그 토큰은 storage.rules를 통째로 우회하므로,
살아 있는 동안에는 규칙을 아무리 조여도 유출된 URL이 그대로 동작한다.

```
npm run revoke-tokens:dry    # 무엇이 바뀌는지만 본다
npm run revoke-tokens        # 실제로 폐기한다
```

### 순서를 지켜야 한다

토큰을 먼저 지우면 **옛 앱이 깨진다** — 옛 앱은 인증 없이 토큰 URL을 여는 것
말고는 파일을 받을 방법이 없다.

1. 앱 새 버전 배포 (Storage SDK 다운로드 + Coil 인증 인터셉터)
2. 어드민 배포 (`firebase deploy --only hosting`) — 더 이상 토큰을 발급하지 않는다
3. 규칙 배포 (`firebase deploy --only storage`)
4. **그 다음에** 이 스크립트

강제 업데이트 장치가 없으므로, 옛 버전을 쓰는 유저가 남아 있는 동안 4번을 돌리면
그 유저들의 목소리·이미지가 받아지지 않는다. 배포 후 충분히 기다렸다가 돌린다.

Firestore 문서는 손대지 않아도 된다. 문서에 남은 옛 URL의 `?token=`은 죽은 값이
되지만, 앱은 URL에서 버킷과 경로만 취하고(`getReferenceFromUrl`) Coil 인터셉터는
그 파라미터를 떼어 내므로 그대로 동작한다.

버킷 이름은 `STORAGE_BUCKET` 환경변수로 넘길 수 있다. 없으면 서비스 계정의
`project_id`에서 `<project>.firebasestorage.app`으로 유추한다.

---

## 규칙 점검 (`inspect-deployed-rules.mjs`, `probe-storage-read.mjs`)

둘 다 읽기 전용이다. 에뮬레이터 테스트가 통과하는데 실물에서 막힐 때 쓴다.

```
node inspect-deployed-rules.mjs   # 배포된 규칙 vs 저장소 파일
node probe-storage-read.mjs [uid] # 실제 유저 토큰으로 경로별 허용 여부
```

`probe-storage-read.mjs`는 존재하지 않는 경로도 친다. Storage는 규칙을 먼저 보고
허용이면 404, 거부면 403을 주므로 파일 없이도 판정만 떼어 볼 수 있다.
지금 Storage 규칙은 Firestore를 조회하지 않고 세션만 보므로, 규칙에 있는 경로가
403이면 배포된 규칙이 저장소 파일과 다르다는 뜻이다. 규칙을 배포한 뒤 한 번 돌려 본다.

---

## 스케줄표 이미지 에셋 추출 (`extract-schedule-assets.mjs`)

관리자 웹의 "스케줄표 이미지" 탭(`admin/src/schedule-image/`)이 합성에 쓰는 배경·카드
PNG와 좌표 정보를 PSD에서 뽑아낸다. **서비스 계정 키는 필요 없다** — Firestore·Storage를
전혀 건드리지 않고 로컬 PSD 파일만 읽는다.

**디자인이 바뀔 때만 돌린다.** 관리자 웹은 이 스크립트가 미리 뽑아 둔 정적 PNG를
그대로 읽어 화면에서 합성할 뿐, 실행 중에 PSD를 열지 않는다.

```
node extract-schedule-assets.mjs "C:/경로/미야 스케쥴표.psd"
```

PSD 경로를 첫 인자로 받는다. 배경 1장 + 오버레이 1장 + 요일별 카드(ON/OFF) 14장 +
영수증 1장, 이렇게 PNG 17장과 카드 위치·글자 색상·폰트 크기를 담은 `positions.json`을
`admin/src/schedule-image/assets/`에 쓴다.

레이어 이름이나 구조가 바뀌어 찾는 레이어가 없거나 여러 개 걸리면, 무엇이 문제인지
짚어 주는 에러를 내고 바로 멈춘다. 배경 그레이디언트가 회전돼 있으면(이 스크립트는
가로 방향 그레이디언트만 계산할 줄 안다) 역시 멈춘다 — 조용히 틀린 그림을 만드는
대신 사람이 보게 한다.

**산출물은 생성물이다.** `admin/src/schedule-image/assets/`의 PNG를 손으로 고치지
말 것. 디자인을 바꾸려면 PSD를 고친 뒤 이 스크립트를 다시 돌린다.

**원본 PSD는 저장소에 없다.** 36MB짜리라 커밋하지 않았고, 미야가 로컬에 들고 있다
(작성 시점 기준 `C:/Users/user/Downloads/미야 스케쥴표.psd`). 즉 PSD를 가진 사람만
에셋을 다시 뽑을 수 있다. 파일을 잃으면 지금 커밋된 PNG로 되돌아갈 방법이 없으므로
별도로 보관해 둘 것.

---

## 방송 시작 푸시 테스트 전송 (`send-test-live.mjs`)

운영 함수가 보내는 것과 같은 data-only 메시지를 `miya_live` 토픽으로 직접 보낸다.
**실제 프로젝트에 보내면 토픽을 구독한 모든 기기에 알림이 간다.** 먼저 `--dry-run`으로
메시지만 확인한다(전송도 자격 증명 읽기도 하지 않는다).

실제 전송은 `--yes`가 있어야 한다. `--yes` 없이 실행하면 자격 증명을 읽어 보낼 프로젝트
(`project_id`)·토픽·메시지를 출력하고, 보내지 않은 채 0이 아닌 코드로 끝난다. 프로젝트가
맞는지 보고 같은 인자에 `--yes`를 붙여 다시 실행한다.

```
node send-test-live.mjs --dry-run
node send-test-live.mjs --scheduled true --title "게임 방송"        # 보낼 내용만 보여 주고 멈춤
node send-test-live.mjs --scheduled true --title "게임 방송" --yes  # 실제 전송
node send-test-live.mjs --ago-min 12 --yes   # openedAt을 12분 전으로: 10분 신선도 규칙 확인
node send-test-live.mjs --key my-key --yes   # liveKey 고정: 중복 억제 확인
```

값을 받는 인자(`--title`, `--key`, `--scheduled`, `--ago-min`) 뒤에 값이 없거나 값이 `--`로
시작하면 거절한다. `--title --dry-run`처럼 써서 `--dry-run`이 제목으로 먹히는 일을 막는다.
`--ago-min`은 빈 값도 거절한다.

`liveKey`는 `--key`가 없으면 매번 `test-<현재 ms>`로 새로 만든다. 자격 증명은 다른
Firebase 스크립트와 같다.
