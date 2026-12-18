# Fragment — `vm-toolbar` (for the shell, active VM only)

```xml
<fragment id="vm-toolbar">
  <meta>
    <purpose>
      Per-VM toolbar embedded in the app shell when a VM is selected.
      Every button is state-driven. ButtonGroup for power, ToggleGroup
      for view mode, IconButtons for one-shot actions.
    </purpose>
    <source-tests>
      shell-toolbar-buttons-disabled-by-phase,
      ui-display-overlay-toolbar-fullscreen-release-usb-snapshot
    </source-tests>
  </meta>

  <!-- POWER GROUP — SplitButton with state-driven primary action ------- -->
  <split-button bind=":active-vm/phase">
    <!-- Primary: depends on phase. -->
    <state-case phase=":stopped">
      <primary icon="play" label="Start" on=":vm/start"/>
      <menu>
        <item icon="play"   label="Start"             on=":vm/start"/>
        <item icon="zap"    label="Start (headless)"  on=":vm/start-headless"/>
        <item icon="refresh" label="Start and reset"  on=":vm/reset-and-start"/>
      </menu>
    </state-case>

    <state-case phase=":booting">
      <primary icon="x" label="Cancel boot" on=":vm/stop"/>
      <menu>
        <item icon="x" label="Cancel boot" on=":vm/stop"/>
      </menu>
    </state-case>

    <state-case phase=":running">
      <primary icon="stop" label="Stop" on=":vm/stop"/>
      <menu>
        <item icon="stop"    label="Stop"                 on=":vm/stop"/>
        <item icon="refresh" label="Reboot"               on=":vm/reboot"/>
        <item icon="power"   label="Force power off…"     danger="true"
              on=":vm/force-off-confirm"/>
      </menu>
    </state-case>

    <state-case phase=":paused">
      <primary icon="play" label="Resume" on=":vm/resume"/>
      <menu>
        <item icon="play"  label="Resume"    on=":vm/resume"/>
        <item icon="stop"  label="Stop"      on=":vm/stop"/>
      </menu>
    </state-case>

    <state-case phase=":error">
      <primary icon="refresh" label="Retry start" on=":vm/start"/>
      <menu>
        <item icon="refresh" label="Retry start"       on=":vm/start"/>
        <item icon="scroll"  label="View logs"         on=":active-vm/set-tab :logs"/>
        <item icon="sliders" label="Edit settings…"    on=":active-vm/set-tab :inspector"/>
      </menu>
    </state-case>
  </split-button>

  <!-- Pause / Reboot quick actions --------------------------------- -->
  <icon-button icon="pause" tooltip="Pause (Cmd/Ctrl+P)"
               visible-when="(= (:active-vm/phase s) :running)"
               disabled-when="(not= (:active-vm/phase s) :running)"
               on=":vm/pause"/>
  <icon-button icon="refresh" tooltip="Reboot"
               visible-when="(= (:active-vm/phase s) :running)"
               disabled-when="(not= (:active-vm/phase s) :running)"
               on=":vm/reboot"/>

  <separator orientation="vertical"/>

  <!-- VIEW MODE — mutually exclusive toggle group --------------------- -->
  <toggle-group bind=":active-vm/view-mode" on=":active-vm/set-view-mode"
                tooltip="Guest console mode">
    <option value=":gui"      icon="monitor"   label="GUI"
            tooltip="Show virtio-gpu scanout"/>
    <option value=":terminal" icon="terminal"  label="Terminal"
            tooltip="Serial/text console"/>
    <option value=":headless" icon="eye-off"   label="Headless"
            tooltip="Hide display, keep VM running"/>
  </toggle-group>

  <separator orientation="vertical"/>

  <!-- ONE-SHOT ACTIONS ------------------------------------------------ -->
  <icon-button icon="camera" tooltip="Take snapshot"
               disabled-when="(not (:active-vm/phase s #{:running :paused}))"
               on=":vm/snapshot"/>
  <icon-button icon="maximize" tooltip="Fullscreen (Cmd/Ctrl+F)"
               disabled-when="(not (:active-vm/display-ready? s))"
               on=":display/enter-fullscreen"/>
  <icon-button icon="mouse-pointer-off" tooltip="Release input (Ctrl+Alt)"
               visible-when="(:active-vm/input-captured? s)"
               on=":input/release"/>
  <icon-button icon="usb" tooltip="USB devices"
               on=":active-vm/set-tab :devices"/>
  <icon-button icon="sliders" tooltip="Inspector"
               on=":active-vm/set-tab :inspector"/>
  <icon-button icon="more-horizontal" tooltip="More actions"
               on=":active-vm/open-more-menu"/>

  <!-- MORE ACTIONS MENU ------------------------------------------------ -->
  <dropdown bind=":active-vm/more-menu-open?">
    <item icon="copy"      label="Clone VM…"            on=":vm/clone"/>
    <item icon="folder"    label="Show in file manager" on=":vm/reveal"/>
    <item icon="download"  label="Export bundle…"       on=":vm/export"/>
    <separator/>
    <item icon="trash"     label="Delete VM…" danger="true" on=":vm/delete-confirm"/>
  </dropdown>

  <!-- CONFIRM POPOVERS --------------------------------------------------- -->
  <confirm-popover bind=":active-vm/force-off-confirm?" danger="true">
    <title>Force power off?</title>
    <body>The guest will not shut down cleanly. Unsaved data in the VM may be lost.</body>
    <button variant="ghost"  label="Cancel" on=":vm/force-off-cancel"/>
    <button variant="danger" label="Force off" on=":vm/force-off"/>
  </confirm-popover>
</fragment>
```

---

