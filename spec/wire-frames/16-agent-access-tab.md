# vm-detail-access

> Split out of ADDITIONAL-FEATURES.md §3.4–3.5 — VM Detail — Agent access tab

## 3.4 Wireframe — VM Detail: Agent access tab

```xml
<wireframe id="vm-detail-access" route="[:vm id :access]" theme="dark">
  <meta>
    <title>VM Detail — Agent access</title>
    <purpose>
      Per-VM view of agent eligibility, labels, endpoints, capabilities,
      and a one-click Faraday target snippet. Agent access is opt-in
      per VM even when the metadata API is enabled globally.
    </purpose>
    <source-tests>
      agent-vm-eligible-toggle-filters-config,
      agent-copy-faraday-target-json-schema,
      agent-mint-vm-token-shown-once,
      metadata-list-vms-filters-labels-and-capability
    </source-tests>
  </meta>

  <layout>
    <region padding="24" max-width="840">
      <inspector-header>
        <title>Agent access</title>
        <status-tag bind=":active-vm/phase"/>
        <status-tag visible-when=":active-vm/agent-eligible?"
                    label="Agent eligible" tone="info"/>
      </inspector-header>

      <alert tone="warning" visible-when="(not :agent/enabled?)"
             title="Metadata API is disabled globally"
             body="Enable it in Settings → Agent access before Faraday can connect.">
        <button variant="ghost" label="Open settings"
                on=":routes/open-settings :agent"/>
      </alert>

      <property-inspector>
        <prop label="Allow agent access to this VM"
              bind=":active-vm/agent-eligible?"
              editable="true" edit-kind="switch"
              on-change=":vm/set-agent-eligible"/>
        <prop label="Labels"
              bind=":active-vm/agent-labels"
              editable="true" edit-kind="key-value"
              on-change=":vm/set-agent-labels"/>
      </property-inspector>
      <helper-text>
        Faraday selects VMs by label and capability, e.g. role=forward-worker.
      </helper-text>

      <card visible-when=":active-vm/agent-eligible?">
        <title>Endpoints</title>
        <property-inspector>
          <prop label="VM metadata" bind=":active-vm/agent-urls/vm" font="mono"/>
          <prop label="Health"      bind=":active-vm/agent-urls/health" font="mono"/>
          <prop label="Sandboxes"   bind=":active-vm/agent-urls/sandboxes" font="mono"/>
          <prop label="Logs (SSE)"  bind=":active-vm/agent-urls/logs" font="mono"/>
        </property-inspector>
        <row gap="8" align="center">
          <copy-button bind=":active-vm/agent-urls/vm" tooltip="Copy VM URL"/>
          <button variant="primary" icon="copy"
                  label="Copy Faraday target"
                  on=":vm/copy-faraday-target"/>
          <button variant="ghost" icon="key"
                  label="Mint VM token…"
                  on=":vm/open-mint-token"/>
        </row>
        <code-block visible-when=":vm/faraday-preview-open?"
                    bind=":vm/faraday-target-json" lang="json"/>
      </card>

      <section title="Capabilities">
        <chips bind=":active-vm/capabilities"/>
      </section>

      <section title="Sandboxes">
        <property-inspector>
          <prop label="Running" bind=":active-vm/sandbox-running-count"/>
          <prop label="Max concurrent" bind=":active-vm/sandbox-max-concurrent"/>
          <prop label="Last result" bind=":active-vm/last-sandbox-summary"/>
        </property-inspector>
        <button variant="ghost" icon="zap"
                label="Open Sandboxes tab"
                on=":active-vm/set-tab :sandboxes"/>
      </section>

      <dialog bind=":vm/mint-token-open?" modal="true" width="520"
              title="Mint short-lived VM token">
        <property-inspector>
          <prop label="VM" bind=":active-vm/name"/>
          <prop label="Scopes" bind=":vm/mint-scopes"/>
          <prop label="Expires" bind=":vm/mint-expiry"/>
        </property-inspector>
        <alert tone="warning" visible-when=":vm/minted-token"
               title="Copy this token now"
               body="Scoped to this VM only. It will not be shown again."/>
        <row visible-when=":vm/minted-token" gap="8" align="center">
          <code-block bind=":vm/minted-token" lang="text"/>
          <copy-button bind=":vm/minted-token" tooltip="Copy token"/>
        </row>
        <footer>
          <button variant="ghost" label="Close" on=":vm/close-mint-token"/>
          <spacer flex="1"/>
          <confirm-button variant="primary" label="Mint token"
                          on=":vm/mint-token"/>
        </footer>
      </dialog>

    </region>
  </layout>
</wireframe>
```

## 3.5 C lowering snippets

```c
/* Copy Faraday target — build JSON with token_ref, never the token */
static void vm_access_tab(cui_ctx *ui, app_state *s) {
    vm_view *v = &s->active_vm;
    char target_json[2048];
    build_faraday_target_json(s, v, target_json, sizeof target_json);

    /* ... */
    if (cui_button(ui, "Copy Faraday target", .icon = CUI_ICON_COPY,
                   .variant = CUI_BUTTON_PRIMARY, .size = CUI_SIZE_SM)) {
        clipboard_set(target_json);
        cui_toast(ui, "Faraday target copied", .tone = CUI_TONE_SUCCESS);
    }
    if (cui_button(ui, "Mint VM token…", .icon = CUI_ICON_KEY,
                   .variant = CUI_BUTTON_GHOST, .size = CUI_SIZE_SM))
        s->vm.mint_token_open = true;
}

/* Token created once */
if (s->agent.token_created) {
    cui_alert(ui, .tone = CUI_TONE_WARNING,
              .title = "Copy this token now",
              .body = "It will not be shown again. Only a hash is stored.");
    cui_row(ui, .gap = 8, .align = CUI_ALIGN_CENTER) {
        cui_text(ui, s->agent.token_created_value, .font = CUI_FONT_MONO,
                 .width = CUI_FILL, .nowrap = true);
        cui_copy_button(ui, "copy-token", s->agent.token_created_value);
    }
}
```

Copy button for `target_json` uses either `cui_copy_button` with the buffer or the button + clipboard call above; `cui_copy_button` is confirmed in Orbit.

---


## covered-by-writ (tbd)
- Copy target -> stub copy-to-clipboard!
- Mint token  -> pure/mint-vm-token (assoc :minted)
TBD: prove mint sets :minted to a non-nil string.
