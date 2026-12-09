import { describe, it, expect } from "vitest";
import { randomBytes } from "node:crypto";
import { encryptToken, decryptToken } from "../src/tokenCrypto.js";

const key = () => randomBytes(32).toString("base64");

describe("tokenCrypto", () => {
  it("암호화한 토큰을 같은 키로 되돌린다", () => {
    const k = key();
    const sealed = encryptToken("access-123", k);
    expect(sealed).not.toContain("access-123");
    expect(decryptToken(sealed, k)).toBe("access-123");
  });

  it("같은 평문도 매번 다른 값으로 암호화한다", () => {
    const k = key();
    expect(encryptToken("a", k)).not.toBe(encryptToken("a", k));
  });

  it("다른 키로는 복호화가 실패한다", () => {
    const sealed = encryptToken("secret", key());
    expect(() => decryptToken(sealed, key())).toThrow();
  });

  it("변조된 값은 복호화가 실패한다", () => {
    const k = key();
    const buf = Buffer.from(encryptToken("secret", k), "base64");
    buf[buf.length - 1] ^= 1;
    expect(() => decryptToken(buf.toString("base64"), k)).toThrow();
  });

  it("키 길이가 32바이트가 아니면 던진다", () => {
    const bad = randomBytes(16).toString("base64");
    expect(() => encryptToken("x", bad)).toThrow();
    expect(() => decryptToken("AAAA", bad)).toThrow();
  });
});
