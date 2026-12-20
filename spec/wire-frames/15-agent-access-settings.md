# settings-agent-api

> Split out of ADDITIONAL-FEATURES.md §3.3 — Settings — Agent access & metadata API

## 3.3 Wireframe — Settings → Agent access (`:agent`)

```xml
<wireframe id="settings-agent-api" route="[:settings :agent]" theme="dark">
  <meta>
    <title>Settings — Agent access & metadata API</title>
    <purpose>
      Configure the secure metadata API used by AI agent harnesses
      such as Faraday. Disabled by default. Loopback/unix by default;
      LAN requires TLS. Manage scoped tokens, claims, discovery and
      audit log.
    </purpose>
    <source-tests>
      agent-settings-disabled-by-default,
      agent-settings-lan-requires-tls,
      agent-token-create-shows-once-and-stores-hash,
      agent-token-revoke,
      agent-copy-faraday-target-json-schema,
      metadata-discovery-doc-shape,
      metadata-auth-rejects-missing-token,
      metadata-scope-enforced-vm-control,
      metadata-list-vms-filters-labels-and-capability,
      metadata-create-sandbox-returns-202-and-status-url,
      metadata-sandbox-logs-sse,
      metadata-agent-config-schema-valid,
      metadata-lan-without-tls-refused,
      metadata-audit-log-records-call,
      faraday-e2e-discovery-claim-run-sandbox-result
    </source-tests>
  </meta>

  <settings-panel section=":agent" padding="24" max-width="840">

    <section-header><title>Agent access & metadata API</title></section-header>

    <alert tone="info" visible-when="(not (:agent/enabled? s))"
           title="Metadata API is disabled"
           body="Enable it to let agent harnesses such as Faraday discover and use eligible VMs."/>

    <property-inspector>
      <prop label="Enable metadata API"
            bind=":agent/enabled?"
            editable="true" edit-kind="switch"
            on-change=":agent/set-enabled"/>
      <prop label="Listen on"
            bind=":agent/bind-mode"
            editable="true" edit-kind="segmented"
            options="[:loopback :unix :lan]"
            on-change=":agent/set-bind-mode"
            disabled-when="(not (:agent/enabled? s))"/>
      <prop label="Port"
            bind=":agent/port"
            editable="true" edit-kind="number"
            min="1024" max="65535"
            visible-when="(:agent/bind-mode s #{:loopback :lan})"/>
      <prop label="Unix socket path"
            bind=":agent/socket-path"
            visible-when="(= (:agent/bind-mode s) :unix)"/>
      <prop label="Require TLS"
            bind=":agent/tls-required?"
            editable="true" edit-kind="switch"
            on-change=":agent/set-tls"
            disabled-when="(not (:agent/enabled? s))"/>
      <prop label="Auth mode"
            bind=":agent/auth-mode"
            editable="true" edit-kind="segmented"
            options="[:bearer :mtls :both]"
            disabled-when="(not (:agent/enabled? s))"/>
      <prop label="TLS certificate fingerprint"
            bind=":agent/tls-fingerprint"
            font="mono"
            visible-when=":agent/tls-required?"/>
    </property-inspector>

    <alert tone="danger"
           visible-when="(and (= (:agent/bind-mode s) :lan)
                              (not (:agent/tls-required? s)))"
           title="LAN exposure without TLS is blocked"
           body="Enable TLS before binding to a non-loopback interface."/>

    <!-- TOKENS -->
    <section title="API tokens">
      <row align="center" gap="8">
        <spacer flex="1"/>
        <button variant="primary" icon="key"
                label="Create token"
                on=":agent/open-create-token"/>
      </row>
      <table bind=":agent/tokens" empty-when="(empty? (:agent/tokens s))">
        <column id="name" header="Name" width="auto">
          <label bind=":row/name" weight="semibold"/>
        </column>
        <column id="scopes" header="Scopes" width="auto">
          <chips bind=":row/scopes" compact="true"/>
        </column>
        <column id="created" header="Created" width="140">
          <label bind=":row/created-at" tone="muted"/>
        </column>
        <column id="last-used" header="Last used" width="140">
          <label bind=":row/last-used" tone="muted"/>
        </column>
        <column id="expires" header="Expires" width="120">
          <label bind=":row/expires" tone="muted"/>
        </column>
        <column id="actions" width="60">
          <icon-button icon="trash" tooltip="Revoke token" danger="true"
                       on=":agent/revoke-token"/>
        </column>
      </table>
      <empty-state visible-when="(empty? (:agent/tokens s))"
                   icon="key"
                   title="No API tokens"
                   description="Create a scoped token for Faraday or another agent harness."/>
    </section>

    <!-- DISCOVERY + FARADAY -->
    <section title="Discovery & Faraday">
      <property-inspector>
        <prop label="Discovery URL" bind=":agent/discovery-url" font="mono"/>
        <prop label="Agent config URL" bind=":agent/agent-config-url" font="mono"/>
      </property-inspector>
      <row gap="8" align="center">
        <copy-button bind=":agent/discovery-url" tooltip="Copy discovery URL"/>
        <button variant="ghost" icon="copy"
                label="Copy Faraday target config"
                on=":agent/copy-faraday-config"/>
        <button variant="ghost" icon="eye"
                label="Preview agent config"
                on=":agent/preview-faraday-config"/>
      </row>
      <code-block visible-when=":agent/preview-open?"
                  bind=":agent/agent-config-json" lang="json"/>
      <alert tone="info"
             title="Token reference, not token value"
             body="Copied Faraday configs reference env:HYPERJAY_AGENT_TOKEN. Set that variable in the harness environment."/>
    </section>

    <!-- CLAIMS -->
    <section title="Active agent claims">
      <table bind=":agent/claims" empty-when="(empty? (:agent/claims s))">
        <column id="id" header="Claim" width="auto">
          <label bind=":row/id" font="mono"/>
        </column>
        <column id="token" header="Token" width="140">
          <label bind=":row/token-name"/>
        </column>
        <column id="vms" header="VMs" width="auto">
          <label bind=":row/vms-summary"/>
        </column>
        <column id="expires" header="Expires" width="140">
          <label bind=":row/expires-at"/>
        </column>
        <column id="actions" width="80">
          <icon-button icon="x" tooltip="Release claim"
                       on=":agent/release-claim"/>
        </column>
      </table>
      <empty-state visible-when="(empty? (:agent/claims s))"
                   icon="zap"
                   title="No active claims"
                   description="Claims appear when an agent reserves a set of VMs."/>
    </section>

    <!-- AUDIT -->
    <accordion label="Audit log" collapsed="true">
      <filter-bar>
        <text-field bind=":agent/audit-search" placeholder="Filter by token or path"
                    prefix-icon="search"/>
        <segmented-control bind=":agent/audit-status" on=":agent/set-audit-status">
          <segment value=":all" label="All"/>
          <segment value=":ok" label="2xx"/>
          <segment value=":denied" label="4xx"/>
        </segmented-control>
      </filter-bar>
      <table bind=":agent/audit-filtered" compact="true">
        <column id="ts" header="Time" width="150"><label bind=":row/ts" tone="muted"/></column>
        <column id="token" header="Token" width="140"><label bind=":row/token-name"/></column>
        <column id="method" header="Method" width="80"><label bind=":row/method" font="mono"/></column>
        <column id="path" header="Path" width="auto"><label bind=":row/path" font="mono"/></column>
        <column id="status" header="Status" width="70"><status-tag bind=":row/status"/></column>
        <column id="addr" header="Remote" width="140"><label bind=":row/addr" font="mono" tone="muted"/></column>
      </table>
    </accordion>

    <!-- CREATE TOKEN DIALOG -->
    <dialog bind=":agent/create-token-open?" modal="true" width="520"
            title="Create API token">
      <text-field label="Name" bind=":agent/token-draft/name"
                  placeholder="e.g. faraday-prod-1"/>
      <checkbox-group label="Scopes" bind=":agent/token-draft/scopes">
        <option value="vm:read">vm:read</option>
        <option value="vm:control">vm:control</option>
        <option value="logs:read">logs:read</option>
        <option value="sandbox:exec">sandbox:exec</option>
        <option value="flake:build">flake:build</option>
        <option value="agent:claim">agent:claim</option>
      </checkbox-group>
      <select label="Expires" bind=":agent/token-draft/expiry">
        <option value=":1h" label="1 hour"/>
        <option value=":24h" label="24 hours"/>
        <option value=":7d" label="7 days"/>
        <option value=":30d" label="30 days"/>
        <option value=":never" label="Never"/>
      </select>

      <alert tone="warning" visible-when=":agent/token-created?"
             title="Copy this token now"
             body="It will not be shown again. Only a hash is stored."/>
      <row visible-when=":agent/token-created?" gap="8" align="center">
        <code-block bind=":agent/token-created-value" lang="text"/>
        <copy-button bind=":agent/token-created-value" tooltip="Copy token"/>
      </row>

      <footer>
        <button variant="ghost" label="Close" on=":agent/close-create-token"/>
        <spacer flex="1"/>
        <confirm-button variant="primary" label="Create token"
                        disabled-when="(not (:agent/token-draft/valid? s))"
                        on=":agent/create-token"/>
      </footer>
    </dialog>

  </settings-panel>
</wireframe>
```


## covered-by-writ (tbd)
- Create token -> pure/create-token (map? guard, conj)
- Revoke       -> pure/revoke-token (remove by name)
TBD: prove revoke removes exactly the named token.
