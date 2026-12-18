# Screen 04 — VM Detail: Console tab

```xml
<wireframe id="vm-detail-console" route="[:vm id :console]" theme="dark">
  <meta>
    <title>VM Detail — Console</title>
    <purpose>
      Serial / text console independent of the GUI scanout. This is
      what you look at when the framebuffer is not ready or when the
      guest is headless. Always available regardless of phase.
    </purpose>
    <source-tests>
      ui-console-mounts-terminal-when-running,
      ui-console-shows-placeholder-when-stopped,
      ui-console-keeps-last-scrollback-after-stop,
      integration-console-receives-serial-bytes
    </source-tests>
  </meta>

  <layout>
    <region name="console-region" padding="0" flex="1">

      <console-frame>
        <!-- Primary serial terminal. CUI: Terminal -->
        <terminal bind=":active-vm/serial-stream"
                  on-input=":console/send-input"
                  on-resize=":console/resize"
                  read-only="(:active-vm/phase s :stopped)"
                  keep-scrollback="true"
                  autoscroll="true"
                  font="mono"
                  visible-when="(seq (:active-vm/serial-stream s))"/>

        <!-- Empty state when no serial output has arrived yet. -->
        <empty-state visible-when="(empty? (:active-vm/serial-stream s))"
                     icon="terminal"
                     title-bind=":active-vm/phase"
                     description-bind=":console/empty-description"/>
          <!-- description varies by phase:
               :stopped -> "Start the VM to connect to its console."
               :booting -> "Waiting for serial output…"
               :running -> "The guest is not writing to the serial console." -->
      </console-frame>

      <!-- Console controls strip -------------------------------------- -->
      <console-controls>
        <segmented-control bind=":console/stream" on=":console/set-stream">
          <segment value=":serial" icon="terminal" label="Serial"/>
          <segment value=":kernel" icon="scroll"   label="Kernel log"/>
        </segmented-control>
        <spacer flex="1"/>
        <icon-button icon="arrow-down" tooltip="Scroll to bottom"
                     on=":console/scroll-bottom"/>
        <icon-button icon="copy" tooltip="Copy all"
                     on=":console/copy-all"/>
        <icon-button icon="trash" tooltip="Clear scrollback"
                     on=":console/clear"/>
      </console-controls>

    </region>
  </layout>

  <bindings>
    <state :active-vm/serial-stream bytes-stream default="nil"/>
    <state :console/stream          keyword default=":serial"/>

    <derived :console/empty-description
      -> (case (:active-vm/phase s)
           :stopped "Start the VM to connect to its console."
           :booting "Waiting for serial output…"
           :running "The guest is not writing to the serial console."
           :paused  "VM is paused."
           :error   "VM is in error state. See Logs tab.")/>

    <event :console/send-input  -> (vm/backend! :serial-in bytes)/>
    <event :console/resize      -> (vm/backend! :serial-resize cols rows)/>
    <event :console/scroll-bottom -> (ui/scroll-to-bottom! :terminal)/>
    <event :console/copy-all    -> (clipboard/write! (terminal/buffer :terminal))/ >
    <event :console/clear       -> (terminal/clear! :terminal)/>
  </bindings>

  <gates>
    <gate test="ui-console-mounts-terminal-when-running"
          evidence="phase=:running + serial-stream non-empty → Terminal present"/>
    <gate test="ui-console-keeps-last-scrollback-after-stop"
          evidence="stop after boot → Terminal still shows previous bytes"/>
    <gate test="integration-console-receives-serial-bytes"
          evidence="fake backend writes serial bytes → Terminal receives them"/>
  </gates>
</wireframe>
```

---

