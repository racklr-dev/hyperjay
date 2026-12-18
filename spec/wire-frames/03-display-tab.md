# Screen 03 — VM Detail: Display tab (the broken core)

```xml
<wireframe id="vm-detail-display" route="[:vm id :display]" theme="dark">
  <meta>
    <title>VM Detail — Display</title>
    <purpose>
      The framebuffer surface. This screen is the primary reason the
      app exists. It renders exactly one of four phases at all times:
      :stopped, :booting, :running, :error. A blank void in any phase
      is a test failure.
    </purpose>
    <source-tests>
      ui-display-renders-empty-state-start-when-stopped,
      ui-display-renders-boot-spinner-phase-cancel-when-booting,
      ui-display-renders-framebuffer-surface-when-running,
      ui-display-renders-problems-retry-when-error,
      ui-display-click-captures-focus,
      ui-display-capture-indicator-in-statusbar,
      display-view-model-stopped-is-empty-state,
      display-view-model-booting-has-phase-and-cancel,
      display-view-model-running-has-surface,
      display-view-model-error-has-problems-and-retry,
      display-no-blank-void-in-any-phase,
      integration-framebuffer-receives-scanout-frame,
      integration-pointer-event-reaches-backend,
      integration-key-event-reaches-backend,
      integration-ctrl-alt-releases-input
    </source-tests>
  </meta>

  <layout>
    <region name="display-region" padding="0" flex="1">

      <!-- VIEWPORT CONTAINER --------------------------------------------
           Framed 16:9 (or guest resolution) area. All four phases
           render INSIDE this frame so the user always sees a bordered
           object, never a black hole. -->
      <viewport-frame bind=":active-vm/framebuffer-size"
                      aspect=":active-vm/aspect-ratio"
                      focusable="true"
                      on-focus=":display/request-input-capture"
                      on-blur=":input/release">

        <!-- ═══════════ PHASE :STOPPED ═══════════ -->
        <state-case phase=":stopped">
          <empty-state icon="monitor-off"
                       title="VM is stopped"
                       description="Start the VM to see its display."
                       actions="[primary Start VM, ghost Edit settings]"
                       on-primary=":vm/start"
                       on-secondary=":active-vm/set-tab :inspector"/>
        </state-case>

        <!-- ═══════════ PHASE :BOOTING ═══════════ -->
        <state-case phase=":booting">
          <centered-overlay>
            <status-spinner size="lg"
                            label-bind=":active-vm/boot-phase-message"/>
              <!-- e.g. "Allocating memory", "Spawning jolt-microvm",
                   "Starting Xorg", "Waiting for virtio-gpu scanout" -->
            <progress bind=":active-vm/boot-progress" max="1"/>
            <label bind=":active-vm/boot-elapsed" tone="muted"/>
              <!-- "3.2s" -->
            <button variant="ghost" icon="x"
                    label="Cancel boot"
                    on=":vm/stop"/>
          </centered-overlay>
        </state-case>

        <!-- ═══════════ PHASE :RUNNING ═══════════ -->
        <state-case phase=":running">
          <!-- The framebuffer surface itself. A real canvas / WebGL /
               native view bound to the scanout stream. Accepts pointer
               and keyboard when input-captured? is true. -->
          <framebuffer-surface bind=":active-vm/scanout"
                               width=":active-vm/framebuffer-width"
                               height=":active-vm/framebuffer-height"
                               input-captured=":active-vm/input-captured?"
                               on-pointer=":input/pointer-event"
                               on-key=":input/key-event"
                               on-wheel=":input/wheel-event"
                               show-cursor="(:active-vm/input-captured? s)"
                               cursor=":active-vm/cursor-shape"/>

          <!-- Overlay: input-capture notice. Only visible for the first
               few seconds after capture, or when capture is denied. -->
          <banner visible-when=":active-vm/input-capture-hint?"
                  tone="info"
                  dismissible="true"
                  on-dismiss=":display/dismiss-capture-hint">
            <label>Keyboard and mouse captured. Press Ctrl+Alt to release.</label>
          </banner>

          <!-- Overlay: disconnected display warning. -->
          <alert visible-when="(not (:active-vm/display-ready? s))"
                 tone="warning"
                 title="Display not ready"
                 body="The VM is running but no scanout is available yet.">
            <button variant="ghost" label="View console"
                    on=":active-vm/set-tab :console"/>
          </alert>
        </state-case>

        <!-- ═══════════ PHASE :PAUSED ═══════════ -->
        <state-case phase=":paused">
          <!-- Freeze-frame: keep the last frame visible under a dim
               overlay so the user can see what they paused. -->
          <framebuffer-surface bind=":active-vm/scanout"
                               frozen="true"
                               opacity="0.4"/>
          <centered-overlay>
            <status-tag label="Paused" tone="warning"/>
            <button variant="primary" icon="play"
                    label="Resume" on=":vm/resume"/>
            <button variant="ghost" icon="stop"
                    label="Stop" on=":vm/stop"/>
          </centered-overlay>
        </state-case>

        <!-- ═══════════ PHASE :ERROR ═══════════ -->
        <state-case phase=":error">
          <problems-panel bind=":active-vm/error"
                          title="The VM failed to start">
            <excerpt bind=":active-vm/error-log-excerpt"/>
            <button variant="primary" icon="refresh"
                    label="Retry start" on=":vm/start"/>
            <button variant="ghost" icon="scroll"
                    label="View full log" on=":active-vm/set-tab :logs"/>
            <button variant="ghost" icon="sliders"
                    label="Edit settings" on=":active-vm/set-tab :inspector"/>
          </problems-panel>
        </state-case>

      </viewport-frame>

      <!-- BOTTOM HINT STRIP -------------------------------------------- -->
      <hint-strip visible-when="(= (:active-vm/phase s) :running)">
        <keycap>Ctrl+Alt</keycap><label>Release input</label>
        <keycap>Cmd/Ctrl+F</keycap><label>Fullscreen</label>
        <keycap>Cmd/Ctrl+S</keycap><label>Snapshot</label>
      </hint-strip>

    </region>
  </layout>

  <bindings>
    <state :active-vm/phase             keyword default=":stopped"/>
    <state :active-vm/display-ready?    boolean default="false"/>
    <state :active-vm/boot-phase        keyword default=":allocating"/>
    <state :active-vm/boot-progress     float   default="0"/>
    <state :active-vm/boot-elapsed      string  default="0.0s"/>
    <state :active-vm/scanout           frame-stream or nil default="nil"/>
    <state :active-vm/framebuffer-size  {:w int :h int} default="{ :w 1280 :h 720 }"/>
    <state :active-vm/aspect-ratio      ratio default="16/9"/>
    <state :active-vm/input-captured?   boolean default="false"/>
    <state :active-vm/input-capture-hint? boolean default="false"/>
    <state :active-vm/error             map or nil default="nil"/>
    <state :active-vm/error-log-excerpt string default=""/>

    <derived :active-vm/boot-phase-message -> (phase->text boot-phase)/>

    <event :display/request-input-capture -> (input/capture!)/>
    <event :display/dismiss-capture-hint  -> (db/assoc :active-vm/input-capture-hint? false)/>
    <event :display/enter-fullscreen      -> (window/fullscreen! :viewport-frame)/>
    <event :input/release                 -> (input/release!)/>
    <event :input/pointer-event           -> (vm/backend! :pointer event)/>
    <event :input/key-event               -> (vm/backend! :key event)/>
    <event :input/wheel-event             -> (vm/backend! :wheel event)/>
  </bindings>

  <gates>
    <gate test="display-no-blank-void-in-any-phase"
          evidence="for each phase in #{:stopped :booting :running :paused :error}, rendered subtree has >=1 visible child"/>
    <gate test="ui-display-renders-framebuffer-surface-when-running"
          evidence="phase=:running → tree contains FramebufferSurface bound to scanout"/>
    <gate test="ui-display-renders-boot-spinner-phase-cancel-when-booting"
          evidence="phase=:booting → tree contains StatusSpinner + Cancel button + Progress"/>
    <gate test="integration-framebuffer-receives-scanout-frame"
          evidence="fake backend emits frame → FramebufferSurface receives bytes"/>
    <gate test="integration-pointer-event-reaches-backend"
          evidence="pointer event on surface → backend.recorded-pointer-events length +1"/>
    <gate test="integration-key-event-reaches-backend"
          evidence="key event on surface → backend.recorded-key-events length +1"/>
    <gate test="integration-ctrl-alt-releases-input"
          evidence="Ctrl+Alt keydown → input-captured? false, surface blur"/>
  </gates>
</wireframe>
```

---

