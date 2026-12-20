Yes. The right analogue is **Amazon Verified Permissions** — the AWS console around Cedar: one **policy store**, a **schema**, **static policies**, a **validation mode**, and a **test bench**. You do not need policy templates or multi-store complexity in v1. Copy the Verified Permissions workflow, not the AWS service surface.

Two Cedar facts drive the UI design:

- A policy is `effect (principal, action, resource)` plus optional `when`/`unless` conditions and a mandatory semicolon. Annotations are optional metadata and do not affect evaluation.
- `forbid` overrides `permit`; if nothing permits, the result is deny. An invalid policy is ignored at runtime, so “no matching permit” also means default deny. The UI must make this visible.

AWS also makes one very useful UX restriction: **editing an existing static policy only allows changing the action or conditions**. Effect, principal, and resource are immutable; changing them requires delete-and-recreate. Copy that behavior — it prevents silent semantic rewrites.

---

## 1) What to copy from Verified Permissions

| AWS concept | hyperjay equivalent |
|---|---|
| Policy store | One default store per deployment/workspace |
| Static policy | Name + description + `permit`/`forbid` + scope + conditions |
| Schema | Entity types, attributes, actions, `appliesTo`, context |
| Strict / Off validation | Default **Strict**; turning off requires explicit confirmation |
| Test bench | Choose principal/action/resource/context, run authorization, show decision + determining policies |
| Policy validation | Parse + schema validation; errors block saves in strict mode |
| Policy editing restriction | Effect/principal/resource locked on edit; **Duplicate** to change them |
| Default deny | Empty policy store means deny everything; show this in the empty state and test bench |

AWS’s validation mode is literally **Strict (recommended)** or **Off**, and switching to Off requires typing a confirmation. That is a good pattern to keep.

Cedar validation needs a schema because the validator has to know the entity types, allowed attributes, actions, principal/resource types, and context shape. Without one, Cedar can parse the policy but cannot tell you that `principal.isAcctive` is a typo or that `principal.username > 2` is comparing a string to a number.

---

## 2) hyperjay authorization model

Suggested Cedar namespace:

```cedar
Hyperjay::User
Hyperjay::Agent
Hyperjay::Service

Hyperjay::VM
Hyperjay::Sandbox
Hyperjay::FlakeImage
Hyperjay::PolicyStore

Hyperjay::Action::"vm.start"
Hyperjay::Action::"vm.stop"
Hyperjay::Action::"vm.pause"
Hyperjay::Action::"vm.resume"
Hyperjay::Action::"vm.delete"
Hyperjay::Action::"sandbox.exec"
Hyperjay::Action::"sandbox.cancel"
Hyperjay::Action::"sandbox.read"
Hyperjay::Action::"flake.build"
Hyperjay::Action::"metadata.read"
Hyperjay::Action::"agent.claim"
```

Map runtime calls to Cedar requests:

- **Principal** — the authenticated token or user: `Hyperjay::Agent::"tok_..."`, `Hyperjay::User::"..."`, or `Hyperjay::Service::"faraday"`.
- **Action** — the MCP tool or metadata endpoint, e.g. `sandbox.exec`, `vm.start`.
- **Resource** — the target VM, sandbox, flake image, or policy store.
- **Context** — request-scoped facts: `mcpTool`, `tokenScopes`, `requestId`, `source`, maybe `agentClaimId`.

Example permit:

```cedar
permit (
  principal is Hyperjay::Agent,
  action == Hyperjay::Action::"sandbox.exec",
  resource is Hyperjay::VM
) when {
  resource.agentEligible == true &&
  resource.phase == "running"
};
```

Example forbid:

```cedar
forbid (
  principal,
  action in [
    Hyperjay::Action::"vm.stop",
    Hyperjay::Action::"vm.delete"
  ],
  resource is Hyperjay::VM
) when {
  resource.protected == true
};
```

The forbid wins even if a permit matches. The test bench should show both the final decision and the determining policies.

---

## 3) Screen placement

Put it under **Settings → Cedar policies**, not as a top-level VM tab. The screen has four internal sections:

1. **Policies** — table + editor sheet.
2. **Schema** — Cedar or JSON schema editor, entity/action summary, “revalidate all policies”.
3. **Test bench** — build an authorization request and see the decision.
4. **Store settings** — validation mode, store ID, export/import.

The header should always show:

- Policy store name
- Validation mode (`Strict` / `Off`) as a status tag
- Schema present / missing
- Policy count
- `New policy` primary action

If no schema exists, show a prominent warning: **without a schema, Cedar can parse but not type-check policies, and mistakes can silently result in deny**. Give a CTA to open the Schema editor.

---


> Wireframes split out: 17-cedar-policy-manager.md and 18-cedar-policy-editor.md.
## 6) Critical interaction rules

### Form ↔ Code

- **Code is canonical.** The Form tab is a generator over the parsed policy.
- If the Code tab has a syntax error, **disable the Form tab** and show the error. Do not try to partially parse.
- Switching from Form to Code is always safe: regenerate the canonical policy text.
- Switching from Code to Form is allowed only when the parser can round-trip the policy without losing comments or annotations. If comments/annotations would be dropped, warn before switching.

### Validation

- Run **parse validation** on every editor change, debounced.
- Run **schema validation** on explicit `Validate` or before save.
- Show **errors** in red and **warnings** in amber. Cedar validation distinguishes errors (attribute undefined, wrong operand type) from warnings (comparison always false).
- In strict mode, errors block save; warnings require acknowledgement.
- In off mode, allow save but show the persistent store-level warning.

### Schema changes

- A schema change can invalidate existing policies. Do not silently save it.
- On `Save schema`, run `Validate all policies`. If any become invalid, show the affected-policies table and require explicit confirmation or fix them first.
- In strict mode, prefer blocking save until invalid policies are fixed. In off mode, allow with a danger confirmation.

### Test bench

- Must call the **same authorizer** used by MCP and metadata API, not a separate simulation.
- Show the final decision and the determining policies. For a deny, distinguish:
  - no matching permit (default deny)
  - explicit forbid matched
  - matching policy had a runtime error
- Include a link from each determining policy to its editor.

### Editing restrictions

- On edit, lock **effect**, **principal**, and **resource** and explain why.
- `Duplicate` creates a new policy with the same content but a new ID/name, allowing all fields to be edited.
- `Delete` must warn that removing a permit can immediately deny access.

### Policy store empty state

- “No policies” must say **Cedar defaults to deny**. A blank table with no explanation will make operators think the store is broken.

---

## 7) Enforcement integration — do not make this screen decorative

The policy screen only matters if every runtime call goes through Cedar.

- **MCP tool calls** — map each tool to an action, derive the principal from the bearer token, derive the resource from the target VM/sandbox, and pass MCP/tool context.
- **Metadata API** — `GET /v1/vms`, `POST /v1/agent/claim`, sandbox creation, and result reads should all check Cedar.
- **Agent claims** — `claim_vms` should filter candidate VMs by a `vm.read` or `agent.claim` permit before returning targets.
- **Denied requests** — return a structured error with `decision: deny`, `determining_policies`, and no sensitive resource data.
- **Audit** — record principal, action, resource, decision, and policy IDs for every denied and allowed request. The policy UI and audit log should cross-link.

A useful acceptance test is not “the editor saves a policy” but “a Faraday MCP call to `run_sandbox` is denied by a forbid policy and allowed when the forbid is deleted”.

---

## 8) Tests and harness tasks

Add these to `harness.db`:

**Policy store + validation**

```
cedar-policy-store-initializes-strict
cedar-policy-store-validation-off-requires-confirm
cedar-policy-create-rejects-invalid-in-strict-mode
cedar-policy-delete-removes-policy
cedar-policy-list-filters-effect-and-validation
cedar-policy-edit-action-and-conditions-allowed
cedar-policy-edit-effect-principal-resource-locked
cedar-policy-duplicate-creates-new-id
```

**Schema**

```
cedar-schema-parse-cedar-and-json
cedar-schema-save-revalidates-all-policies
cedar-schema-change-lists-affected-policies
cedar-schema-invalid-policy-blocks-save-in-strict-mode
```

**Editor**

```
cedar-editor-form-generates-cedar
cedar-editor-code-parses-and-validates
cedar-editor-save-disabled-on-schema-error
cedar-editor-warnings-require-acknowledgement
cedar-editor-switch-to-form-disabled-on-syntax-error
cedar-editor-roundtrip-preserves-annotations
```

**Test bench**

```
cedar-test-bench-default-deny
cedar-test-bench-forbid-overrides-permit
cedar-test-bench-allow-determining-policy
cedar-test-bench-runtime-error-listed
cedar-test-bench-uses-runtime-authorizer
```

**Enforcement**

```
mcp-sandbox-exec-denied-by-cedar-forbid
mcp-sandbox-exec-allowed-by-cedar-permit
metadata-list-vms-filtered-by-cedar
agent-claim-respects-cedar-permit
cedar-decision-audit-log-recorded
```

Suggested task order:

1. `T-CEDAR-001` policy store model + schema + validation adapter.
2. `T-CEDAR-002` policy CRUD + immutable-field rules.
3. `T-CEDAR-003` policy manager screen + policy table.
4. `T-CEDAR-004` policy editor Form/Code + validation panel.
5. `T-CEDAR-005` schema editor + revalidate-all flow.
6. `T-CEDAR-006` test bench using runtime authorizer.
7. `T-CEDAR-007` wire Cedar into MCP tool dispatch and metadata API.
8. `T-CEDAR-008` audit + deny responses with determining policies.

---

## 9) CUI mapping notes

Use the CUI components already in the wireframes; the new symbols to audit are:

| Tag | CUI symbol | Fallback |
|---|---|---|
| `code-editor` | `cui_code_editor` | `cui_textarea` / mono `cui_input` + line-number gutter |
| `code-block` | `cui_code_block` | `cui_scroll` + mono `cui_text` |
| `json-viewer` | `cui_json_viewer` | `cui_code_block` with JSON |
| `table` | `cui_table` | `cui_scroll` + row helper, like Orbit’s issue list |
| `segmented-control` | `cui_segmented_control` | `cui_toggle_group` |
| `radio-cards` | `cui_radio_cards` | `cui_toggle_group` |
| `empty-state` | `cui_empty_state` | `cui_column` + `cui_icon` + `cui_text` + `cui_button` |
| `confirm-popover` | `cui_confirm_popover` | `cui_dialog` or `cui_sheet` |
| `status-tag` | `cui_status_tag` | `cui_badge` with tone mapping |

Keep the rule from the earlier plan: **no screen ships until every tag has either a confirmed CUI symbol or a recorded compose recipe**, and no task closes without evidence in `harness.db`.
