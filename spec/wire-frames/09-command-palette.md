# Screen 09 — Command Palette (Cmd/Ctrl+K)

```xml
<wireframe id="command-palette" route=":overlay" theme="dark">
  <meta>
    <title>Command Palette</title>
    <purpose>
      Global action launcher bound to Cmd/Ctrl+K. Overlay dialog
      centered near top. Fuzzy search across all registered commands.
      Context-sensitive: VM-specific commands appear only when a VM
      is selected. Keyboard-first: arrows, Enter to run, Escape to
      dismiss. Recent commands shown when query is empty.
    </purpose>
    <source-tests>
      palette-opens-on-ctrl-k,
      palette-fuzzy-matches-command-label,
      palette-enter-runs-selected-command,
      palette-escape-dismisses,
      palette-vm-commands-only-when-vm-selected,
      palette-empty-state-on-no-match
    </source-tests>
  </meta>

  <layout>
    <!-- Modal overlay: dimmed backdrop + centered dialog. -->
    <dialog bind=":palette/open?"
            modal="true"
            position="top-center"
            width="640"
            max-height="70vh"
            dismiss-on-backdrop="true"
            on-dismiss=":palette/close"
            on-key-down=":palette/key-down">

      <command-palette bind=":palette/query"
                       on-change=":palette/set-query"
                       selected-index=":palette/selected-index"
                       on-select-index=":palette/set-selected"
                       on-run=":palette/run">

        <search-input>
          <text-field bind=":palette/query"
                      placeholder="Type a command or search…"
                      prefix-icon="search"
                      autofocus="true"
                      suffix-keycap="Esc"
                      on-suffix=":palette/close"/>
        </search-input>

        <!-- RESULTS LIST: grouped by category. -->
        <result-list bind=":palette/results"
                     empty-when="(and (seq (:palette/query s))
                                      (empty? (:palette/results s)))">

          <!-- EMPTY QUERY: Recent + Suggested ------------------------- -->
          <state-case query-state=":empty">
            <group label="Recent" visible-when="(seq (:palette/recent s))">
              <item bind=":palette/recent-items"
                    icon-bind=":item/icon"
                    label-bind=":item/label"
                    keycap-bind=":item/shortcut"
                    on-run=":palette/run"/>
            </group>
            <group label="Suggested">
              <item icon="plus"   label="New Virtual Machine…" keycap="Cmd/Ctrl+N"
                    on-run=":routes/open-new-vm"/>
              <item icon="server" label="Open Fleet"           keycap="Cmd/Ctrl+1"
                    on-run=":routes/fleet"/>
              <item icon="settings" label="Open Settings"      keycap="Cmd/Ctrl+,"
                    on-run=":routes/settings"/>
            </group>
          </state-case>

          <!-- WITH QUERY: grouped by category ------------------------ -->
          <state-case query-state=":query">
            <group label="VM Actions" visible-when="(:active-vm s)">
              <item icon="play"    label="Start VM"    keycap="Cmd/Ctrl+Enter"
                    on-run=":vm/start"
                    visible-when="(not= (:active-vm/phase s) :running)"/>
              <item icon="stop"    label="Stop VM"     keycap="Cmd/Ctrl+."
                    on-run=":vm/stop"
                    visible-when="(:active-vm/phase s #{:running :booting})"/>
              <item icon="pause"   label="Pause VM"
                    on-run=":vm/pause"
                    visible-when="(= (:active-vm/phase s) :running)"/>
              <item icon="refresh" label="Reboot VM"
                    on-run=":vm/reboot"
                    visible-when="(= (:active-vm/phase s) :running)"/>
              <item icon="camera"  label="Take Snapshot" keycap="Cmd/Ctrl+S"
                    on-run=":vm/snapshot"/>
              <item icon="maximize" label="Toggle Fullscreen" keycap="Cmd/Ctrl+F"
                    on-run=":display/enter-fullscreen"
                    visible-when="(:active-vm/display-ready? s)"/>
              <item icon="mouse-pointer-off" label="Release Input" keycap="Ctrl+Alt"
                    on-run=":input/release"
                    visible-when="(:active-vm/input-captured? s)"/>
              <item icon="trash"   label="Delete VM…"  danger="true"
                    on-run=":vm/delete-confirm"/>
            </group>

            <group label="Navigation">
              <item icon="server"   label="Go to Fleet"     keycap="Cmd/Ctrl+1"
                    on-run=":routes/fleet"/>
              <item icon="monitor"  label="Show Display tab" on-run=":active-vm/set-tab :display"/>
              <item icon="terminal" label="Show Console tab" on-run=":active-vm/set-tab :console"/>
              <item icon="sliders"  label="Show Inspector tab" on-run=":active-vm/set-tab :inspector"/>
              <item icon="camera"   label="Show Snapshots tab" on-run=":active-vm/set-tab :snapshots"/>
              <item icon="usb"      label="Show Devices tab"   on-run=":active-vm/set-tab :devices"/>
              <item icon="scroll"   label="Show Logs tab"      on-run=":active-vm/set-tab :logs"/>
              <item icon="settings" label="Open Settings"      keycap="Cmd/Ctrl+,"
                    on-run=":routes/settings"/>
            </group>

            <group label="Fleet">
              <item bind=":palette/fleet-matches"
                    icon-bind=":item/icon"
                    label-bind=":item/name"
                    subtitle-bind=":item/image"
                    on-run=":palette/open-vm"/>
            </group>
          </state-case>

          <empty-state visible-when="(and (seq (:palette/query s))
                                          (empty? (:palette/results s)))"
                       icon="search"
                       title="No matching commands"
                       description-bind=":palette/empty-description"/>
            <!-- "No command matches 'frobnicate'. Try 'start', 'snapshot', or a VM name." -->
        </result-list>

        <!-- FOOTER HINTS ----------------------------------------------- -->
        <palette-footer>
          <keycap>↑↓</keycap><label>Navigate</label>
          <keycap>Enter</keycap><label>Run</label>
          <keycap>Esc</keycap><label>Close</label>
          <spacer flex="1"/>
          <label bind=":palette/result-count" tone="muted"/>
        </palette-footer>

      </command-palette>
    </dialog>
  </layout>

  <bindings>
    <state :palette/open?          boolean default="false"/>
    <state :palette/query          string default=""/>
    <state :palette/selected-index int default="0"/>
    <state :palette/recent         vector-of command-id default="[]"/>

    <derived :palette/query-state  -> (if (str/blank? query) :empty :query)/>
    <derived :palette/results      -> (fuzzy/match (registry/commands state) query)/>
    <derived :palette/result-count -> (count (:palette/results s))/>
    <derived :palette/empty-description
      -> (str "No command matches '" query "'. Try 'start', 'snapshot', or a VM name.")/>

    <event :palette/open        -> (db/assoc :palette/open? true :palette/query "")/>
    <event :palette/close       -> (db/assoc :palette/open? false)/>
    <event :palette/set-query   -> (db/assoc :palette/query q :palette/selected-index 0)/>
    <event :palette/set-selected -> (db/assoc :palette/selected-index i)/>
    <event :palette/key-down    -> (navigate-or-run-or-close)/>
    <event :palette/run         -> (registry/invoke id + push-recent id)/>
  </bindings>

  <gates>
    <gate test="palette-opens-on-ctrl-k"
          evidence="global keydown Cmd/Ctrl+K → :palette/open? true"/>
    <gate test="palette-fuzzy-matches-command-label"
          evidence="query 'snap' → results include 'Take Snapshot' and 'Show Snapshots tab'"/>
    <gate test="palette-enter-runs-selected-command"
          evidence="Enter on selected 'Take Snapshot' → :vm/snapshot dispatched"/>
    <gate test="palette-vm-commands-only-when-vm-selected"
          evidence="with no VM selected, VM Actions group is absent"/>
    <gate test="palette-empty-state-on-no-match"
          evidence="query 'zzzz' → EmptyState present, result-count 0"/>
  </gates>
</wireframe>
```

---

