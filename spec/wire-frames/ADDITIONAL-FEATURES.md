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

## 1.1 Data model

```c
typedef enum { SB_QUEUED, SB_BOOTING, SB_RUNNING, SB_SUCCEEDED, SB_FAILED, SB_CANCELLED } sb_phase;

typedef struct {
    char id[32];            /* sb-01H... */
    char name[64];
    char vm_id[32];         /* parent VM */
    char runtime[24];       /* python | clojure | node | bash */
    char entrypoint[128];   /* "model_server:forward" or "my.ns/forward" */
    char args_json[1024];   /* JSON array */
    char kwargs_json[2048]; /* JSON object */
    int  vcpus, memory_mib, timeout_sec;
    bool network;
    struct { char share[64]; char path[128]; bool read_only; } mounts[8];
    int  mounts_n;
    char env_kv[16][2][64]; int env_n;
    sb_phase phase;
    char *logs; size_t logs_len;
    char *result_json;      /* JSON returned by the exec */
    double started_at, finished_at;
} sandbox_run;

/* in app_state */
struct {
    sandbox_run *items; int count, cap;
    int selected_idx;
    bool sheet_open;
    bool run_dialog_open;
    struct { /* draft */ char name[64], runtime[24], entrypoint[128],
              args_json[1024], kwargs_json[2048], name_err[128],
              args_err[128], kwargs_err[128];
              int vcpus, memory_mib, timeout_sec; bool network;
              uint32_t mounts_mask; char env_json[1024]; } draft;
    bool draft_valid;
} sandboxes;
```

Supervisor side: `(jolt-sandbox/exec! {:image ..., :runtime ..., :entrypoint ..., :args ..., :kwargs ..., :limits ..., :network? ..., :mounts ...})` returns a sandbox handle; supervisor streams logs and final result.

## 1.2 Wireframe — `vm-detail-sandboxes` (new document tab)

```xml
<wireframe id="vm-detail-sandboxes" route="[:vm id :sandboxes]" theme="dark">
  <meta>
    <title>VM Detail — Sandboxes</title>
    <purpose>
      Run and monitor jolt-sandbox forward microVMs attached to this VM.
      A sandbox inherits the VM's OCI image and optionally its shared
      folders, runs one exec with args/kwargs, and returns JSON.
    </purpose>
    <source-tests>
      ui-sandboxes-empty-state-with-cta,
      ui-sandboxes-table-renders-status-and-actions,
      sandbox-dialog-validates-json-args-kwargs,
      sandbox-run-dispatches-backend,
      sandbox-logs-stream-into-console,
      sandbox-result-renders-json-viewer,
      sandbox-cancel-and-rerun
    </source-tests>
  </meta>

  <layout>
    <region name="sandboxes-region" padding="24" max-width="1080">

      <section-header>
        <title>Sandboxes</title>
        <subtitle bind=":active-vm/name" tone="muted"/>
        <spacer flex="1"/>
        <copy-button bind=":active-vm/agent-urls/sandboxes"
                     tooltip="Copy sandbox API URL"/>
        <button variant="primary" icon="zap"
                label="New sandbox" key="Cmd/Ctrl+Shift+S"
                disabled-when="(:active-vm/phase s #{:stopped :error})"
                on=":sandbox/open-run-dialog"/>
      </section-header>

      <filter-bar visible-when="(> (count (:sandboxes/items s)) 4)">
        <segmented-control bind=":sandboxes/filter-phase"
                           on=":sandboxes/set-filter">
          <segment value=":all"       label="All"/>
          <segment value=":running"   label="Running"/>
          <segment value=":succeeded" label="Completed"/>
          <segment value=":failed"    label="Failed"/>
        </segmented-control>
        <text-field bind=":sandboxes/search" on=":sandboxes/set-search"
                    placeholder="Filter by name or entrypoint"
                    prefix-icon="search"
                    suffix-icon="x" on-suffix=":sandboxes/clear-search"/>
      </filter-bar>

      <table bind=":sandboxes/filtered"
             selected=":sandboxes/selected-idx"
             on-select=":sandboxes/select"
             on-context-menu=":sandboxes/open-context-menu"
             empty-when="(empty? (:sandboxes/items s))">

        <column id="status" width="32">
          <state-case phase=":queued|:booting|:running">
            <status-spinner size="sm"/>
          </state-case>
          <state-case phase=":succeeded|:failed|:cancelled">
            <status-dot bind=":row/phase"/>
          </state-case>
        </column>

        <column id="name" header="Sandbox" width="auto" sortable="true">
          <row>
            <label bind=":row/display-name" weight="semibold" nowrap="true"/>
            <label bind=":row/id" font="mono" size="11" tone="muted"/>
          </row>
        </column>

        <column id="runtime" header="Runtime" width="100">
          <badge bind=":row/runtime" tone="teal"/>
        </column>

        <column id="entry" header="Entrypoint" width="auto">
          <label bind=":row/entrypoint" font="mono" size="12" nowrap="true"/>
        </column>

        <column id="phase" header="State" width="120">
          <status-tag bind=":row/phase"/>
        </column>

        <column id="duration" header="Duration" width="90">
          <label bind=":row/duration-text" align="right" tone="muted"/>
        </column>

        <column id="created" header="Created" width="150">
          <label bind=":row/created-at" tone="muted"/>
        </column>

        <column id="actions" width="140">
          <icon-button icon="scroll" tooltip="View logs/result"
                       on=":sandboxes/open-sheet"/>
          <icon-button icon="x" tooltip="Cancel"
                       visible-when="(:row/phase s #{:queued :booting :running})"
                       on=":sandbox/cancel"/>
          <icon-button icon="refresh-cw" tooltip="Rerun"
                       visible-when="(:row/phase s #{:succeeded :failed :cancelled})"
                       on=":sandbox/rerun"/>
          <icon-button icon="trash" tooltip="Delete record" danger="true"
                       on=":sandbox/delete"/>
        </column>

        <context-menu on=":sandboxes/context-action">
          <item label="Open logs" icon="scroll" on=":sandboxes/open-sheet"/>
          <item label="Copy sandbox ID" icon="copy" on=":sandbox/copy-id"/>
          <item label="Rerun with same args" icon="refresh-cw"
                disabled-when="(:row/phase s #{:queued :booting :running})"
                on=":sandbox/rerun"/>
          <item label="Copy result JSON" icon="copy"
                visible-when="(= (:row/phase s) :succeeded)"
                on=":sandbox/copy-result"/>
          <separator/>
          <item label="Cancel" icon="x" danger="true"
                visible-when="(:row/phase s #{:queued :booting :running})"
                on=":sandbox/cancel"/>
          <item label="Delete record" icon="trash" danger="true"
                on=":sandbox/delete-confirm"/>
        </context-menu>
      </table>

      <empty-state visible-when="(empty? (:sandboxes/items s))"
                   icon="zap"
                   title="No sandboxes yet"
                   description="Run a jolt-sandbox forward microVM against this VM's image."
                   actions="[primary Run forward sandbox]"
                   on-primary=":sandbox/open-run-dialog"/>

      <!-- DETAIL SHEET -------------------------------------------------- -->
      <sheet bind=":sandboxes/sheet-open?"
             side="right" size="480"
             title-bind=":sandboxes/selected/display-name"
             on-dismiss=":sandboxes/close-sheet">
        <row gap="8" align="center">
          <status-tag bind=":sandboxes/selected/phase"/>
          <badge bind=":sandboxes/selected/runtime" tone="teal"/>
          <spacer flex="1"/>
          <icon-button icon="x" tooltip="Cancel"
                       visible-when="(:sandboxes/selected/phase s #{:queued :booting :running})"
                       on=":sandbox/cancel"/>
          <icon-button icon="refresh-cw" tooltip="Rerun"
                       visible-when="(:sandboxes/selected/phase s #{:succeeded :failed :cancelled})"
                       on=":sandbox/rerun"/>
          <icon-button icon="copy" tooltip="Copy result JSON"
                       visible-when="(= (:sandboxes/selected/phase s) :succeeded)"
                       on=":sandbox/copy-result"/>
        </row>

        <tabs bind=":sandboxes/sheet-tab" on=":sandboxes/set-sheet-tab">
          <tab id="logs"   icon="scroll" label="Logs"/>
          <tab id="result" icon="check"  label="Result"/>
          <tab id="config" icon="sliders" label="Config"/>
        </tabs>

        <state-case tab=":logs">
          <log-console bind=":sandboxes/selected/log-stream"
                       follow-tail="true"
                       font="mono"
                       empty-when="(empty? (:sandboxes/selected/log-stream s))"/>
          <empty-state visible-when="(empty? (:sandboxes/selected/log-stream s))"
                       icon="scroll"
                       title="No output yet"
                       description-bind=":sandboxes/selected/log-empty-hint"/>
        </state-case>

        <state-case tab=":result">
          <state-case phase=":succeeded">
            <json-viewer bind=":sandboxes/selected/result-json"
                         lang="json" copy-button="true"/>
          </state-case>
          <alert visible-when="(= (:sandboxes/selected/phase s) :failed)"
                 tone="danger"
                 title="Sandbox failed"
                 body-bind=":sandboxes/selected/error-excerpt"/>
          <empty-state visible-when="(:sandboxes/selected/phase s #{:queued :booting :running})"
                       icon="zap"
                       title="Sandbox still running"
                       description="The result appears here when the exec completes."/>
        </state-case>

        <state-case tab=":config">
          <property-inspector>
            <prop label="Sandbox ID"  bind=":sandboxes/selected/id"/>
            <prop label="Parent VM"   bind=":sandboxes/selected/vm-id"/>
            <prop label="Image"       bind=":sandboxes/selected/image"/>
            <prop label="Runtime"     bind=":sandboxes/selected/runtime"/>
            <prop label="Entrypoint"  bind=":sandboxes/selected/entrypoint"/>
            <prop label="Args"        bind=":sandboxes/selected/args-json"/>
            <prop label="Kwargs"      bind=":sandboxes/selected/kwargs-json"/>
            <prop label="vCPUs"       bind=":sandboxes/selected/vcpus"/>
            <prop label="Memory"      bind=":sandboxes/selected/memory-mib" unit="MiB"/>
            <prop label="Timeout"     bind=":sandboxes/selected/timeout-sec" unit="s"/>
            <prop label="Network"     bind=":sandboxes/selected/network?"/>
            <prop label="Mounts"      bind=":sandboxes/selected/mounts-summary"/>
            <prop label="Started"     bind=":sandboxes/selected/started-at"/>
            <prop label="Finished"    bind=":sandboxes/selected/finished-at"/>
          </property-inspector>
        </state-case>
      </sheet>

      <confirm-popover bind=":sandboxes/delete-confirm-id" danger="true">
        <title>Delete sandbox record?</title>
        <body>Logs and result JSON for this sandbox will be discarded.</body>
        <button variant="ghost" label="Cancel" on=":sandbox/delete-cancel"/>
        <button variant="danger" label="Delete" on=":sandbox/delete-confirm"/>
      </confirm-popover>

    </region>
  </layout>

  <bindings>
    <state :sandboxes/items         vector-of sandbox-run default="[]"/>
    <state :sandboxes/filter-phase  keyword default=":all"/>
    <state :sandboxes/search        string default=""/>
    <state :sandboxes/selected-idx  int or nil default="nil"/>
    <state :sandboxes/sheet-open?   boolean default="false"/>
    <state :sandboxes/sheet-tab     keyword default=":logs"/>

    <derived :sandboxes/filtered
      -> (->> items (filter phase-matches) (filter text-matches) sort-newest)/>
    <derived :sandboxes/selected  -> (nth items selected-idx)/>

    <event :sandbox/open-run-dialog -> (db/assoc :sandboxes/run-dialog-open? true)/>
    <event :sandbox/cancel          -> (supervisor/cancel-sandbox! id)/>
    <event :sandbox/rerun           -> (supervisor/rerun-sandbox! id)/>
    <event :sandbox/delete-confirm  -> (supervisor/delete-sandbox! id)/>
    <event :sandboxes/open-sheet    -> (db/assoc :sandboxes/selected-idx i :sandboxes/sheet-open? true)/>
    <event :sandbox/copy-result     -> (clipboard/write! result-json)/>
  </bindings>

  <gates>
    <gate test="ui-sandboxes-empty-state-with-cta" evidence="items=[] → EmptyState + 'Run forward sandbox' button"/>
    <gate test="ui-sandboxes-table-renders-status-and-actions" evidence="each row has StatusTag + Logs/Cancel/Rerun IconButtons"/>
    <gate test="sandbox-logs-stream-into-console" evidence="supervisor emits log bytes → LogConsole receives them"/>
  </gates>
</wireframe>
```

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

# 2) Nix flakes → OCI image

## 2.1 Pipeline model

The supervisor runs a flake build in a disposable sandbox microVM (same mechanism as feature 1):

1. Resolve base OCI image → rootfs layer.
2. Add Nix store layer with flake source (`URL` | `Path` | `Inline flake.nix`).
3. Run `nix build <outputs> --no-link --print-out-paths` inside the sandbox; network off unless "Allow network" or substituters set.
4. Commit result as derived OCI image:
   - ref: `hyperjay/<base>+flake:<short-hash>` or a user tag
   - metadata: `{parent, flake: {source, outputs, lock_hash}, build: {log, size, digest}}`
5. Derived images appear in the image catalog with a "Nix flake" badge and lineage.

```c
typedef struct {
    bool open;
    char base_image[128];
    flake_source_kind kind;      /* URL | PATH | INLINE */
    char url[512];
    char path[512];
    char inline_nix[8192];
    char outputs[4][128]; int outputs_n;
    char output_draft[128];
    bool allow_network, use_cache;
    char substituters[256];
    bool building;
    float progress;
    char *log; size_t log_len;
    char error[512];
    char result_image[160];
    char result_digest[80];
    char result_size[32];
} flake_build;
```

## 2.2 Wireframe — `image-flake-builder` (dialog)

```xml
<wireframe id="image-flake-builder" route=":overlay" theme="dark">
  <meta>
    <title>Extend image with Nix flake</title>
    <purpose>
      Attach a flake to an OCI image, build its outputs in a sandbox,
      and register the result as a derived image usable by VMs.
      Opened from wizard Step 2 ("Add Nix flake…"), Inspector image
      section, or an image catalog row action.
    </purpose>
    <source-tests>
      flake-builder-url-path-inline-validation,
      flake-build-streams-log-and-creates-derived-image,
      flake-result-use-as-image-updates-wizard,
      flake-build-network-default-off,
      flake-build-runs-in-sandbox
    </source-tests>
  </meta>

  <dialog bind=":flake/builder-open?"
          modal="true" width="720"
          title="Extend image with Nix flake"
          on-dismiss=":flake/close">

    <property-inspector>
      <prop label="Base image" bind=":flake/base-image"/>
    </property-inspector>

    <segmented-control label="Flake source"
                       bind=":flake/source-kind"
                       on-change=":flake/set-source-kind">
      <segment value=":url"    icon="link" label="URL"/>
      <segment value=":path"   icon="folder" label="Path"/>
      <segment value=":inline" icon="code" label="Inline"/>
    </segmented-control>

    <state-case source-kind=":url">
      <text-field bind=":flake/url"
                  on-change=":flake/set-url"
                  font="mono"
                  placeholder="github:owner/repo#pkg or https://…/flake.nix"/>
    </state-case>

    <state-case source-kind=":path">
      <row gap="8" align="center">
        <label bind=":flake/path" font="mono" width="fill"/>
        <button variant="ghost" icon="folder" label="Choose…"
                on=":flake/pick-path"/>
      </row>
      <file-picker visible-when=":flake/picking-path?"
                   mode="file"
                   accept="[flake.nix]"
                   on-select=":flake/set-path"
                   on-cancel=":flake/cancel-pick"/>
    </state-case>

    <state-case source-kind=":inline">
      <code-editor bind=":flake/inline-nix"
                   on-change=":flake/set-inline"
                   lang="nix" rows="12"
                   placeholder="{ description = \"my flake\"; outputs = ...; }"/>
      <button variant="ghost" icon="plus"
              label="Insert minimal flake template"
              on=":flake/insert-template"/>
    </state-case>

    <section title="Outputs">
      <row gap="8" align="center">
        <text-field bind=":flake/output-draft"
                    on-change=":flake/set-output-draft"
                    font="mono"
                    placeholder="packages.x86_64-linux.default"
                    width="fill"/>
        <button variant="ghost" icon="plus" label="Add"
                disabled-when="(str/blank? (:flake/output-draft s))"
                on=":flake/add-output"/>
      </row>
      <chips bind=":flake/outputs" on-remove=":flake/remove-output"/>
      <helper-text visible-when="(zero? (:flake/outputs-count s))">
        No outputs selected. The flake's default package is built if supported.
      </helper-text>
    </section>

    <accordion label="Build options" collapsed="true">
      <switch label="Allow network during build"
              bind=":flake/allow-network?"
              on-change=":flake/set-allow-network"/>
      <switch label="Use binary cache"
              bind=":flake/use-cache?"
              on-change=":flake/set-use-cache"/>
      <text-field label="Extra substituters"
                  bind=":flake/substituters"
                  font="mono"
                  placeholder="https://cache.nixos.org"/>
    </accordion>

    <alert tone="warning"
           title="Flakes execute untrusted build code"
           body="Builds run in a disposable sandbox microVM with CPU/memory limits. Network is off by default."/>

    <progress visible-when=":flake/building?"
              bind=":flake/progress"/>

    <log-console visible-when="(:flake/log s)"
                 bind=":flake/log"
                 follow-tail="true"
                 font="mono"/>

    <alert tone="danger"
           visible-when=":flake/error"
           title="Flake build failed"
           body-bind=":flake/error"/>

    <card visible-when=":flake/result-image">
      <metric label="New image" bind=":flake/result-image" font="mono"/>
      <metric label="Digest"    bind=":flake/result-digest" font="mono"/>
      <metric label="Size"      bind=":flake/result-size"/>
      <row gap="8" align="center">
        <button variant="primary" icon="check"
                label="Use as image"
                on=":flake/use-result"/>
        <copy-button bind=":flake/result-image"
                     tooltip="Copy image ref"/>
      </row>
    </card>

    <footer>
      <button variant="ghost" label="Close" on=":flake/close"/>
      <spacer flex="1"/>
      <confirm-button variant="primary"
                      label="Build flake image"
                      disabled-when="(or (:flake/building? s)
                                         (not (:flake/valid? s)))"
                      on=":flake/build"/>
    </footer>
  </dialog>
</wireframe>
```

Hooks into existing screens:

```xml
<!-- Wizard Step 2 — under the image combobox and preset section -->
<accordion label="Extend with Nix flake (optional)" collapsed="true">
  <helper-text>Add packages or a devShell from a flake to this image.</helper-text>
  <button variant="ghost" icon="box"
          label="Open flake builder…"
          on=":flake/open-builder-for-wizard"/>
  <chips visible-when=":new-vm/flake" bind=":new-vm/flake-summary"
         on-remove=":new-vm/remove-flake"/>
</accordion>

<!-- Inspector → Image property / accordion section -->
<accordion-section id="image-flake" title="Nix flake">
  <property-inspector>
    <prop label="Flake source" bind=":active-vm/flake-source"/>
    <prop label="Outputs"      bind=":active-vm/flake-outputs"/>
    <prop label="Derived ref"  bind=":active-vm/image"/>
  </property-inspector>
  <button variant="ghost" icon="box"
          label="Extend with Nix flake…"
          on=":flake/open-builder-for-vm"/>
</accordion-section>
```

## 2.3 C lowering snippets

```c
/* build log streaming */
if (s->flake.log_len)
    cui_log_console(ui, "flake-log", s->flake.log, s->flake.log_len,
                    .follow_tail = true, .font = CUI_FONT_MONO);

/* result card */
if (s->flake.result_image[0]) {
    cui_card(ui, .pad = 14, .gap = 8) {
        cui_text(ui, "New image", .size = 12, .color = CUI_COLOR_TEXT_SECONDARY);
        cui_row(ui, .gap = 8, .align = CUI_ALIGN_CENTER) {
            cui_text(ui, s->flake.result_image, .font = CUI_FONT_MONO,
                     .width = CUI_FILL, .nowrap = true);
            cui_copy_button(ui, "copy-flake-ref", s->flake.result_image);
        }
        if (cui_button(ui, "Use as image", .icon = CUI_ICON_CHECK,
                       .variant = CUI_BUTTON_PRIMARY, .size = CUI_SIZE_SM))
            flake_use_as_image(s);
    }
}
```

Security gate: `flake-build-network-default-off` and `flake-build-runs-in-sandbox` are mandatory — the UI must never expose a build path that runs `nix` on the host.

---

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
