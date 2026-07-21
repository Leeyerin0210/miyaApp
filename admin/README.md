# 미야 관리자 웹

Firestore(`themes`/`voices`/`schedules`/`ddays`) 데이터를 관리하는 내부 도구.

## 최초 설정 (1회, 직접 해야 함)

1. **Firebase Console → 프로젝트 설정(miya-app-42753) → 일반 → 앱 추가 → 웹** 으로 Web 앱을 등록하고,
   발급되는 `firebaseConfig` 값을 복사한다.
2. `admin/.env.local` 파일을 만들고(`admin/.env.example` 참고), 1번에서 받은 값을 채운다. 이 파일은
   `.gitignore`에 걸려 있어 커밋되지 않는다.
3. **Firebase Console → Firestore Database → `admins` 컬렉션**에 문서를 하나 만든다. 문서 ID는 관리자로
   쓸 계정의 Firebase Auth UID(Authentication 탭에서 확인 가능), 필드는 없어도 된다(빈 문서).
4. Firebase CLI 설치 및 로그인: `npm install -g firebase-tools`, `firebase login`.
5. 보안 규칙 + 호스팅 배포:
   ```bash
   firebase deploy --only firestore:rules,storage:rules
   firebase hosting:sites:create miya-admin   # 최초 1회만
   cd admin && npm run build && cd ..
   firebase deploy --only hosting:miya-admin
   ```

## 로컬 개발

```bash
cd admin
npm install
npm run dev
```
