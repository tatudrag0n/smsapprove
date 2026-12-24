import test from "node:test";
import assert from "node:assert";
import { TOOLS } from "../mcp/server.mjs";

const byName = Object.fromEntries(TOOLS.map((tool) => [tool.name, tool]));

test("sms_status is annotated as read-only and idempotent", () => {
  assert.deepEqual(byName.sms_status.annotations, {
    readOnlyHint: true,
    destructiveHint: false,
    idempotentHint: true,
    openWorldHint: true,
  });
});

test("sms_wait_for_code is annotated as a non-idempotent approval request", () => {
  assert.deepEqual(byName.sms_wait_for_code.annotations, {
    readOnlyHint: false,
    destructiveHint: false,
    idempotentHint: false,
    openWorldHint: true,
  });
});
