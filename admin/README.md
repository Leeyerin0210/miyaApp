# 미야 관리자 웹

Firestore(`themes`/`voices`/`schedules`/`ddays`) 데이터를 관리하는 내부 도구.

## 최초 설정 (1회, 직접 해야 함)

1. **Firebase Console → 프로젝트 설정(miya-app-42753) → 일반 → 앱 추가 → 웹** 으로 Web 앱을 등록하고,
   발급되는 `firebaseConfig` 값을 복사한다.
2. `admin/.env.local` 파일을 만들고(`admin/.env.example` 참고), 1번에서 받은 값을 채운다. 이 파일은
   `.gitignore`에 걸려 있어 커밋되지 않는다.

   값을 잊었거나 새 컴퓨터에서 다시 만들 때는 콘솔을 뒤질 필요 없이 CLI로 뽑을 수 있다:

   ```bash
   firebase apps:sdkconfig WEB
   ```

   **이 파일이 없으면 빌드가 실패한다.** 예전에는 조용히 통과해서 배포된 뒤에야
   `auth/invalid-api-key`로 흰 화면이 떴는데, 지금은 `vite.config.ts`가 빌드 시점에 막는다.
   Windows에서 파일을 만들 때는 BOM 없이 저장해야 한다 — BOM이 붙으면 첫 줄 키 이름이 깨져서
   값이 없는 것으로 읽힌다.
3. **Firebase Console → Firestore Database → `admins` 컬렉션**에 문서를 하나 만든다. 문서 ID는 관리자로
   쓸 계정의 Firebase Auth UID(Authentication 탭에서 확인 가능), 필드는 없어도 된다(빈 문서).
4. **Firebase CLI 설치 및 로그인** — 터미널(레포 아무 위치나 상관없음)에서:

   ```bash
   npm install -g firebase-tools
   ```

   이건 "Firebase 프로젝트에 뭔가를 배포/설정하는 명령줄 도구"를 내 컴퓨터에 한 번 설치하는 것. `-g`는
   전역 설치라 이 레포뿐 아니라 어디서든 `firebase` 명령을 쓸 수 있게 됨(한 번만 하면 됨, 다음부턴 안 해도
   됨). 끝나면:

   ```bash
   firebase login
   ```

   이 명령을 실행하면 **브라우저 창이 자동으로 열리면서 구글 로그인 화면**이 뜬다. 이때 반드시
   `miya-app-42753` Firebase 프로젝트의 소유자/편집자 권한이 있는 구글 계정으로 로그인해야 한다(보통
   지금 이 앱을 만들 때 쓴 계정). 로그인 완료하면 브라우저에 "성공" 메시지가 뜨고, 터미널로 돌아오면
   `✔ Success! Logged in as ...` 같은 문구가 보인다.

   잘 됐는지 확인하고 싶으면:

   ```bash
   firebase projects:list
   ```

   목록에 `miya-app-42753`이 보이면 정상이다.

5. **보안 규칙 + 호스팅 배포** — 레포 **루트 폴더**(이 README가 있는 `admin/`이 아니라 그 한 단계
   위, `firebase.json`이 있는 곳)에서 순서대로 실행:

   ```bash
   firebase deploy --only firestore:rules,storage
   ```

   (Storage는 Firestore와 달리 `:rules` 접미사를 붙이면 안 된다 — 여러 버킷을 쓸 때 구분하는 "타겟
   이름"으로 오해해서 `Could not find rules for the following storage targets: rules` 에러가 난다.
   버킷이 하나뿐이면 그냥 `storage`라고만 쓰면 `storage.rules` 전체가 배포된다.)

   이 명령은 이 레포에 있는 `firestore.rules`, `storage.rules` 파일 내용을 실제 Firebase 프로젝트에
   적용(업로드)한다. 지금까지는 이 프로젝트에 규칙 파일 자체가 없었으니(콘솔에서 손대지 않았다면
   기본값 상태), 이 명령을 실행해야 비로소 "관리자만 쓰기 가능" 규칙이 실제로 걸린다. 실행하면
   터미널에 `✔ Deploy complete!`가 뜬다.

   ```bash
   firebase hosting:sites:create miya-admin
   ```

   Firebase Hosting에 관리자 웹 전용 사이트(도메인)를 하나 새로 만드는 명령. **딱 한 번만** 실행하면
   되고, 이미 만들어져 있으면 이 명령은 에러를 내는데 그건 무시해도 된다(이미 있다는 뜻이라
   재실행할 필요 없음). 성공하면 `https://miya-admin.web.app` 같은 URL이 발급된다 — 이게 앞으로
   관리자 웹에 접속할 주소.

   ```bash
   cd admin && npm run build && cd ..
   ```

   관리자 웹 코드를 실제로 배포 가능한 정적 파일(`admin/dist` 폴더)로 빌드하는 단계. 화면을 하나
   바꿀 때마다 배포 전에 이 명령을 다시 실행해야 최신 내용이 반영된다.

   ```bash
   firebase deploy --only hosting:miya-admin
   ```

   방금 빌드한 `admin/dist` 폴더를 4번에서 만든 `miya-admin` 사이트에 업로드하는 마지막 단계. 이게
   끝나면 `https://miya-admin.web.app` 주소로 접속했을 때 실제 로그인 화면이 뜨는 걸 볼 수 있다.

   **로그인은 Google 계정으로 한다**(2026-12-12부터). Firestore `admins/{uid}`에 문서가 있는 계정만
   콘솔에 들어간다. 관리자가 아닌 구글 계정으로 로그인하면 그 계정을 Firebase Auth에서 바로 지우고
   "관리자로 등록된 계정이 아닙니다"를 띄운다 — 모르는 사람의 이메일이 쌓이지 않게 하려는 것이다
   (`src/auth/adminAccess.ts`).

   **새 관리자를 넣기는 아직 번거롭다.** 관리자가 아니면 로그인하자마자 계정이 지워져서 그 사람의
   uid를 미리 알 수 없다. 넣어야 하면 `adminAccess`가 잠시 'signOut'을 돌려주게 바꿔 배포하고, 그 사람이
   로그인해 생긴 uid로 Firestore에 `admins/{uid}`를 만든 뒤 되돌린다. Google 공급자와 승인 도메인
   (`miya-admin.web.app`, `miya-admin.firebaseapp.com`)은 콘솔 Authentication에서 켜 둔다.

   **정리하면**: 4번은 "내 컴퓨터에 배포 도구 설치 + 구글 로그인"이고, 5번은 "그 도구로 실제
   Firebase 프로젝트에 규칙·사이트·코드를 순서대로 올리는 것" — 5번의 4개 명령은 위에서 아래로
   순서대로 실행하면 된다. `hosting:sites:create`는 최초 1회, 나머지 3개는 코드를 바꿀 때마다
   다시 실행하는 명령이다.

6. **작업 중 테마** — 테마 편집 화면의 **공개 상태**를 "작업 중"으로 두면 앱 갤러리에 나오지
   않는다. 표지와 목소리를 채우는 동안 쓰는 것이다. **서버가 가리는 것은 아니다** — 로그인한 앱은
   테마를 전부 받아 오고, 그중 작업 중인 것을 화면에서 거른다. 비밀로 해야 할 것을 맡기면 안 된다.

   (예전에 있던 Cloud Functions 배포와 테마 문서 정규화 단계는 코드 전용 한정 테마를 위한
   것이었다. 한정 테마를 걷어내면서 둘 다 필요 없어졌다.)

### 배포 순서가 중요하다

규칙과 앱은 짝이 맞아야 한다. 지금 앱은 테마를 좁히지 않고 통째로 조회하므로, 옛 규칙
(`unlockMethod == "free"`로 좁힌 조회만 허용)이 올라가 있으면 **갤러리가 빈 화면이 된다.**
순서는 `규칙 배포 → 앱 배포`다. 새 규칙은 옛 앱의 좁힌 조회도 받아들이므로, 이 순서로는 어느
쪽도 깨지지 않는다.

## 로컬 개발

```bash
cd admin
npm install
npm run dev
```
