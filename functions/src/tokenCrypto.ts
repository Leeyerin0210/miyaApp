import { createCipheriv, createDecipheriv, randomBytes } from "node:crypto";

const IV_LEN = 12;
const TAG_LEN = 16;

function keyBytes(keyB64: string): Buffer {
  const key = Buffer.from(keyB64, "base64");
  if (key.length !== 32) throw new Error("token key must be 32 bytes (base64)");
  return key;
}

/** AES-256-GCM으로 암호화해 base64(iv|tag|ct)로 돌려준다. */
export function encryptToken(plain: string, keyB64: string): string {
  const iv = randomBytes(IV_LEN);
  const cipher = createCipheriv("aes-256-gcm", keyBytes(keyB64), iv);
  const ct = Buffer.concat([cipher.update(plain, "utf8"), cipher.final()]);
  return Buffer.concat([iv, cipher.getAuthTag(), ct]).toString("base64");
}

/** encryptToken이 만든 값을 푼다. 키가 다르거나 값이 변조되면 던진다. */
export function decryptToken(sealed: string, keyB64: string): string {
  const key = keyBytes(keyB64);
  const buf = Buffer.from(sealed, "base64");
  if (buf.length < IV_LEN + TAG_LEN) throw new Error("sealed token too short");
  const decipher = createDecipheriv("aes-256-gcm", key, buf.subarray(0, IV_LEN));
  decipher.setAuthTag(buf.subarray(IV_LEN, IV_LEN + TAG_LEN));
  return Buffer.concat([decipher.update(buf.subarray(IV_LEN + TAG_LEN)), decipher.final()]).toString("utf8");
}
