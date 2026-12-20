# vm-detail-sandboxes

> Split out of ADDITIONAL-FEATURES.md §1.1–1.2 — VM Detail — Sandboxes tab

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


## covered-by-writ (tbd)
Action side effects isolated as pure formalisms in hyperjay.wire-frames.pure:
- run-sandbox  -> pure/run-sandbox   (conj sandbox, guard map?)
- cancel       -> pure/cancel-sandbox (remove by id)
- rerun        -> pure/rerun-sandbox  (clone by id)
TBD: prove count-monotonic + id-preserving laws.
