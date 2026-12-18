# Screen 10 — Settings / Preferences

```xml
<wireframe id="settings" route="[:settings section]" theme="dark">
  <meta>
    <title>Settings</title>
    <purpose>
      Host-level preferences for hyperjay. Not per-VM (that lives in
      Inspector). Sidebar navigation of sections; auto-save with a
      toast on each change; a Reset-to-defaults action in each section.
      Updates section shows version and check-for-updates action.
    </purpose>
    <source-tests>
      settings-sections-render-sidebar-navigation,
      settings-auto-save-dispatches-update,
      settings-reset-defaults-confirms,
      settings-shortcuts-are-editable,
      settings-update-check-shows-result
    </source-tests>
  </meta>

  <layout>
    <region name="settings-region" padding="0" flex="1">

      <settings-layout>
        <sidebar-navigation bind=":settings/section"
                            on=":settings/set-section"
                            width="220">
          <item id="general"   icon="sliders"   label="General"/>
          <item id="appearance" icon="palette"  label="Appearance"/>
          <item id="defaults"  icon="folder"    label="Default locations"/>
          <item id="network"   icon="globe"     label="Network"/>
          <item id="backends"  icon="cpu"       label="Backends"/>
          <item id="shortcuts" icon="keyboard"  label="Keyboard shortcuts"/>
          <item id="updates"   icon="download"  label="Updates"/>
          <item id="advanced"  icon="flask"     label="Advanced"/>
        </sidebar-navigation>

        <settings-panel bind=":settings/section" padding="24" max-width="760">

          <!-- ═══════════ GENERAL ═══════════ -->
          <state-case section=":general">
            <section-header><title>General</title></section-header>
            <property-inspector>
              <prop label="Start VMs on app launch"
                    bind=":settings/start-vms-on-launch?"
                    editable="true" edit-kind="switch"
                    on-change=":settings/set-start-vms-on-launch"/>
              <prop label="Confirm before quitting when VMs are running"
                    bind=":settings/confirm-quit?"
                    editable="true" edit-kind="switch"
                    on-change=":settings/set-confirm-quit"/>
              <prop label="Default view after opening a VM"
                    bind=":settings/default-vm-tab"
                    editable="true" edit-kind="select"
                    options="[:display :console :inspector]"
                    on-change=":settings/set-default-vm-tab"/>
              <prop label="Language"
                    bind=":settings/locale"
                    editable="true" edit-kind="select"
                    options=":settings/locale-options"
                    on-change=":settings/set-locale"/>
            </property-inspector>
            <button variant="ghost" icon="rotate-ccw"
                    label="Reset General to defaults"
                    on=":settings/reset-section :general"/>
          </state-case>

          <!-- ═══════════ APPEARANCE ═══════════ -->
          <state-case section=":appearance">
            <section-header><title>Appearance</title></section-header>
            <property-inspector>
              <prop label="Theme"
                    bind=":settings/theme"
                    editable="true" edit-kind="segmented"
                    options="[:dark :light :system]"
                    on-change=":settings/set-theme"/>
              <prop label="Accent color"
                    bind=":settings/accent"
                    editable="true" edit-kind="swatch"
                    options=":settings/accent-options"
                    on-change=":settings/set-accent"/>
              <prop label="UI scale"
                    bind=":settings/ui-scale"
                    editable="true" edit-kind="number"
                    min="0.75" max="2.0" step="0.05"
                    on-change=":settings/set-ui-scale"/>
              <prop label="Font size"
                    bind=":settings/font-size"
                    editable="true" edit-kind="number"
                    min="11" max="20" step="1"
                    on-change=":settings/set-font-size"/>
            </property-inspector>
            <button variant="ghost" icon="rotate-ccw"
                    label="Reset Appearance to defaults"
                    on=":settings/reset-section :appearance"/>
          </state-case>

          <!-- ═══════════ DEFAULT LOCATIONS ═══════════ -->
          <state-case section=":defaults">
            <section-header><title>Default locations</title></section-header>
            <property-inspector>
              <prop label="VM bundles directory"
                    bind=":settings/vm-dir"
                    editable="true" edit-kind="path"
                    on-change=":settings/set-vm-dir"/>
              <prop label="Disk images directory"
                    bind=":settings/disk-dir"
                    editable="true" edit-kind="path"
                    on-change=":settings/set-disk-dir"/>
              <prop label="Snapshots directory"
                    bind=":settings/snapshot-dir"
                    editable="true" edit-kind="path"
                    on-change=":settings/set-snapshot-dir"/>
              <prop label="Logs directory"
                    bind=":settings/log-dir"
                    editable="true" edit-kind="path"
                    on-change=":settings/set-log-dir"/>
            </property-inspector>
            <file-picker visible-when=":settings/picking-path?"
                         mode="directory"
                         on-select=":settings/confirm-path"
                         on-cancel=":settings/cancel-path"/>
          </state-case>

          <!-- ═══════════ NETWORK ═══════════ -->
          <state-case section=":network">
            <section-header><title>Network</title></section-header>
            <property-inspector>
              <prop label="Default network mode"
                    bind=":settings/default-net-mode"
                    editable="true" edit-kind="select"
                    options="[:user :bridged :host-only]"
                    on-change=":settings/set-default-net-mode"/>
              <prop label="Default bridge interface"
                    bind=":settings/default-bridge"
                    visible-when="(= (:settings/default-net-mode s) :bridged)"
                    editable="true" edit-kind="select"
                    options=":host/bridge-interfaces"
                    on-change=":settings/set-default-bridge"/>
              <prop label="Enable host-to-guest port forwarding by default"
                    bind=":settings/default-port-forward?"
                    editable="true" edit-kind="switch"
                    on-change=":settings/set-default-port-forward"/>
            </property-inspector>
          </state-case>

          <!-- ═══════════ BACKENDS ═══════════ -->
          <state-case section=":backends">
            <section-header><title>Backends</title></section-header>
            <alert tone="info"
                   title="jolt-microvm on libkrun"
                   body="The backend detects capabilities at startup. Choices below prefer but do not force."/>
            <property-inspector>
              <prop label="Preferred accelerator"
                    bind=":settings/accelerator"
                    editable="true" edit-kind="select"
                    options=":host/available-accelerators"
                    on-change=":settings/set-accelerator"/>
              <prop label="Path to jolt-microvm binary"
                    bind=":settings/jolt-binary"
                    editable="true" edit-kind="path"
                    on-change=":settings/set-jolt-binary"/>
              <prop label="Extra environment variables"
                    bind=":settings/jolt-env"
                    editable="true" edit-kind="key-value"
                    on-change=":settings/set-jolt-env"/>
            </property-inspector>
            <button variant="ghost" icon="refresh"
                    label="Detect host capabilities"
                    on=":settings/detect-host"/>
          </state-case>

          <!-- ═══════════ SHORTCUTS ═══════════ -->
          <state-case section=":shortcuts">
            <section-header>
              <title>Keyboard shortcuts</title>
              <spacer flex="1"/>
              <button variant="ghost" icon="rotate-ccw"
                      label="Reset all shortcuts"
                      on=":settings/reset-shortcuts"/>
            </section-header>
            <table bind=":settings/shortcuts"
                   on-context-menu=":settings/shortcut-menu">
              <column id="action" header="Action" width="auto">
                <label bind=":row/action"/>
              </column>
              <column id="key" header="Key" width="180">
                <shortcut-recorder bind=":row/key"
                                   on-change=":settings/set-shortcut"
                                   on-clear=":settings/clear-shortcut"/>
              </column>
              <column id="actions" width="60">
                <icon-button icon="rotate-ccw" tooltip="Reset"
                             on=":settings/reset-shortcut"/>
              </column>
            </table>
          </state-case>

          <!-- ═══════════ UPDATES ═══════════ -->
          <state-case section=":updates">
            <section-header><title>Updates</title></section-header>
            <property-inspector>
              <prop label="Current version" bind=":settings/version"/>
              <prop label="Channel"
                    bind=":settings/update-channel"
                    editable="true" edit-kind="segmented"
                    options="[:stable :beta :nightly]"
                    on-change=":settings/set-update-channel"/>
              <prop label="Check for updates automatically"
                    bind=":settings/auto-check-updates?"
                    editable="true" edit-kind="switch"
                    on-change=":settings/set-auto-check-updates"/>
            </property-inspector>
            <row>
              <button variant="primary" icon="download"
                      label="Check for updates"
                      disabled-when=":settings/checking-updates?"
                      on=":settings/check-updates"/>
              <status-spinner visible-when=":settings/checking-updates?"
                              label="Checking…"/>
            </row>
            <alert visible-when=":settings/update-available"
                   tone="info"
                   title-bind=":settings/update-title"
                   body-bind=":settings/update-body">
              <button variant="primary" label="Download"
                      on=":settings/download-update"/>
            </alert>
            <alert visible-when=":settings/up-to-date?"
                   tone="success"
                   title="You're up to date"
                   body-bind=":settings/up-to-date-body"/>
          </state-case>

          <!-- ═══════════ ADVANCED ═══════════ -->
          <state-case section=":advanced">
            <section-header><title>Advanced</title></section-header>
            <alert tone="warning"
                   title="For experienced users"
                   body="Changing these settings can break existing VMs."/>
            <property-inspector>
              <prop label="Enable debug logging"
                    bind=":settings/debug-logging?"
                    editable="true" edit-kind="switch"
                    on-change=":settings/set-debug-logging"/>
              <prop label="Max log buffer lines"
                    bind=":settings/log-buffer-lines"
                    editable="true" edit-kind="number"
                    min="1000" max="1000000" step="1000"
                    on-change=":settings/set-log-buffer-lines"/>
              <prop label="Experimental Wayland scanout"
                    bind=":settings/exp-wayland?"
                    editable="true" edit-kind="switch"
                    on-change=":settings/set-exp-wayland"/>
            </property-inspector>
            <danger-zone title="Reset">
              <button variant="danger" icon="trash"
                      label="Reset all settings to defaults"
                      on=":settings/reset-all-confirm"/>
            </danger-zone>
          </state-case>

        </settings-panel>
      </settings-layout>

      <!-- CONFIRM POPOVERS --------------------------------------------- -->
      <confirm-popover bind=":settings/reset-all-confirm?" danger="true">
        <title>Reset all settings to defaults?</title>
        <body>VM definitions are untouched. Only app-level settings will be reset.</body>
        <button variant="ghost"  label="Cancel" on=":settings/reset-all-cancel"/>
        <button variant="danger" label="Reset all" on=":settings/reset-all"/>
      </confirm-popover>

      <!-- AUTO-SAVE TOAST ---------------------------------------------- -->
      <toast bind=":settings/saved-toast"
             label="Settings saved"
             tone="success"
             ttl-ms="2000"/>

    </region>
  </layout>

  <bindings>
    <state :settings/section            keyword default=":general"/>
    <state :settings/theme              keyword default=":dark"/>
    <state :settings/saved-toast        map or nil default="nil"/>
    <state :settings/picking-path?      map or nil default="nil"/>
    <state :settings/checking-updates?  boolean default="false"/>
    <state :settings/update-available   boolean default="false"/>
    <state :settings/up-to-date?        boolean default="false"/>

    <event :settings/set-section     -> (db/assoc :settings/section k)/>
    <event :settings/set-theme       -> (settings/update! :theme v)/>
    <event :settings/reset-section   -> (settings/reset-section! k)/>
    <event :settings/reset-all       -> (settings/reset-all!)/>
    <event :settings/check-updates   -> (updates/check!)/>
    <event :settings/detect-host     -> (backend/detect-capabilities!)/>
    <event :settings/set-shortcut    -> (shortcuts/rebind! action chord)/>
  </bindings>

  <gates>
    <gate test="settings-sections-render-sidebar-navigation"
          evidence="tree contains SidebarNavigation with 8 items"/>
    <gate test="settings-auto-save-dispatches-update"
          evidence="toggle switch → settings/update! called + Toast 'Settings saved'"/>
    <gate test="settings-reset-defaults-confirms"
          evidence="click Reset all → ConfirmPopover rendered before event"/>
    <gate test="settings-shortcuts-are-editable"
          evidence="ShortcutRecorder captures chord → :settings/set-shortcut dispatched"/>
    <gate test="settings-update-check-shows-result"
          evidence="check → StatusSpinner visible during request → Alert visible after"/>
  </gates>
</wireframe>
```

---

