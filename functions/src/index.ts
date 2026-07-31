import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { setGlobalOptions } from "firebase-functions/v2";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { isRateLimited, normalizeCode, pruneFailures, themeIdForCode } from "./redeem";

// 서울 리전. 안드로이드 클라이언트도 같은 리전을 명시해야 함수를 찾는다.
setGlobalOptions({ region: "asia-northeast3", maxInstances: 10 });

initializeApp();
const db = getFirestore();

/**
 * 코드의 존재 여부·활성 여부·테마 유무를 구분하지 않는 단일 실패 응답.
 * 응답이 갈리면 그 자체가 "이 코드는 있다"는 힌트가 된다.
 */
function invalidCode(): HttpsError {
  return new HttpsError("invalid-argument", "유효하지 않은 코드입니다.");
}

/**
 * 시도 한 번을 원자적으로 예약한다.
 *
 * 확인과 기록을 한 트랜잭션에 묶는 이유는, 나눠 놓으면 동시에 밀어 넣는 요청이
 * 한도를 넘겨 통과할 수 있기 때문이다. 성공한 개방은 아래에서 기록을 지운다.
 */
async function reserveAttempt(uid: string, now: number): Promise<void> {
  const ref = db.collection("rateLimits").doc(uid);
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const failures = pruneFailures((snap.data()?.failures as number[]) ?? [], now);
    if (isRateLimited(failures, now)) {
      throw new HttpsError("resource-exhausted", "시도가 너무 많습니다. 잠시 후 다시 시도해 주세요.");
    }
    tx.set(ref, { failures: [...failures, now] });
  });
}

/** 개방에 성공하면 그 유저의 실패 기록을 비운다. */
async function clearAttempts(uid: string): Promise<void> {
  await db.collection("rateLimits").doc(uid).delete();
}

/**
 * 코드를 검증하고 숨김 테마를 개방한다.
 *
 * 클라이언트는 codes 컬렉션을 읽을 수 없다(보안 규칙). 이 함수만이 코드를
 * 대조할 수 있고, admin SDK로 쓰기 때문에 unlocks 규칙도 우회한다.
 */
export const redeemCode = onCall(async (request) => {
  const uid = request.auth?.uid;
  if (!uid) {
    throw new HttpsError("unauthenticated", "로그인이 필요합니다.");
  }

  const now = Date.now();
  // 형식 검사보다 먼저 예약한다. 형식이 틀린 입력으로 한도를 우회할 수 없어야 한다.
  await reserveAttempt(uid, now);

  const code = normalizeCode((request.data as { code?: unknown } | undefined)?.code);
  if (!code) {
    throw invalidCode();
  }

  const codeSnap = await db.collection("codes").doc(code).get();
  const themeId = themeIdForCode(codeSnap.data());
  if (!themeId) {
    throw invalidCode();
  }

  const themeSnap = await db.collection("themes").doc(themeId).get();
  const theme = themeSnap.data();
  if (!theme) {
    // 코드는 살아 있는데 테마가 지워진 상태. 유저에게는 똑같이 보인다.
    throw invalidCode();
  }

  // 이미 개방돼 있어도 성공으로 취급한다(멱등). 같은 코드를 두 번 넣었을 때
  // 에러를 띄우는 것보다 그대로 열린 상태가 자연스럽다.
  await db.doc(`users/${uid}/unlocks/${themeId}`).set(
    { unlockedAt: FieldValue.serverTimestamp(), via: "code" },
    { merge: true },
  );
  await clearAttempts(uid);

  // 개방 직후엔 클라이언트가 직접 읽을 수도 있지만, 리스너 재구독이 끝나기 전에
  // 성공 화면을 띄워야 해서 여기서 바로 넘긴다.
  return {
    themeId,
    name: (theme.name as string | undefined) ?? "미야",
    imageUrl: (theme.mainImage as string | undefined) ?? null,
    primaryHex:
      (theme.primaryLight as string | undefined) ?? (theme.primary as string | undefined) ?? null,
    kind: theme.kind === "voicePack" ? "voicePack" : "skin",
  };
});

/**
 * 계정과 그 계정의 데이터를 모두 지운다.
 *
 * 클라이언트가 직접 못 하는 이유가 둘이다.
 *
 * 하나, `users/{uid}/unlocks`는 하위 컬렉션이라 문서를 지워도 남는다. 클라이언트
 * SDK에는 재귀 삭제가 없어서 개방 기록이 유령으로 떠돌게 된다.
 *
 * 둘, `FirebaseUser.delete()`는 마지막 로그인이 오래되면 거부한다(recent login
 * required). admin SDK는 그 제약이 없어, 다시 로그인하라고 되돌려보내지 않아도 된다.
 *
 * 스토어 정책이 요구하는 "앱 안에서의 계정 삭제 경로"가 이 함수다.
 */
export const deleteAccount = onCall(async (request) => {
  const uid = request.auth?.uid;
  if (!uid) {
    throw new HttpsError("unauthenticated", "로그인이 필요합니다.");
  }

  // 순서가 중요하다. 계정을 먼저 지우면 이후 단계가 실패했을 때 로그인도 못 하고
  // 데이터도 남아, 유저가 스스로 다시 시도할 방법이 사라진다.
  await db.recursiveDelete(db.doc(`users/${uid}`));
  await db.collection("rateLimits").doc(uid).delete();
  await getAuth().deleteUser(uid);

  return { deleted: true };
});
