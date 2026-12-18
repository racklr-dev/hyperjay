# Screen 02 — Fleet / Home

```xml
<wireframe id="fleet-home" route=":fleet" theme="dark">
  <meta>
    <title>Fleet</title>
    <purpose>
      Landing screen when no VM is selected, or when the user clicks
      "Fleet" in the breadcrumb. Shows host capacity, a filterable
      table of VMs with per-row quick actions, and a primary CTA to
      create a new VM. Selecting a row routes to VM Detail.
    </purpose>
    <source-tests>
      fleet-empty-state-when-no-vms,
      fleet-row-shows-status-tag,
      fleet-row-context-menu-has-start-stop-clone-delete,
      fleet-click-selects-and-routes-detail,
      fleet-new-vm-button-opens-wizard
    </source-tests>
  </meta>

  <layout>
    <region name="fleet-main" padding="24">

      <!-- HOST CAPACITY STRIP ----------------------------------------- -->
      <card id="host-metrics-card">
        <metric label="Host CPU"    bind=":host/cpu-pct"    unit="%"   sparkline=":host/cpu-history"/>
        <metric label="Host RAM"    bind=":host/ram-used"   unit="GiB"
                max=":host/ram-total" meter="true"/>
        <metric label="Disk free"   bind=":host/disk-free"  unit="GiB"
                max=":host/disk-total" meter="true"/>
        <metric label="VMs running" bind=":fleet/running-count"/>
      </card>

      <!-- FILTER BAR --------------------------------------------------- -->
      <data-grid-toolbar>
        <text-field bind=":fleet/search" on=":fleet/set-search"
                    placeholder="Filter by name or image"
                    prefix-icon="search"
                    suffix-icon="x" on-suffix=":fleet/clear-search"/>
        <segmented-control bind=":fleet/filter-status"
                           on=":fleet/set-filter-status">
          <segment value=":all"     label="All"/>
          <segment value=":running" label="Running"/>
          <segment value=":stopped" label="Stopped"/>
          <segment value=":error"   label="Error"/>
        </segmented-control>
        <spacer flex="1"/>
        <button variant="primary" icon="plus"
                label="New VM" key="Cmd/Ctrl+N"
                on=":routes/open-new-vm"/>
      </data-grid-toolbar>

      <!-- VM TABLE ----------------------------------------------------- -->
      <table bind=":fleet/filtered-vms"
             selected=":fleet/selected-id"
             on-select=":fleet/select"
             on-double-click=":fleet/open-detail"
             on-context-menu=":fleet/open-context-menu"
             empty-when="(empty? (:fleet/filtered-vms s))">

        <column id="status" width="32"  header="">
          <status-dot bind=":row/phase" on=":vm/quick-toggle-power"
                      tooltip="Click to start or stop"/>
        </column>

        <column id="name" width="auto" header="Name" sortable="true">
          <row>
            <icon bind=":row/os-icon"/>
            <label bind=":row/name" weight="semibold"/>
          </row>
        </column>

        <column id="image" width="auto" header="Image" sortable="true">
          <label bind=":row/image" tone="muted"/>
        </column>

        <column id="phase" width="120" header="State" sortable="true">
          <status-tag bind=":row/phase"/>
        </column>

        <column id="resources" width="120" header="Resources">
          <label bind=":row/resources-summary"/>
            <!-- "2 vCPU · 1 GiB" -->
        </column>

        <column id="uptime" width="100" header="Uptime">
          <label bind=":row/uptime"/>
        </column>

        <column id="actions" width="120" header="">
          <icon-button icon="play" tooltip="Start"
                       visible-when="(= (:row/phase s) :stopped)"
                       on=":vm/start"/>
          <icon-button icon="stop" tooltip="Stop"
                       visible-when="(:row/phase s #{:running :booting})"
                       on=":vm/stop"/>
          <icon-button icon="pause" tooltip="Pause"
                       visible-when="(= (:row/phase s) :running)"
                       on=":vm/pause"/>
          <icon-button icon="camera" tooltip="Snapshot"
                       on=":vm/snapshot"/>
          <icon-button icon="more-horizontal" tooltip="More actions"
                       on=":fleet/open-row-menu"/>
        </column>

        <context-menu on=":fleet/context-action">
          <item label="Start"   icon="play"
                disabled-when="(not= (:row/phase s) :stopped)"
                on=":vm/start"/>
          <item label="Stop"    icon="stop"
                disabled-when="(not (:row/phase s #{:running :booting}))"
                on=":vm/stop"/>
          <item label="Pause"   icon="pause"
                disabled-when="(not= (:row/phase s) :running)"
                on=":vm/pause"/>
          <item label="Resume"  icon="play"
                disabled-when="(not= (:row/phase s) :paused)"
                on=":vm/resume"/>
          <item label="Reboot"  icon="refresh"
                disabled-when="(not= (:row/phase s) :running)"
                on=":vm/reboot"/>
          <separator/>
          <item label="Snapshot…"          icon="camera"  on=":vm/snapshot"/>
          <item label="Clone…"             icon="copy"    on=":vm/clone"/>
          <item label="Show in file manager" icon="folder" on=":vm/reveal"/>
          <separator/>
          <item label="Delete…" icon="trash" danger="true" on=":vm/delete-confirm"/>
        </context-menu>
      </table>

      <!-- EMPTY STATE — no VMs at all ---------------------------------- -->
      <empty-state visible-when="(empty? (:fleet/vms s))"
                   icon="server"
                   title="No virtual machines yet"
                   description="Create your first VM from an OCI image or a local disk."
                   actions="[primary Create VM, ghost Import from UTM…]"
                   on-primary=":routes/open-new-vm"
                   on-secondary=":fleet/import-utm"/>

      <!-- EMPTY STATE — filtered to zero --------------------------------- -->
      <empty-state visible-when="(and (seq (:fleet/vms s))
                                      (empty? (:fleet/filtered-vms s)))"
                   icon="filter"
                   title="No VMs match the current filter"
                   description="Try a different search or clear the filter."
                   actions="[ghost Clear filter]"
                   on-primary=":fleet/clear-filter"/>

      <!-- DELETE CONFIRMATION (per-row) ---------------------------------- -->
      <confirm-popover bind=":fleet/delete-confirm-id" danger="true">
        <title>Delete "<span bind=':fleet/delete-confirm-name'/>"?</title>
        <body>This removes the VM definition and its disk image. This cannot be undone.</body>
        <button variant="ghost"   label="Cancel" on=":vm/delete-cancel"/>
        <button variant="danger"  label="Delete" on=":vm/delete-confirm"/>
      </confirm-popover>

    </region>
  </layout>

  <bindings>
    <state :fleet/search            string  default=""/>
    <state :fleet/filter-status     keyword default=":all"/>
    <state :fleet/selected-id       string or nil default="nil"/>
    <state :fleet/delete-confirm-id string or nil default="nil"/>

    <derived :fleet/filtered-vms
      -> (->> (:fleet/vms s)
              (filter (fn [vm] (or (= :all filter-status)
                                   (= (vm :phase) filter-status))))
              (filter (fn [vm] (or (str/blank? search)
                                   (str/includes? (vm :name) search)
                                   (str/includes? (vm :image) search))))
              sort-by-something)/>

    <event :fleet/select           -> (db/assoc :fleet/selected-id id)/>
    <event :fleet/open-detail      -> (routes/push [:vm id :display])/>
    <event :fleet/clear-search     -> (db/assoc :fleet/search "")/>
    <event :fleet/clear-filter     -> (db/assoc :fleet/filter-status :all)/>
    <event :fleet/open-row-menu    -> (ui/context-menu! :fleet/context-action id)/>
    <event :vm/delete-confirm      -> (lifecycle/delete! id)/>
    <event :vm/delete-cancel       -> (db/assoc :fleet/delete-confirm-id nil)/>
  </bindings>

  <gates>
    <gate test="fleet-empty-state-when-no-vms"
          evidence="with vms=[], tree contains EmptyState with 'No virtual machines yet'"/>
    <gate test="fleet-row-shows-status-tag"
          evidence="each row renders exactly one StatusTag bound to :row/phase"/>
    <gate test="fleet-click-selects-and-routes-detail"
          evidence="click row N → state :route=[ :vm id :display ]"/>
    <gate test="fleet-row-context-menu-has-start-stop-clone-delete"
          evidence="context menu items = 8, contains Start/Stop/Clone/Delete"/>
  </gates>
</wireframe>
```

---

