NOTICE: all notes in this document are psuedo code and may be subject to change depending on actual function signatures and requirements of the jolt-* libraries, and related transitive dependencies.

# Three follow-up features: sandboxes, Nix→OCI, and the agent metadata API

## 0. Architectural placement (important for `jolt-sandbox`)

The CUI sample is an immediate-mode C DSL; `jolt-sandbox` is a Clojure library. The clean split is:

```
┌──────────────────────────────┐        unix socket (admin)        ┌─────────────────────────────────────┐
│ CUI frontend (C)             │ ◄──────── JSON / SSE ───────────► │ hyperjay supervisor (Jolt/Clojure)  │
│ app_state mirror, frame()    │                                   │  • jolt-microvm VM lifecycle        │
│ renders only; no VM logic    │                                   │  • jolt-sandbox exec (args/kwargs)  │
└──────────────────────────────┘                                   │  • nix flake build sandbox          │
                                                                   │  • metadata API (HTTP, loopback)    │
┌──────────────────────────────┐        bearer token / mTLS       │  • claims, audit, token hashes      │
│ Faraday / AI agent harness   │ ────── HTTP / SSE ──────────────► │                                     │
└──────────────────────────────┘                                   └─────────────────────────────────────┘
```

- The **admin socket** is full-control, local-only, used by the UI.
- The **metadata API** is the scoped, token-authenticated surface for Faraday. Same backend handlers, different auth middleware.
- `jolt-sandbox` is called in the supervisor: the UI sends `{runtime, entrypoint, args, kwargs, limits, ...}` and the supervisor wraps it with jolt-sandbox and spawns a microVM sandbox.
- If the app remains a single Jolt process with CUI FFI, keep the same data model and call jolt-sandbox in-process; the wireframes and API contract below are unchanged.

---

# 1) Sandboxes — jolt-sandbox AI forward microVMs


> Views split out into their own files: 12-sandboxes-tab.md, 13-sandbox-run-dialog.md, 14-flake-builder.md, 15-agent-access-settings.md, 16-agent-access-tab.md.
# 3) Secure metadata API + Faraday integration

## 3.1 API surface

Base: `http://127.0.0.1:8765` by default, or unix socket `~/.hyperjay/metadata.sock`. LAN binding requires TLS and an explicit confirmation.

### Discovery

`GET /.well-known/hyperjay/metadata` (no auth; returns capabilities only, no VM data)

```json
{
  "schema": "hyperjay.metadata/v1",
  "service": "hyperjay",
  "version": "1.0.0",
  "api_base": "http://127.0.0.1:8765/v1",
  "auth": {
    "schemes": ["bearer", "mtls"],
    "bearer_header": "Authorization",
    "token_prefix": "hjy_"
  },
  "capabilities": ["vm.lifecycle", "vm.logs", "sandbox.exec", "flake.build", "agent.claim"],
  "links": {
    "vms": "/v1/vms",
    "events": "/v1/events",
    "agent_config": "/v1/agent/config",
    "docs": "/v1/docs"
  }
}
```

### VM discovery and detail

`GET /v1/vms?phase=running&agent_eligible=true&label=role:forward-worker&capability=sandbox.exec`

```json
{
  "vms": [
    {
      "id": "vm-1",
      "name": "forward-worker-1",
      "phase": "running",
      "agent_eligible": true,
      "labels": {"role": "forward-worker", "tier": "ai", "pool": "a"},
      "capabilities": ["sandbox.exec", "logs.read", "console", "display"],
      "resources": {"vcpus": 2, "memory_mib": 1024},
      "image": "alpine:3.20",
      "sandbox": {
        "runtimes": ["python", "clojure", "node"],
        "running": 1,
        "max_concurrent": 4
      },
      "connection": {
        "metadata_url": "http://127.0.0.1:8765/v1/vms/vm-1",
        "health_url": "http://127.0.0.1:8765/v1/vms/vm-1/health",
        "sandboxes_url": "http://127.0.0.1:8765/v1/vms/vm-1/sandboxes",
        "logs_url": "http://127.0.0.1:8765/v1/vms/vm-1/logs",
        "console": {"kind": "pty", "path": "/run/hyperjay/vm-1/console.sock"}
      },
      "health": {
        "ok": true,
        "display_ready": true,
        "sandbox_ready": true,
        "last_heartbeat": "2026-12-19T18:22:03Z"
      }
    }
  ],
  "next_cursor": null
}
```

`GET /v1/vms/{id}` returns the same object plus `sandboxes` summary and `links`.
`GET /v1/vms/{id}/health` returns just the health object; cheap for Faraday polling.

### Lifecycle (scope `vm:control`)

`POST /v1/vms/{id}/start|stop|pause|resume|reboot` → `202 {"task_id": "...", "status_url": "..."}`

### Sandbox exec (scope `sandbox:exec`)

`POST /v1/vms/{id}/sandboxes`

```json
{
  "runtime": "python",
  "entrypoint": "model_server:forward",
  "args": [1, "hello"],
  "kwargs": {"temperature": 0.2},
  "limits": {"vcpus": 2, "memory_mib": 2048, "timeout_sec": 120},
  "network": false,
  "mounts": [{"share": "models", "path": "/models", "read_only": true}],
  "env": {"OMP_NUM_THREADS": "2"}
}
```

→ `202 Accepted`

```json
{
  "sandbox_id": "sb-01HZX...",
  "phase": "queued",
  "status_url": "/v1/sandboxes/sb-01HZX...",
  "logs_url": "/v1/sandboxes/sb-01HZX.../logs",
  "result_url": "/v1/sandboxes/sb-01HZX.../result"
}
```

`GET /v1/sandboxes/{sid}` → phase, timestamps, exit code, error excerpt.
`GET /v1/sandboxes/{sid}/result` → the JSON result once succeeded.
`GET /v1/sandboxes/{sid}/logs` → `text/event-stream` or newline-delimited log events.
`DELETE /v1/sandboxes/{sid}` → cancel.

### Agent claims (scope `agent:claim`)

For "pick up and use a set of VMs to run against":

`POST /v1/agent/claim`

```json
{
  "selector": {
    "phase": "running",
    "agent_eligible": true,
    "labels": {"role": "forward-worker"},
    "capability": "sandbox.exec"
  },
  "count": 3,
  "ttl_sec": 600
}
```

→ `200`

```json
{
  "claim_id": "cl-01HZX...",
  "expires_at": "2026-12-19T18:32:03Z",
  "targets": [ /* vm summaries as above */ ]
}
```

`DELETE /v1/agent/claim/{claim_id}` releases early. Expired claims auto-release; a VM is not double-claimed beyond `max_concurrent` policy unless explicitly allowed.

### Events

`GET /v1/events` SSE: `vm.phase_changed`, `sandbox.created`, `sandbox.log`, `sandbox.finished`, `claim.expired`. Useful for Faraday to react rather than poll.

### Faraday agent config

`GET /v1/agent/config` (scope `vm:read`) returns a faraday-friendly descriptor. Tokens are referenced, never embedded:

```json
{
  "schema": "faraday.agent.targets/v1",
  "api_base": "http://127.0.0.1:8765/v1",
  "auth": {
    "type": "bearer",
    "token_ref": "env:HYPERJAY_AGENT_TOKEN"
  },
  "targets": [
    {
      "id": "vm-1",
      "name": "forward-worker-1",
      "kind": "hyperjay.vm",
      "url": "http://127.0.0.1:8765/v1/vms/vm-1",
      "health_url": "http://127.0.0.1:8765/v1/vms/vm-1/health",
      "labels": {"role": "forward-worker", "tier": "ai"},
      "capabilities": ["sandbox.exec", "logs.read"],
      "sandbox": {
        "create_url": "http://127.0.0.1:8765/v1/vms/vm-1/sandboxes",
        "method": "POST",
        "runtimes": ["python", "clojure", "node"],
        "body_template": {
          "runtime": "${runtime}",
          "entrypoint": "${entrypoint}",
          "args": "${args}",
          "kwargs": "${kwargs}",
          "limits": {"vcpus": 2, "memory_mib": 2048, "timeout_sec": 120}
        }
      }
    }
  ]
}
```

Faraday flow:

1. `GET /.well-known/hyperjay/metadata`
2. `GET /v1/agent/config` or `POST /v1/agent/claim` with a selector
3. `GET /v1/vms/{id}/health`
4. `POST /v1/vms/{id}/sandboxes` with the forward call's runtime/entrypoint/args/kwargs
5. Stream `/v1/sandboxes/{sid}/logs`, poll status, fetch `/result`
6. Release claim when done

## 3.2 Auth, scopes, security

| Scope | Allows |
|---|---|
| `vm:read` | list/get VMs, health, agent config |
| `vm:control` | start/stop/pause/resume/reboot |
| `logs:read` | VM and sandbox log streams |
| `sandbox:exec` | create/cancel sandboxes, read result/logs |
| `flake:build` | build flake images |
| `agent:claim` | create/release claims |

- Default **disabled**; loopback or unix socket only. LAN binding requires TLS and an explicit confirm dialog.
- Token: 32 random bytes, prefix `hjy_`, stored as SHA-256 + prefix; shown once; expiry; revoke; last-used timestamp.
- Per-VM minted tokens: short TTL (15m–1h), implicitly scoped to `vm:read`, `sandbox:exec`, `logs:read` and only that VM's paths.
- TLS: self-signed generated on enable, SHA-256 fingerprint shown for pinning; optional mTLS with client CA.
- Audit log: every request (time, token name, method, path, status, remote addr), redacting tokens.
- Rate limit per token; per-VM max concurrent sandboxes; sandbox timeout enforced.
- No host exec: sandboxes and flake builds always run in microVMs; mounts read-only by default.
- CORS off; no cookies; `Cache-Control: no-store`.
- Copied Faraday configs use `token_ref` (env var), never the raw token.


> Settings → Agent access and VM Detail → Agent access wireframes live in 15-agent-access-settings.md and 16-agent-access-tab.md.
# 4) Shell, tabs, and command palette additions

```xml
<fragment id="shell-extensions">
  <document-tabs>
    <!-- existing tabs: display console inspector snapshots devices logs -->
    <tab id="sandboxes" icon="zap"  label="Sandboxes"/>
    <tab id="access"    icon="key"  label="Agent access"/>
  </document-tabs>

  <command-palette-additions>
    <item icon="zap"    label="New sandbox…"                  on=":sandbox/open-run-dialog"/>
    <item icon="box"    label="Extend image with Nix flake…"  on=":flake/open-builder"/>
    <item icon="key"    label="Copy Faraday target config"    on=":active-vm/copy-faraday-target"/>
    <item icon="server" label="Open Agent access settings"    on=":routes/open-settings :agent"/>
    <item icon="copy"   label="Copy discovery URL"            on=":agent/copy-discovery-url"/>
  </command-palette-additions>
</fragment>
```

Settings sidebar gets one new item:

```xml
<item id="agent" icon="key" label="Agent access"/>
```

---

# 5) CUI symbol mapping for the new components

| New tag | CUI symbol | Status | Fallback / notes |
|---|---|---|---|
| `dialog` | `cui_dialog(ui, title, &open, .width=)` | Inferred | Orbit uses `cui_sheet`; if `cui_dialog` absent, centered `cui_sheet` or custom `cui_box` overlay |
| `table` | `cui_table` | Inferred | Compose `cui_scroll` + row helper like Orbit's `issue_row` |
| `sheet` (right) | `cui_sheet(ui, title, &open, .size=)` | Confirmed | Orbit uses `.side = CUI_SIDE_LEFT`; right side likely `CUI_SIDE_RIGHT` |
| `tabs` in sheet | `cui_tabs(ui, id, labels, n, &idx, .variant=)` | Confirmed | Pill variant confirmed; underline variant verify |
| `code-editor` | `cui_code_editor` | Inferred | Fallback `cui_textarea` or mono `cui_input`; verify |
| `json-viewer` / `code-block` | `cui_json_viewer` / `cui_code_block` | Inferred | Fallback `cui_scroll` + `cui_text` mono |
| `select` / `combobox` | `cui_select` / `cui_combobox` | Inferred | |
| `switch` / `checkbox` / `checkbox-group` | `cui_switch` / `cui_checkbox` | Inferred | |
| `chips` | `cui_chips` or `cui_badge` + remove icon | Inferred | |
| `key-value-editor` | `cui_key_value_editor` | Inferred | Fallback rows of `cui_input` + add/remove |
| `log-console` | `cui_log_console` | Inferred | Fallback `cui_scroll` + mono rows |
| `status-spinner` | `cui_spinner` / `cui_status_spinner` | Inferred | |
| `status-tag` | `cui_status_tag` | Inferred | Fallback `cui_badge` with phase tone |
| `confirm-button` | `cui_confirm_button` | Inferred | Fallback `cui_button` + `cui_confirm_popover` |
| `confirm-popover` | `cui_confirm_popover` | Inferred | |
| `segmented-control` | `cui_segmented_control` | Inferred | |
| `accordion` | `cui_accordion` | Inferred | |
| `alert` | `cui_alert` | Inferred | |
| `empty-state` | `cui_empty_state` | Inferred | Compose with `cui_box` + icon + text + button |
| `copy-button` | `cui_copy_button(ui, id, text)` | Confirmed | |
| `icon-button` | `cui_icon_button(ui, icon, .tooltip=, .size=, .variant=)` | Confirmed | |
| `badge` | `cui_badge(ui, text, .tone=)` | Confirmed | |
| `progress` | `cui_progress(ui, frac, .height=)` | Confirmed | |
| `toast` | `cui_toast(ui, msg, .tone=)` | Confirmed | |
| `menu` / `menu-item` | `cui_menu` / `cui_menu_item` | Confirmed | |
| `text-field` | `cui_input` | Confirmed | |

Add the existing gate `every-wireframe-tag-has-cui-symbol` and update `/tmp/cui_symbols.txt` audit to include the new tags.

---

# 6) `harness.db` tasks and tests for the three features

Add dependencies on the base VM lifecycle tasks from the earlier plan.

### Sandboxes
- `T-SB-001` supervisor: sandbox model, jolt-sandbox exec wrapper, log/result streaming, cancel/rerun.
- `T-SB-002` UI: Sandboxes tab (table, sheet with Logs/Result/Config), empty state.
- `T-SB-003` UI: Run dialog with JSON validation, limits, network off default, mounts.
- `T-SB-004` supervisor API: create/get/logs/result/cancel sandbox endpoints (shared by UI and metadata API).

Tests:
```
ui-sandboxes-empty-state-with-cta
ui-sandboxes-table-renders-status-and-actions
sandbox-dialog-validates-json-args-kwargs
sandbox-dialog-defaults-network-off
sandbox-run-dispatches-backend
sandbox-logs-stream-into-console
sandbox-result-renders-json-viewer
sandbox-cancel-and-rerun
sandbox-runs-in-microvm-not-host-exec
```

Gates: `sandbox-json-validation`, `sandbox-network-default-off`, `sandbox-microvm-isolation`, `sandbox-logs-stream`.

### Nix flakes
- `T-FLK-001` supervisor: flake build pipeline (resolve image, sandbox build, `nix build`, commit derived OCI image, stream log).
- `T-FLK-002` UI: flake builder dialog (source kinds, outputs chips, build options, log, result card).
- `T-FLK-003` hooks: wizard Step 2 accordion + Inspector image section.

Tests:
```
flake-builder-url-path-inline-validation
flake-build-streams-log-and-creates-derived-image
flake-result-use-as-image-updates-wizard
flake-build-network-default-off
flake-build-runs-in-sandbox
flake-derived-image-records-parent-and-lock
```

Gates: `flake-network-default-off`, `flake-build-in-sandbox`, `flake-result-registered-as-image`.

### Agent metadata API
- `T-AGT-001` supervisor: HTTP server, discovery doc, auth middleware, scopes, audit, rate limit.
- `T-AGT-002` supervisor: `/v1/vms` filters, health, events SSE, agent config, claims.
- `T-AGT-003` supervisor: sandbox endpoints exposed through scoped API, per-VM token minting.
- `T-AGT-004` UI: Settings → Agent access (enable, bind mode, TLS, tokens, claims, audit, Faraday copy).
- `T-AGT-005` UI: VM Access tab (eligibility, labels, endpoints, Faraday target copy, mint VM token).
- `T-AGT-006` Faraday e2e: discovery → claim → sandbox exec → result → release.

Tests:
```
agent-settings-disabled-by-default
agent-settings-lan-requires-tls
agent-token-create-shows-once-and-stores-hash
agent-token-revoke
agent-vm-eligible-toggle-filters-config
agent-copy-faraday-target-json-schema
agent-mint-vm-token-shown-once
metadata-discovery-doc-shape
metadata-auth-rejects-missing-token
metadata-scope-enforced-vm-control
metadata-list-vms-filters-labels-and-capability
metadata-create-sandbox-returns-202-and-status-url
metadata-sandbox-logs-sse
metadata-agent-config-schema-valid
metadata-lan-without-tls-refused
metadata-audit-log-records-call
agent-claim-create-and-release
faraday-e2e-discovery-claim-run-sandbox-result
```

Gates:
```
agent-api-disabled-by-default
agent-lan-requires-tls
token-shown-once-and-hashed
metadata-scope-enforced
faraday-config-uses-token-ref-not-raw-token
audit-log-records-all-api-calls
claims-expire-and-release
```

Faraday e2e test shape:

1. Enable API loopback; create token with `vm:read sandbox:exec logs:read agent:claim`.
2. Mark VM eligible, labels `{role: forward-worker}`.
3. `GET /.well-known/hyperjay/metadata` → schema valid.
4. `POST /v1/agent/claim` selector → 1 target returned.
5. `POST /v1/vms/{id}/sandboxes` with `{runtime:"python", entrypoint:"test:forward", args:[1], kwargs:{}}` → 202 + `sandbox_id`.
6. Read `/logs` SSE until finished; `GET /result` → expected JSON.
7. `DELETE /v1/agent/claim/{id}` → released.
8. Audit log has 5+ entries; token never appears in audit rows.

---

# 7) Implementation order

1. **Supervisor API first** (`T-SB-001`, `T-SB-004`, `T-AGT-001`) — UI has nothing to bind to until the supervisor exposes sandboxes and the metadata server.
2. **Sandboxes UI** (`T-SB-002`, `T-SB-003`) — exercises the jolt-sandbox path end-to-end in the app.
3. **Flake pipeline + UI** (`T-FLK-001..003`) — reuses the sandbox build mechanism.
4. **Agent settings + tokens** (`T-AGT-004`) — disabled-by-default and TLS gates are mandatory before any network binding.
5. **VM Access tab + Faraday copy** (`T-AGT-005`).
6. **Faraday e2e** (`T-AGT-006`) — last; it depends on all of the above.

One rule carried over from the previous plan: no task closes without a Faraday log row whose evidence includes the exact test names above, and no screen ships if any tag in its wireframe has neither a confirmed CUI symbol nor a recorded compose recipe.
