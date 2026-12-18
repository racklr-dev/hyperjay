# Screen 00 — App Shell + File Menu

```xml
<wireframe id="app-shell" route="any" theme="dark">
  <meta>
    <title>hyperjay — the loom</title>
    <purpose>
      Fixed application frame that every screen renders inside.
      Establishes the 240px sidebar, title bar, toolbar, tab strip,
      main canvas, and status bar. No feature screen may bypass this shell.
    </purpose>
    <source-tests>
      shell-renders-titlebar-sidebar-toolbar-tabs-statusbar,
      shell-sidebar-fixed-240px, shell-sidebar-never-clipped,
      shell-main-fills-remaining-width, shell-theme-dark-tokens-applied,
      shell-no-raw-button-elements
    </source-tests>
  </meta>

  <shell id="shell-v1">
    <title-bar>
      <app-menu-button icon="menu" on=":chrome/toggle-app-menu" tooltip="File">
        <!-- File menu dropdown, anchored to the app menu button -->
        <dropdown bind=":chrome/app-menu-open?">
          <item label="New Virtual Machine…"   key="Cmd/Ctrl+N" on=":routes/open-new-vm"/>
          <item label="Open VM Bundle…"        key="Cmd/Ctrl+O" on=":fleet/open-bundle"/>
          <separator/>
          <item label="Import from UTM…"       on=":fleet/import-utm"/>
          <item label="Import from VirtualBox…" on=":fleet/import-vbox"/>
          <separator/>
          <item label="Settings…"              key="Cmd/Ctrl+," on=":routes/open-settings"/>
          <separator/>
          <item label="Quit hyperjay"          key="Cmd/Ctrl+Q" on=":app/quit"/>
        </dropdown>
      </app-menu-button>

      <breadcrumb bind=":routes/breadcrumb"/>
        <!-- e.g. ["Fleet", "X11 desktop", "Display"] -->
      <spacer flex="1"/>

      <status-tag bind=":active-vm/phase" visible-when="(:active-vm s)"/>
        <!-- running | paused | stopped | booting | error -->

      <host-metrics>
        <metric label="CPU"  bind=":host/cpu-pct"   unit="%"/>
        <metric label="RAM"  bind=":host/ram-used"  unit="GiB"/>
        <metric label="Disk" bind=":host/disk-free" unit="GiB"/>
      </host-metrics>

      <window-controls>
        <icon-button icon="minimize"   on=":window/minimize"/>
        <icon-button icon="maximize"   on=":window/maximize"/>
        <icon-button icon="close"      on=":window/close"/>
      </window-controls>
    </title-bar>

    <sidebar width="240" min-width="200">
      <region slot="top">
        <sidebar-header label="Fleet">
          <icon-button icon="plus" tooltip="New VM (Cmd/Ctrl+N)" on=":routes/open-new-vm"/>
        </sidebar-header>

        <text-field bind=":fleet/search" on=":fleet/set-search"
                    placeholder="Search VMs" icon="search"
                    visible-when="(> (count (:fleet/vms s)) 5)"/>

        <list-tree bind=":fleet/vms" selected=":fleet/selected-id"
                   on-select=":fleet/select"
                   on-context-menu=":fleet/open-context-menu">
          <row>
            <status-dot bind=":row/phase"/>
            <label bind=":row/name"/>
            <status-tag bind=":row/phase" compact="true"/>
            <!-- Hover card shows image, vCPU/RAM, last boot -->
            <hover-card>
              <prop label="Image"   bind=":row/image"/>
              <prop label="vCPU"    bind=":row/vcpus"/>
              <prop label="RAM"     bind=":row/ram-mib"/>
              <prop label="Uptime"  bind=":row/uptime"/>
            </hover-card>
          </row>
          <context-menu on=":fleet/context-action">
            <item label="Start"        disabled-when="(not= (:row/phase s) :stopped)" on=":vm/start"/>
            <item label="Stop"         disabled-when="(not (:row/phase s #{:running :booting}))" on=":vm/stop"/>
            <item label="Pause"        disabled-when="(not= (:row/phase s) :running)" on=":vm/pause"/>
            <separator/>
            <item label="Snapshot"     on=":vm/snapshot"/>
            <item label="Clone"        on=":vm/clone"/>
            <item label="Show in Finder/Explorer" on=":vm/reveal"/>
            <separator/>
            <item label="Delete…"      danger="true" on=":vm/delete-confirm"/>
          </context-menu>
        </list-tree>

        <empty-state visible-when="(empty? (:fleet/vms s))"
                     icon="server"
                     title="No virtual machines yet"
                     description="Create a VM to get started.">
          <button variant="primary" label="Create VM" on=":routes/open-new-vm"/>
        </empty-state>
      </region>

      <region slot="bottom">
        <button variant="primary" icon="plus" label="New VM" on=":routes/open-new-vm"/>
        <button variant="ghost"   icon="settings" label="Settings" on=":routes/open-settings"/>
      </region>
    </sidebar>

    <main-region>
      <toolbar visible-when="(:active-vm s)">
        <!-- Placeholder; VM Detail screen fills this in -->
        <include ref="vm-toolbar"/>
      </toolbar>

      <document-tabs visible-when="(:active-vm s)" bind=":active-vm/tab"
                     on=":active-vm/set-tab">
        <tab id="display"   icon="monitor"   label="Display"/>
        <tab id="console"   icon="terminal"  label="Console"/>
        <tab id="inspector" icon="sliders"   label="Inspector"/>
        <tab id="snapshots" icon="camera"    label="Snapshots"/>
        <tab id="devices"   icon="usb"       label="Devices"/>
        <tab id="logs"      icon="scroll"    label="Logs"/>
      </document-tabs>

      <canvas bind=":routes/view">
        <!-- Fleet, New VM wizard, VM Detail, etc. mount here -->
        <slot name="main"/>
      </canvas>
    </main-region>

    <status-bar>
      <status-tag bind=":active-vm/phase" visible-when="(:active-vm s)"/>
      <status-spinner visible-when="(= (:active-vm/phase s) :booting)"
                      label="<phase text>"/>
      <status-tag visible-when="(:active-vm/input-captured? s)"
                  label="Input captured — Ctrl+Alt to release"
                  tone="info"/>
      <spacer flex="1"/>
      <label bind=":active-vm/display-protocol" visible-when="(:active-vm s)"/>
      <keycap>Cmd/Ctrl+K</keycap>
      <label>Command palette</label>
    </status-bar>
  </shell>

  <bindings>
    <state :chrome/app-menu-open? boolean default="false"/>
    <state :fleet/vms              vector-of vm-summary/>
    <state :fleet/search           string default=""/>
    <state :fleet/selected-id      string or nil/>
    <event :routes/open-new-vm     -> (db/assoc :route [:new-vm 1])/>
    <event :routes/open-settings   -> (db/assoc :route [:settings])/>
    <event :fleet/select           -> (db/assoc :fleet/selected-id id)/>
    <event :fleet/set-search       -> (db/assoc :fleet/search q)/>
    <event :fleet/open-bundle      -> (backend/import-bundle!)/>
    <event :fleet/import-utm       -> (backend/import-utm!)/>
    <event :fleet/import-vbox      -> (backend/import-vbox!)/>
    <event :app/quit               -> (core/quit!)/>
  </bindings>

  <gates>
    <gate test="shell-sidebar-fixed-240px"        evidence="computed-style sidebar width === 240"/>
    <gate test="shell-main-fills-remaining-width" evidence="main-region width === window - 240"/>
    <gate test="shell-no-raw-button-elements"     evidence="rendered tree contains zero :button outside ui/components"/>
  </gates>
</wireframe>
```

---

