
import test from "node:test";
import assert from "node:assert";
import { extractCode, isBlocked } from "../src/extract.mjs";

test("japanese code", () => assert.equal(extractCode("認証コードは 524896 です。5分以内に入力してください。"), "524896"));
test("english code", () => assert.equal(extractCode("Your verification code is 123456."), "123456"));
test("code first", () => assert.equal(extractCode("123456 is your code"), "123456"));
test("hyphenated", () => assert.equal(extractCode("コード: 123-456"), "123456"));
test("fullwidth digits", () => assert.equal(extractCode("確認コードは１２３４５６です"), "123456"));
test("bracket brand", () => assert.equal(extractCode("【Example】987654 が認証番号です"), "987654"));
test("bank blocked", () => assert.equal(extractCode("残高は 123456 円です。認証コード 654321"), null));
test("no code", () => assert.equal(extractCode("荷物は明日届きます"), null));
test("year not code", () => assert.equal(extractCode("2026年のコード"), null));
test("blocked check", () => assert.equal(isBlocked("暗証番号を変更しました"), true));
