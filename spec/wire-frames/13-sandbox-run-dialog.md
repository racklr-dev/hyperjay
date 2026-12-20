# sandbox-run-dialog

> Split out of ADDITIONAL-FEATURES.md §1.3–1.4 — Run forward sandbox dialog

## 1.3 Wireframe — `sandbox-run-dialog`

```xml
<wireframe id="sandbox-run-dialog" route=":overlay" theme="dark">
  <meta>
    <title>Run forward sandbox</title>
    <purpose>
      Create a jolt-sandbox exec against the active VM. Args are a
      JSON array, kwargs a JSON object. Validated before Run is
      enabled. Runs in an isolated microVM, not on the host.
    </purpose>
    <source-tests>
      sandbox-dialog-validates-json-args-kwargs,
      sandbox-run-dispatches-backend,
      sandbox-dialog-defaults-network-off
    </source-tests>
  </meta>

  <dialog bind=":sandboxes/run-dialog-open?"
          modal="true" width="660"
          title="Run forward sandbox"
          on-dismiss=":sandboxes/close-run-dialog">

    <text-field label="Name (optional)"
                bind=":sandboxes/draft/name"
                placeholder="e.g. forward-batch-7"/>

    <row gap="12">
      <select label="Runtime"
              bind=":sandboxes/draft/runtime"
              options=":active-vm/sandbox-runtimes"
              on-change=":sandboxes/set-draft-runtime"/>
      <text-field label="Library / entrypoint"
                  bind=":sandboxes/draft/entrypoint"
                  placeholder="model_server:forward or my.ns/forward"
                  font="mono"
                  width="fill"/>
    </row>

    <section title="Args (JSON array)">
      <code-editor bind=":sandboxes/draft/args-json"
                   on-change=":sandboxes/set-draft-args"
                   lang="json" rows="4" placeholder="[]"/>
      <helper-text visible-when=":sandboxes/draft/args-err"
                   tone="danger"
                   bind=":sandboxes/draft/args-err"/>
    </section>

    <section title="Kwargs (JSON object)">
      <code-editor bind=":sandboxes/draft/kwargs-json"
                   on-change=":sandboxes/set-draft-kwargs"
                   lang="json" rows="4" placeholder="{}"/>
      <helper-text visible-when=":sandboxes/draft/kwargs-err"
                   tone="danger"
                   bind=":sandboxes/draft/kwargs-err"/>
    </section>

    <accordion label="Limits, network and mounts" collapsed="true">
      <row gap="12">
        <number-field label="vCPUs" bind=":sandboxes/draft/vcpus"
                      min="1" max="16" step="1"/>
        <scrub-field label="Memory (MiB)" bind=":sandboxes/draft/memory-mib"
                     min="128" max="32768" step="128"/>
        <number-field label="Timeout (s)" bind=":sandboxes/draft/timeout-sec"
                      min="1" max="3600" step="1"/>
      </row>
      <switch label="Allow network"
              bind=":sandboxes/draft/network?"
              on-change=":sandboxes/set-draft-network"/>
      <helper-text>Off by default. Enable if the forward call downloads a model.</helper-text>

      <section title="Mounts from this VM">
        <checkbox bind=":sandboxes/draft/mounts"
                  options=":active-vm/shares"
                  on-change=":sandboxes/set-draft-mounts"/>
      </section>

      <section title="Environment">
        <key-value-editor bind=":sandboxes/draft/env"
                          on-change=":sandboxes/set-draft-env"/>
      </section>
    </accordion>

    <alert tone="info"
           title="Isolated microVM"
           body="The sandbox uses this VM's OCI image but runs with its own resource limits. Host filesystems are not exposed except selected shares."/>

    <footer>
      <button variant="ghost" label="Cancel"
              on=":sandboxes/close-run-dialog"/>
      <spacer flex="1"/>
      <confirm-button variant="primary"
                      label="Run sandbox"
                      disabled-when="(not (:sandboxes/draft/valid? s))"
                      on=":sandboxes/run"/>
    </footer>
  </dialog>
</wireframe>
```

## 1.4 C lowering (CUI)

```c
/* validation computed every frame from the draft buffers */
static bool json_is_array(const char *s);
static bool json_is_object(const char *s);

static void sandbox_run_dialog(cui_ctx *ui, app_state *s) {
    if (!s->sandboxes.run_dialog_open) return;
    sb_draft *d = &s->sandboxes.draft;
    d->args_ok   = json_is_array(d->args_json);
    d->kwargs_ok = json_is_object(d->kwargs_json);
    d->valid     = d->entrypoint[0] && d->args_ok && d->kwargs_ok;

    cui_dialog(ui, "Run forward sandbox", &s->sandboxes.run_dialog_open, .width = 660) {
        cui_input(ui, "name", d->name, sizeof d->name, .placeholder = "e.g. forward-batch-7");
        cui_row(ui, .gap = 12) {
            cui_select(ui, "runtime", runtimes, n_runtimes, &d->runtime_idx);
            cui_input(ui, "entry", d->entrypoint, sizeof d->entrypoint,
                      .placeholder = "model_server:forward", .font = CUI_FONT_MONO,
                      .width = CUI_FILL);
        }
        /* args / kwargs editors — verify cui_code_editor / cui_textarea */
        cui_code_editor(ui, "args", d->args_json, sizeof d->args_json,
                        .lang = "json", .rows = 4);
        if (!d->args_ok)
            cui_text(ui, "Args must be a JSON array, e.g. [1, \"a\"]",
                     .size = 12, .color = CUI_COLOR_DANGER);
        cui_code_editor(ui, "kwargs", d->kwargs_json, sizeof d->kwargs_json,
                        .lang = "json", .rows = 4);
        if (!d->kwargs_ok)
            cui_text(ui, "Kwargs must be a JSON object, e.g. {\"temperature\": 0.2}",
                     .size = 12, .color = CUI_COLOR_DANGER);

        cui_accordion(ui, "Limits, network and mounts") {
            cui_switch(ui, "Allow network", &d->network);
            /* mounts checkbox list from active VM shares */
        }

        cui_row(ui, .width = CUI_FILL, .align = CUI_ALIGN_CENTER) {
            if (cui_button(ui, "Cancel", .variant = CUI_BUTTON_GHOST))
                s->sandboxes.run_dialog_open = false;
            cui_spacer(ui);
            if (d->valid &&
                cui_button(ui, "Run sandbox", .icon = CUI_ICON_ZAP,
                           .variant = CUI_BUTTON_PRIMARY, .size = CUI_SIZE_SM)) {
                supervisor_create_sandbox(s, d);
                s->sandboxes.run_dialog_open = false;
            }
        }
    }
}
```

If the confirmed `cui_dialog`/`cui_code_editor` symbols are missing, fall back to `cui_sheet` and a `cui_scroll` + mono `cui_text` editor buffer; add that mapping to `harness.db` as a compose task.

---


## covered-by-writ (tbd)
- Run sandbox -> pure/run-sandbox (draft map guard)
TBD: prove draft-with-bad-shape returns st unchanged.
