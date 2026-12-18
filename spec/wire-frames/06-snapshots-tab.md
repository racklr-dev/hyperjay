# Screen 06 — VM Detail: Snapshots tab

```xml
<wireframe id="vm-detail-snapshots" route="[:vm id :snapshots]" theme="dark">
  <meta>
    <title>VM Detail — Snapshots</title>
    <purpose>
      Snapshot history for the active VM. Create a snapshot from the
      current state, restore to any prior snapshot, delete snapshots
      with confirmation. Restore and delete always go through a
      ConfirmPopover. Delete offers an UndoToast. Snapshots are
      rejected while the VM is booting.
    </purpose>
    <source-tests>
      ui-snapshots-empty-state-with-cta,
      ui-snapshots-list-row-restore-delete-confirm,
      snapshots-create-adds-with-timestamp,
      snapshots-delete-removes,
      snapshots-restore-requires-confirm,
      snapshots-rejected-while-booting,
      snapshots-empty-view-model
    </source-tests>
  </meta>

  <layout>
    <region name="snapshots-region" padding="24" max-width="960">

      <!-- HEADER + PRIMARY ACTION ------------------------------------- -->
      <snapshots-header>
        <title>Snapshots</title>
        <subtitle bind=":active-vm/name" tone="muted"/>
        <spacer flex="1"/>

        <!-- Create is disabled while booting, errored, or creating. -->
        <button variant="primary" icon="camera"
                label="Create snapshot"
                key="Cmd/Ctrl+S"
                disabled-when="(:active-vm/phase s #{:booting :error})"
                on=":snapshot/create"/>
      </snapshots-header>

      <!-- IN-PROGRESS STRIP ------------------------------------------- -->
      <progress visible-when=":snapshots/creating?"
                bind=":snapshots/create-progress"
                label-bind=":snapshots/create-phase"/>
        <!-- "Freezing guest filesystems", "Writing qcow2 delta" -->

      <!-- FILTER + SORT ---------------------------------------------- -->
      <filter-bar visible-when="(> (count (:snapshots/list s)) 4)">
        <text-field bind=":snapshots/search"
                    on=":snapshots/set-search"
                    placeholder="Filter snapshots by name"
                    prefix-icon="search"
                    suffix-icon="x" on-suffix=":snapshots/clear-search"/>
        <segmented-control bind=":snapshots/sort"
                           on=":snapshots/set-sort">
          <segment value=":newest" label="Newest"/>
          <segment value=":oldest" label="Oldest"/>
          <segment value=":size"   label="Largest"/>
        </segmented-control>
      </filter-bar>

      <!-- SNAPSHOT TABLE ---------------------------------------------- -->
      <table bind=":snapshots/filtered"
             selected=":snapshots/selected-id"
             on-select=":snapshots/select"
             on-context-menu=":snapshots/open-context-menu"
             empty-when="(empty? (:snapshots/list s))">

        <column id="icon" width="32">
          <icon name="camera" bind=":row/icon"/>
        </column>

        <column id="name" header="Name" width="auto" sortable="true">
          <row>
            <label bind=":row/name" weight="semibold"/>
            <badge visible-when=":row/current?" label="Current" tone="info"/>
          </row>
        </column>

        <column id="created" header="Created" width="180" sortable="true">
          <label bind=":row/created-at"/>
        </column>

        <column id="phase" header="VM state at capture" width="140">
          <status-tag bind=":row/phase"/>
        </column>

        <column id="size" header="Size" width="100">
          <label bind=":row/size" unit="GiB"/>
        </column>

        <column id="actions" width="160">
          <!-- Restore is disabled if this snapshot is current. -->
          <button variant="ghost" icon="rotate-ccw"
                  label="Restore"
                  disabled-when=":row/current?"
                  on=":snapshot/restore-confirm"/>
          <icon-button icon="trash" tooltip="Delete snapshot"
                       danger="true"
                       on=":snapshot/delete-confirm"/>
          <icon-button icon="more-horizontal" tooltip="More actions"
                       on=":snapshot/open-row-menu"/>
        </column>

        <context-menu on=":snapshots/context-action">
          <item label="Restore to this snapshot…" icon="rotate-ccw"
                danger="true"
                disabled-when=":row/current?"
                on=":snapshot/restore-confirm"/>
          <item label="Rename…"           icon="pencil" on=":snapshot/rename"/>
          <item label="Clone VM from snapshot…" icon="copy" on=":snapshot/clone"/>
          <separator/>
          <item label="Delete snapshot…"  icon="trash" danger="true"
                on=":snapshot/delete-confirm"/>
        </context-menu>
      </table>

      <!-- EMPTY STATE ------------------------------------------------- -->
      <empty-state visible-when="(empty? (:snapshots/list s))"
                   icon="camera"
                   title="No snapshots yet"
                   description="Snapshots capture the VM's disk and memory so you can roll back later."
                   actions="[primary Create snapshot]"
                   on-primary=":snapshot/create"
                   disabled-when="(:active-vm/phase s #{:booting :error})"/>

      <!-- RESTORE CONFIRMATION (destructive) -------------------------- -->
      <confirm-popover bind=":snapshots/restore-confirm-id" danger="true">
        <title>Restore to "<span bind=':snapshots/restore-confirm-name'/>"?</title>
        <body>
          The VM's current state will be replaced by this snapshot.
          Any changes made after the snapshot will be lost.
        </body>
        <checkbox bind=":snapshots/restore-stop-first?"
                  label="Stop the VM before restoring"
                  default="true"/>
        <button variant="ghost"  label="Cancel" on=":snapshot/restore-cancel"/>
        <button variant="danger" label="Restore" on=":snapshot/restore-confirm"/>
      </confirm-popover>

      <!-- DELETE CONFIRMATION (destructive) --------------------------- -->
      <confirm-popover bind=":snapshots/delete-confirm-id" danger="true">
        <title>Delete "<span bind=':snapshots/delete-confirm-name'/>"?</title>
        <body>This removes the snapshot and its delta disk. This cannot be undone after dismissal.</body>
        <button variant="ghost"  label="Cancel" on=":snapshot/delete-cancel"/>
        <button variant="danger" label="Delete" on=":snapshot/delete-confirm"/>
      </confirm-popover>

      <!-- UNDO TOAST AFTER DELETE ------------------------------------- -->
      <undo-toast bind=":snapshots/undo-toast"
                  label="Snapshot deleted"
                  action-label="Undo"
                  on-action=":snapshot/undo-delete"
                  ttl-ms="8000"/>

    </region>
  </layout>

  <bindings>
    <state :snapshots/list               vector-of snapshot default="[]"/>
    <state :snapshots/search             string default=""/>
    <state :snapshots/sort               keyword default=":newest"/>
    <state :snapshots/selected-id        string or nil default="nil"/>
    <state :snapshots/creating?          boolean default="false"/>
    <state :snapshots/create-progress    float default="0"/>
    <state :snapshots/create-phase       string default=""/>
    <state :snapshots/restore-confirm-id string or nil default="nil"/>
    <state :snapshots/delete-confirm-id  string or nil default="nil"/>
    <state :snapshots/undo-toast         map or nil default="nil"/>

    <derived :snapshots/filtered
      -> (->> (:snapshots/list s)
              (filter name-matches-search)
              (sort-by sort-key))/>
    <derived :row/current? -> (= (:row/id s) (:active-vm/current-snapshot-id s)))/>

    <event :snapshot/create          -> (snapshots/create! (:active-vm/id s))/>
    <event :snapshot/restore-confirm -> (snapshots/restore! id stop-first?)/>
    <event :snapshot/restore-cancel  -> (db/assoc :snapshots/restore-confirm-id nil)/>
    <event :snapshot/delete-confirm  -> (snapshots/delete! id)/>
    <event :snapshot/delete-cancel   -> (db/assoc :snapshots/delete-confirm-id nil)/>
    <event :snapshot/undo-delete     -> (snapshots/undelete! id)/>
    <event :snapshot/rename          -> (ui/prompt! :snapshot/rename id)/>
    <event :snapshot/clone           -> (vm/clone-from-snapshot! id)/>
  </bindings>

  <gates>
    <gate test="ui-snapshots-empty-state-with-cta"
          evidence="snapshots.list=[] → tree contains EmptyState + 'Create snapshot' Button"/>
    <gate test="ui-snapshots-list-row-restore-delete-confirm"
          evidence="row subtree contains Restore Button, Delete IconButton, and both dispatch confirm popovers"/>
    <gate test="snapshots-restore-requires-confirm"
          evidence="click Restore → state :snapshots/restore-confirm-id non-nil; no restore until confirm"/>
    <gate test="snapshots-rejected-while-booting"
          evidence="phase=:booting → Create snapshot disabled; event rejected if dispatched"/>
    <gate test="snapshots-delete-removes"
          evidence="confirm delete → snapshots.list count decremented; undo-toast present"/>
  </gates>
</wireframe>
```

---

