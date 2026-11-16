const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const vm = require("node:vm");
const source = fs.readFileSync(path.join(__dirname, "../src/lib/evidence-time.ts"), "utf8");
const output = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText;
const context = { exports: {} };
vm.runInNewContext(output, context);
const { findEvidenceStart } = context.exports;

test("short acknowledgement at zero must not match a later full quote", () => {
  assert.equal(findEvidenceStart("네 일정 확정하겠습니다", [
    { text: "네", startMs: 0 }, { text: "네 일정 확정하겠습니다", startMs: 65000 },
  ]), 65000);
});
test("quotes spanning utterances use the first matching utterance", () => {
  assert.equal(findEvidenceStart("디자인은 확정하고 구현은 내일", [
    { text: "디자인은 확정하고", startMs: 12000 }, { text: "구현은 내일", startMs: 15000 },
  ]), 12000);
});
test("unknown or invalid timestamps never fabricate zero", () => {
  for (const startMs of [undefined, null, -1, NaN]) {
    assert.equal(findEvidenceStart("확정", [{ text: "확정", startMs }]), null);
  }
  assert.equal(findEvidenceStart("확정", [{ text: "다른 발언", startMs: 0 }]), null);
  assert.equal(findEvidenceStart("확정", [{ text: "확정", startMs: 0 }]), 0);
});

test("a long utterance uses stored word timestamps for the actual phrase", () => {
  assert.equal(findEvidenceStart("마감은 내일", [{ text: "안녕하세요 마감은 내일", startMs: 0,
    words: [{ text: "안녕하세요", startMs: 0 }, { text: "마감은", startMs: 65000 }, { text: "내일", startMs: 66000 }] }]), 65000);
});

test("legacy all-zero timelines and long zero-start paragraphs are not invented offsets", () => {
  assert.equal(findEvidenceStart("결정", [{ text: "논의", startMs: 0 }, { text: "결정", startMs: 0 }]), null);
  assert.equal(findEvidenceStart("결정", [{ text: "긴 논의 후 결정", startMs: 0 }]), null);
});
