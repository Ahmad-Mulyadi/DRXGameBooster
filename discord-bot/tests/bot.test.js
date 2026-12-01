import assert from "node:assert/strict";
import test from "node:test";
import { DRX_SLASH_COMMANDS } from "../src/commands.js";
import { authorizeOwnerInteraction } from "../src/guard.js";

test("Discord Owner Bot rejects non-matching guild ID and non-allowlisted user ID", () => {
  const cfg = {
    allowedGuildId: "123456789012345678",
    ownerIds: ["987654321098765432"],
    requiredRoleId: "555555555555555555",
  };

  // DM / wrong server blocked
  assert.equal(
    authorizeOwnerInteraction({ userId: "987654321098765432", guildId: null, memberRoleIds: ["555555555555555555"] }, cfg).ok,
    false
  );
  assert.equal(
    authorizeOwnerInteraction({ userId: "987654321098765432", guildId: "111", memberRoleIds: ["555555555555555555"] }, cfg).ok,
    false
  );

  // Wrong user in correct server blocked
  assert.equal(
    authorizeOwnerInteraction({ userId: "000000000000000000", guildId: "123456789012345678", memberRoleIds: ["555555555555555555"] }, cfg).ok,
    false
  );

  // Missing required role blocked
  assert.equal(
    authorizeOwnerInteraction({ userId: "987654321098765432", guildId: "123456789012345678", memberRoleIds: [] }, cfg).ok,
    false
  );

  // Exact owner ID + exact guild ID + role allowed
  assert.equal(
    authorizeOwnerInteraction(
      { userId: "987654321098765432", guildId: "123456789012345678", memberRoleIds: ["555555555555555555"] },
      cfg
    ).ok,
    true
  );
});

test("All required Discord slash commands are defined and guild-scoped (dm_permission=false)", () => {
  const names = new Set(DRX_SLASH_COMMANDS.map((c) => c.name));
  const required = [
    "announce",
    "broadcast",
    "preview",
    "edit",
    "delete",
    "deleteannounce",
    "schedule",
    "cancel",
    "maintenance",
    "event",
    "tips",
    "updateinfo",
    "update",
    "setversion",
    "alert",
    "popup",
    "statistics",
    "history",
    "audit",
    "botstatus",
    "systemhealth",
    "faq",
    "feedback",
    "publish",
    "unpublish",
    "autoinfo",
  ];
  for (const name of required) {
    assert.ok(names.has(name), `Missing command /${name}`);
  }
  for (const cmd of DRX_SLASH_COMMANDS) {
    assert.equal(cmd.dm_permission, false, `/${cmd.name} must disable DMs`);
  }
});
