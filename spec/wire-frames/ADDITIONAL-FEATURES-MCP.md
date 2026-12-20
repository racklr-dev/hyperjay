Short answer: **don't implement MCP SSE as the transport. If you want MCP, implement Streamable HTTP, and keep the metadata API as the underlying control plane.** MCP is the right *agent interface*, but SSE is the wrong *transport* in 2026, and MCP alone is not a replacement for discovery, claims, health, and audit.

---

### SSE is superseded

The MCP specification replaced HTTP+SSE with Streamable HTTP in the `2025-03-26` revision. The Python SDK docs are explicit: `mcp.run(transport="sse")` still works for old clients, but **"Don't build anything new on it."** The `2026-07-28` revision further moved the protocol core to stateless, where every request is self-describing and independent, which removes the long-lived transport session problem entirely.

The security picture reinforces this. SSE servers historically returned a `session_id` from `/sse`, and an exposed identifier could be reused to send arbitrary commands through `/messages/`. The Auth0 analysis notes that Streamable HTTP enables stronger authentication and session management precisely because the persistent connection is no longer the security boundary.

---

### What MCP gives you, and what it doesn't

| Concern | MCP (Streamable HTTP) | Custom metadata API |
|---|---|---|
| Agent tool-calling | **Native**: `tools/list`, `tools/call`, structured schemas | Manual schema + tool adapter in the harness |
| VM listing and filters | Resources (`vms://...`) or a `list_vms` tool | Query params + JSON |
| Sandbox exec | `run_sandbox` tool with args/kwargs | `POST /v1/vms/{id}/sandboxes` |
| Logs and result streaming | Tool result or resource subscription | SSE / polling |
| Health and discovery | Needs custom tools | Cheap `GET /health` |
| Agent claims / leasing | **Not standard**; build as a tool | First-class endpoint |
| Per-VM scoped tokens | **Not standard**; MCP auth is server-level | First-class |
| Audit per token and tool | Partial; transport-level | Full |
| Faraday compatibility | Faraday already ships an MCP server and an MCP-compatible client path | Faraday can call HTTP directly |

MCP is excellent for **exposing tools** to an LLM agent. It is not a full substitute for the control-plane API: claims, per-VM tokens, health polling, and audit are application semantics you still have to build, whether you expose them as MCP tools or HTTP endpoints.

---

### The right shape for your system

Keep the architecture layered:

```
Faraday / AI agent
        │  MCP Streamable HTTP (tools)
        ▼
┌─────────────────────────────┐
│ hyperjay MCP server         │  thin adapter: tools ↔ control plane
│  tools: list_vms, get_vm,   │
│  start_vm, stop_vm,         │
│  run_sandbox, get_result,   │
│  get_logs, claim_vms,       │
│  build_flake                │
└─────────────┬───────────────┘
              │ internal control plane
              ▼
┌─────────────────────────────┐
│ hyperjay supervisor (Jolt)  │
│  VM lifecycle, jolt-sandbox │
│  flake pipeline, claims,    │
│  tokens, audit              │
└─────────────┬───────────────┘
              │ admin socket
              ▼
        CUI frontend (C)
```

The CUI settings screen changes from "metadata API" to **"Agent access (MCP)"**:

- Enable MCP server
- Transport: **Streamable HTTP** (not SSE); optional stdio for local harnesses
- Bind mode: loopback / unix / LAN+TLS
- Auth mode: bearer or mTLS
- Token creation with scopes
- Discovery doc still served at `/.well-known/hyperjay/metadata` for harnesses that need to find the MCP endpoint before speaking MCP
- Active claims, audit log, and a "Copy Faraday MCP config" button

---

### What to build, concretely

**MCP server (Streamable HTTP):**

- Endpoint: `POST /mcp` for JSON-RPC requests, `GET /mcp` with `Accept: text/event-stream` for server-initiated messages.
- Stateless-first: every request carries auth and enough context; no handshake required for basic tool calls. Use stateful sessions only where streaming subscriptions need them.
- Origin validation and 403 on invalid Origin; proper auth on all connections to prevent DNS rebinding.
- Tools, not just resources:
  - `list_vms(filter)` → summary list
  - `get_vm(id)` → full metadata
  - `start_vm(id)`, `stop_vm(id)`, `pause_vm(id)`, `resume_vm(id)`
  - `claim_vms(selector, count, ttl)` → claim id + targets
  - `release_claim(claim_id)`
  - `run_sandbox(vm_id, runtime, entrypoint, args, kwargs, limits)` → sandbox id
  - `get_sandbox(sandbox_id)`, `get_sandbox_result(sandbox_id)`
  - `get_vm_logs(vm_id, source, level, since)`
  - `build_flake(vm_id_or_image, source, outputs)`
- Resources for read-only objects: `hyperjay://vms`, `hyperjay://vms/{id}`, `hyperjay://sandboxes/{id}`.
- Tool schemas generated from the same Malli specs you use for the control plane, so there is one source of truth.

**Keep the control-plane endpoints:**

- `/v1/vms`, `/v1/vms/{id}/health`, `/v1/agent/claim`, `/v1/agent/config`
- `/v1/vms/{id}/sandboxes`, `/v1/sandboxes/{id}/logs`, `/v1/sandboxes/{id}/result`
- The MCP server calls these internally; Faraday can either use MCP tools or call them directly.

**Faraday config:**

Instead of a custom target descriptor, expose an MCP config fragment:

```json
{
  "mcpServers": {
    "hyperjay": {
      "transport": "streamable-http",
      "url": "http://127.0.0.1:8765/mcp",
      "auth": {
        "type": "bearer",
        "token_ref": "env:HYPERJAY_AGENT_TOKEN"
      }
    }
  }
}
```

Faraday already exposes MCP to agents and uses OAuth for its own hosted server, so an MCP-compatible client path is realistic rather than speculative.

---

### Tests to add or rename

Replace the metadata-API e2e with an MCP e2e, and keep the security tests:

```
mcp-server-rejects-invalid-origin
mcp-server-requires-auth-on-all-connections
mcp-streamable-http-stateless-tool-call
mcp-tools-list-has-vm-and-sandbox-tools
mcp-tool-list-vms-filters-labels-and-capability
mcp-tool-run-sandbox-returns-sandbox-id
mcp-tool-get-sandbox-result-returns-json
mcp-tool-claim-vms-returns-claim-and-targets
mcp-sse-transport-not-used-by-default
mcp-server-disabled-by-default
mcp-lan-without-tls-refused
mcp-audit-log-records-tool-call
faraday-e2e-mcp-list-claim-run-sandbox-result
faraday-config-uses-token-ref-not-raw-token
```

---

### Bottom line

Use **MCP Streamable HTTP** as the agent-facing tool layer. Keep the **metadata/control-plane API** behind it for discovery, health, claims, tokens, and audit. Do not build new SSE; it is deprecated, it made session security harder, and it buys you nothing over Streamable HTTP for this workload. The CUI "Agent access" screen stays almost exactly as designed — you are changing the transport and the config format, not the architecture.
