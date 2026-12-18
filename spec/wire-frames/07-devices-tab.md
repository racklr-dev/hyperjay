# Screen 07 — VM Detail: Devices tab

```xml
<wireframe id="vm-detail-devices" route="[:vm id :devices]" theme="dark">
  <meta>
    <title>VM Detail — Devices</title>
    <purpose>
      Host devices attached to the VM, grouped by category: USB,
      Network, Shared folders, Audio, Serial. Per-row Switch toggles
      attach/detach. Picker dialogs add new devices. Every row shows
      attach state and last-seen metadata.
    </purpose>
    <source-tests>
      ui-devices-table-toggle-attach,
      devices-usb-picker-lists-host-devices,
      devices-shared-folder-add-flow,
      devices-detach-requires-confirm-for-disks,
      devices-empty-state-per-category
    </source-tests>
  </meta>

  <layout>
    <region name="devices-region" padding="24" max-width="960">

      <!-- CATEGORY SWITCHER ------------------------------------------- -->
      <segmented-control bind=":devices/category"
                         on=":devices/set-category">
        <segment value=":usb"        icon="usb"     label="USB"
                 badge-bind=":devices/usb-count"/>
        <segment value=":network"    icon="globe"   label="Network"
                 badge-bind=":devices/network-count"/>
        <segment value=":shares"     icon="folder"  label="Shared folders"
                 badge-bind=":devices/shares-count"/>
        <segment value=":audio"      icon="volume"  label="Audio"
                 badge-bind=":devices/audio-count"/>
        <segment value=":serial"     icon="terminal" label="Serial"
                 badge-bind=":devices/serial-count"/>
      </segmented-control>

      <!-- ═══════════ USB ═══════════ -->
      <state-case category=":usb">
        <section-header>
          <title>USB devices</title>
          <spacer flex="1"/>
          <button variant="ghost" icon="plus"
                  label="Attach USB device"
                  on=":devices/pick-usb"/>
        </section-header>

        <table bind=":devices/usb-list"
               on-context-menu=":devices/usb-context-menu"
               empty-when="(empty? (:devices/usb-list s))">
          <column id="name" header="Device" width="auto">
            <row>
              <icon bind=":row/icon"/>
              <label bind=":row/name" weight="semibold"/>
              <label bind=":row/vendor-product" tone="muted"/>
            </row>
          </column>
          <column id="bus" header="Bus" width="100">
            <label bind=":row/bus"/>
          </column>
          <column id="speed" header="Speed" width="100">
            <label bind=":row/speed"/>
          </column>
          <column id="attached" header="Attached" width="120">
            <switch bind=":row/attached?"
                    on=":devices/toggle-usb"/>
          </column>
          <column id="actions" width="80">
            <icon-button icon="more-horizontal" tooltip="More"
                         on=":devices/usb-row-menu"/>
          </column>
          <context-menu on=":devices/usb-action">
            <item label="Detach" icon="eject" on=":devices/toggle-usb"/>
            <item label="Reset device" icon="refresh" on=":devices/reset-usb"/>
            <separator/>
            <item label="Show properties" icon="info" on=":devices/usb-props"/>
          </context-menu>
        </table>

        <empty-state visible-when="(empty? (:devices/usb-list s))"
                     icon="usb"
                     title="No USB devices attached"
                     description="Attach a host USB device to pass it through to the guest."
                     actions="[primary Attach USB device]"
                     on-primary=":devices/pick-usb"/>

        <!-- Picker dialog: list of host USB devices not yet attached -->
        <dialog bind=":devices/usb-picker-open?" modal="true" title="Attach USB device">
          <list-tree bind=":devices/usb-host-available"
                     on-select=":devices/attach-usb">
            <row>
              <icon bind=":row/icon"/>
              <label bind=":row/name"/>
              <label bind=":row/vendor-product" tone="muted"/>
            </row>
          </list-tree>
          <empty-state visible-when="(empty? (:devices/usb-host-available s))"
                       icon="usb"
                       title="No unattached USB devices found"
                       description="Connect a device and try again."/>
          <button variant="ghost" label="Close" on=":devices/close-usb-picker"/>
        </dialog>
      </state-case>

      <!-- ═══════════ NETWORK ═══════════ -->
      <state-case category=":network">
        <section-header>
          <title>Network interfaces</title>
          <spacer flex="1"/>
          <button variant="ghost" icon="plus"
                  label="Add network interface"
                  on=":devices/add-network"/>
        </section-header>

        <table bind=":devices/network-list"
               empty-when="(empty? (:devices/network-list s))">
          <column id="mode" header="Mode" width="160">
            <label bind=":row/mode"/>     <!-- user-mode, bridged, host-only -->
          </column>
          <column id="iface" header="Host interface" width="auto">
            <label bind=":row/iface"/>
          </column>
          <column id="mac" header="MAC" width="180">
            <label bind=":row/mac" font="mono"/>
          </column>
          <column id="attached" header="Attached" width="120">
            <switch bind=":row/attached?" on=":devices/toggle-network"/>
          </column>
          <column id="actions" width="80">
            <icon-button icon="trash" tooltip="Remove interface"
                         danger="true"
                         on=":devices/remove-network-confirm"/>
          </column>
        </table>
      </state-case>

      <!-- ═══════════ SHARED FOLDERS ═══════════ -->
      <state-case category=":shares">
        <section-header>
          <title>Shared folders</title>
          <spacer flex="1"/>
          <button variant="ghost" icon="plus"
                  label="Add folder"
                  on=":devices/add-share"/>
        </section-header>

        <reorderable-list bind=":devices/shares-list"
                          on-reorder=":devices/reorder-shares"
                          empty-when="(empty? (:devices/shares-list s))">
          <row>
            <drag-handle/>
            <icon name="folder"/>
            <label bind=":row/host-path"/>
            <label bind=":row/tag" tone="muted"/>
            <switch bind=":row/read-only?" label="Read-only"
                    on=":devices/toggle-share-readonly"/>
            <switch bind=":row/attached?" label="Mounted"
                    on=":devices/toggle-share"/>
            <icon-button icon="x" tooltip="Remove"
                         on=":devices/remove-share-confirm"/>
          </row>
        </reorderable-list>

        <empty-state visible-when="(empty? (:devices/shares-list s))"
                     icon="folder"
                     title="No shared folders"
                     description="Share a host folder to access it inside the guest."
                     actions="[primary Add folder]"
                     on-primary=":devices/add-share"/>

        <file-picker visible-when=":devices/adding-share?"
                     mode="directory"
                     on-select=":devices/confirm-share"
                     on-cancel=":devices/cancel-share"/>
      </state-case>

      <!-- ═══════════ AUDIO ═══════════ -->
      <state-case category=":audio">
        <section-header>
          <title>Audio</title>
        </section-header>

        <property-inspector>
          <prop label="Host output" bind=":devices/audio-output"
                editable="true" edit-kind="select"
                options=":devices/audio-output-devices"
                on-change=":devices/set-audio-output"/>
          <prop label="Host input"  bind=":devices/audio-input"
                editable="true" edit-kind="select"
                options=":devices/audio-input-devices"
                on-change=":devices/set-audio-input"/>
          <prop label="Enable audio" bind=":devices/audio-enabled?"
                editable="true" edit-kind="switch"
                on-change=":devices/set-audio-enabled"/>
        </property-inspector>
      </state-case>

      <!-- ═══════════ SERIAL ═══════════ -->
      <state-case category=":serial">
        <section-header>
          <title>Serial / console</title>
        </section-header>

        <property-inspector>
          <prop label="Serial console" bind=":devices/serial-enabled?"
                editable="true" edit-kind="switch"
                on-change=":devices/set-serial-enabled"/>
          <prop label="Backend" bind=":devices/serial-backend"
                editable="true" edit-kind="select"
                options="[:pty :pipe :socket]"
                on-change=":devices/set-serial-backend"
                disabled-when="(not (:devices/serial-enabled? s))"/>
          <prop label="Path" bind=":devices/serial-path"
                visible-when="(:devices/serial-enabled? s)"/>
        </property-inspector>
      </state-case>

      <!-- DETACH CONFIRM (for non-trivial removals) ------------------- -->
      <confirm-popover bind=":devices/remove-confirm" danger="true">
        <title bind=":devices/remove-confirm-title"/>
        <body bind=":devices/remove-confirm-body"/>
        <button variant="ghost"  label="Cancel" on=":devices/remove-cancel"/>
        <button variant="danger" label="Remove" on=":devices/remove-confirm-accept"/>
      </confirm-popover>

    </region>
  </layout>

  <bindings>
    <state :devices/category       keyword default=":usb"/>
    <state :devices/usb-list       vector-of usb-device default="[]"/>
    <state :devices/usb-host-available vector-of usb-device default="[]"/>
    <state :devices/usb-picker-open? boolean default="false"/>
    <state :devices/network-list   vector-of net-iface default="[]"/>
    <state :devices/shares-list    vector-of share default="[]"/>
    <state :devices/adding-share?  boolean default="false"/>
    <state :devices/remove-confirm map or nil default="nil"/>

    <derived :devices/usb-count     -> (count (:devices/usb-list s))/>
    <derived :devices/network-count -> (count (:devices/network-list s))/>
    <derived :devices/shares-count  -> (count (:devices/shares-list s))/>
    <derived :devices/audio-count   -> (if (:devices/audio-enabled? s) 1 0)/>
    <derived :devices/serial-count  -> (if (:devices/serial-enabled? s) 1 0)/>

    <event :devices/set-category    -> (db/assoc :devices/category k)/>
    <event :devices/pick-usb        -> (usb/refresh-host! + open picker)/>
    <event :devices/attach-usb      -> (usb/attach! id)/>
    <event :devices/toggle-usb      -> (usb/toggle! id)/>
    <event :devices/reset-usb       -> (usb/reset! id)/>
    <event :devices/add-share       -> (db/assoc :devices/adding-share? true)/>
    <event :devices/confirm-share   -> (shares/add! path)/>
    <event :devices/remove-share-confirm -> (ui/confirm! :shares/remove id)/>
    <event :devices/toggle-share    -> (shares/toggle! id)/>
    <event :devices/add-network     -> (net/add-default!)/>
    <event :devices/remove-network-confirm -> (ui/confirm! :net/remove id)/>
  </bindings>

  <gates>
    <gate test="ui-devices-table-toggle-attach"
          evidence="each USB row contains Switch bound to :row/attached?; toggling dispatches :devices/toggle-usb"/>
    <gate test="devices-usb-picker-lists-host-devices"
          evidence="open picker → ListTree of host USB devices not yet attached"/>
    <gate test="devices-shared-folder-add-flow"
          evidence="Add folder → FilePicker directory → confirm → shares-list count +1"/>
    <gate test="devices-detach-requires-confirm-for-disks"
          evidence="removing a disk-bearing device opens ConfirmPopover before detach"/>
    <gate test="devices-empty-state-per-category"
          evidence="for each category with empty list, EmptyState renders with CTA"/>
  </gates>
</wireframe>
```

---

