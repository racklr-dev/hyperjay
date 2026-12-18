# Screen 08 — VM Detail: Logs tab

```xml
<wireframe id="vm-detail-logs" route="[:vm id :logs]" theme="dark">
  <meta>
    <title>VM Detail — Logs</title>
    <purpose>
      Aggregated logs for the active VM: backend (jolt-microvm),
      boot, guest kernel, and guest userspace. Filter by source and
      severity. Search across the current buffer. Follow tail is a
      switch. Export and copy are icon buttons. Always available in
      every phase; most useful in :error.
    </purpose>
    <source-tests>
      ui-logs-console-level-filter-segmented,
      ui-logs-search-field-filters,
      logs-source-switch-changes-buffer,
      logs-export-writes-file,
      logs-follow-tail-pins-bottom,
      integration-boot-failure-shows-problems-panel
    </source-tests>
  </meta>

  <layout>
    <region name="logs-region" padding="0" flex="1" column="true">

      <!-- LOGS TOOLBAR ------------------------------------------------ -->
      <logs-toolbar>
        <segmented-control bind=":logs/source" on=":logs/set-source">
          <segment value=":backend" icon="cpu"     label="Backend"
                   badge-bind=":logs/backend-count"/>
          <segment value=":boot"    icon="play"    label="Boot"
                   badge-bind=":logs/boot-count"/>
          <segment value=":kernel"  icon="scroll"  label="Kernel"
                   badge-bind=":logs/kernel-count"/>
          <segment value=":guest"   icon="terminal" label="Guest"
                   badge-bind=":logs/guest-count"/>
        </segmented-control>

        <segmented-control bind=":logs/level" on=":logs/set-level">
          <segment value=":debug" label="Debug"/>
          <segment value=":info"  label="Info"/>
          <segment value=":warn"  label="Warn"/>
          <segment value=":error" label="Error"/>
        </segmented-control>

        <text-field bind=":logs/search" on=":logs/set-search"
                    placeholder="Filter logs"
                    prefix-icon="search"
                    suffix-icon="x" on-suffix=":logs/clear-search"/>

        <spacer flex="1"/>

        <switch bind=":logs/follow?" label="Follow tail"
                on=":logs/set-follow"/>

        <icon-button icon="copy" tooltip="Copy visible logs"
                     on=":logs/copy-visible"/>
        <icon-button icon="download" tooltip="Export logs…"
                     on=":logs/export"/>
        <icon-button icon="trash" tooltip="Clear buffer"
                     danger="true"
                     on=":logs/clear-confirm"/>
      </logs-toolbar>

      <!-- LOG CONSOLE -------------------------------------------------- -->
      <log-console bind=":logs/filtered"
                   on-scroll-to-top=":logs/pause-follow"
                   follow-tail=":logs/follow?"
                   font="mono"
                   wrap="false"
                   empty-when="(empty? (:logs/filtered s))">

        <row>
          <timestamp bind=":row/ts" tone="muted" width="140"/>
          <status-tag bind=":row/level" compact="true" width="60"/>
          <badge bind=":row/source" tone="info" compact="true" width="70"/>
          <message bind=":row/message" wrap="false"/>
          <!-- Rows with :row/stack-trace render a collapsible
               expanded block below them, using Accordion inside LogConsole. -->
          <accordion visible-when=":row/stack-trace?"
                     collapsed="true"
                     label="Stack trace">
            <code-block bind=":row/stack-trace" lang="text"/>
          </accordion>
        </row>
      </log-console>

      <!-- EMPTY STATES ------------------------------------------------- -->
      <empty-state visible-when="(empty? (:logs/list s))"
                   icon="scroll"
                   title="No logs yet"
                   description="Logs appear here once the VM starts producing output."
                   visible-when-bind="(= (:active-vm/phase s) :stopped)"/>

      <empty-state visible-when="(and (seq (:logs/list s))
                                      (empty? (:logs/filtered s)))"
                   icon="filter"
                   title="No logs match the current filter"
                   description="Try a different level, source, or search term."
                   actions="[ghost Clear filters]"
                   on-primary=":logs/clear-filters"/>

      <!-- CLEAR CONFIRM ------------------------------------------------ -->
      <confirm-popover bind=":logs/clear-confirm?" danger="true">
        <title>Clear log buffer?</title>
        <body>This clears the in-memory log view. Files on disk are not deleted.</body>
        <button variant="ghost"  label="Cancel" on=":logs/clear-cancel"/>
        <button variant="danger" label="Clear"  on=":logs/clear"/>
      </confirm-popover>

    </region>
  </layout>

  <bindings>
    <state :logs/list          vector-of log-entry default="[]"/>
    <state :logs/source        keyword default=":backend"/>
    <state :logs/level         keyword default=":info"/>
    <state :logs/search        string default=""/>
    <state :logs/follow?       boolean default="true"/>
    <state :logs/clear-confirm? boolean default="false"/>

    <derived :logs/filtered
      -> (->> (:logs/list s)
              (filter #(= (source %) source-param))
              (filter #(>= (level-rank %) (level-rank level-param)))
              (filter #(str/includes? (message %) search)))/>

    <derived :logs/backend-count -> (count (filter backend-source list))/ >
    <derived :logs/boot-count    -> ... />
    <derived :logs/kernel-count  -> ... />
    <derived :logs/guest-count   -> ... />

    <event :logs/set-source    -> (db/assoc :logs/source k)/>
    <event :logs/set-level     -> (db/assoc :logs/level k)/>
    <event :logs/set-search    -> (db/assoc :logs/search q)/>
    <event :logs/set-follow    -> (db/assoc :logs/follow? b)/>
    <event :logs/copy-visible  -> (clipboard/write! (render-filtered-as-text))/ >
    <event :logs/export        -> (export/choose-and-write! :logs)/ >
    <event :logs/clear-confirm -> (ui/confirm! :logs/clear)/>
    <event :logs/clear         -> (db/assoc :logs/list [])/>
  </bindings>

  <gates>
    <gate test="ui-logs-console-level-filter-segmented"
          evidence="toolbar contains SegmentedControl with 4 level segments; selecting :error removes info/warn/debug rows"/>
    <gate test="ui-logs-search-field-filters"
          evidence="search='Xorg' → filtered count > 0 and every row contains 'Xorg'"/>
    <gate test="logs-source-switch-changes-buffer"
          evidence="source=:kernel → filtered rows all have :row/source=:kernel"/>
    <gate test="logs-export-writes-file"
          evidence="export dispatch → file created on disk with rendered content"/>
    <gate test="logs-follow-tail-pins-bottom"
          evidence="follow?=true + new entry → scrollTop === scrollHeight"/>
    <gate test="integration-boot-failure-shows-problems-panel"
          evidence="backend fails boot → :error phase → Logs tab contains failure excerpt"/>
  </gates>
</wireframe>
```

---

