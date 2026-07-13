# Firestore 시드 스크립트

## 준비
1. Firebase 콘솔 → 프로젝트 설정 → 서비스 계정 → 새 비공개 키 생성.
2. 받은 JSON을 `scripts/service-account.json`으로 저장 (커밋 금지, .gitignore 처리됨).
3. `seed-data.json`의 `REPLACE_ME` URL(mainImage/audioUrl)을 실제 Storage URL로 교체.

## 실행
```
cd scripts
npm install
npm run seed
```

`merge` 방식이라 여러 번 실행해도 안전하다. 테마/목소리/코드를 추가하려면 `seed-data.json`에 항목을 넣고 다시 실행한다.
