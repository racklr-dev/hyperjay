# Screen 05 — VM Detail: Inspector tab

```xml
<wireframe id="vm-detail-inspector" route="[:vm id :inspector]" theme="dark">
  <meta>
    <title>VM Detail — Inspector</title>
    <purpose>
      Structured view of everything the VM is configured with.
      Accordion sections group: Overview, System, Display, Input,
      Storage, Sharing, Devices, Raw spec (collapsed).
      Editable fields dispatch :vm/update-* which persist to the VM
      bundle. Raw spec is never the default view.
    </purpose>
    <source-tests>
      inspector-no-raw-edn-in-default-view,
      inspector-raw-config-collapsed-by-default,
      inspector-shows-resources-and-display-protocol,
      inspector-code-block-has-copy-button
    </source-tests>
  </meta>

  <layout>
    <region name="inspector-region" padding="24" max-width="840">

      <inspector-header>
        <title bind=":active-vm/name"/>
        <status-tag bind=":active-vm/phase"/>
        <spacer flex="1"/>
        <button variant="ghost" icon="folder"
                label="Show in file manager" on=":vm/reveal"/>
        <button variant="ghost" icon="copy"
                label="Clone VM" on=":vm/clone"/>
      </inspector-header>

      <!-- Sections: Accordion so users can collapse noise. First
           section expanded by default; Raw spec collapsed by default. -->
      <accordion id="inspector-accordion" allow-multiple="true">

        <!-- ── OVERVIEW ────────────────────────────────────────────── -->
        <accordion-section id="overview" title="Overview" expanded="true">
          <property-inspector>
            <prop label="Name"       bind=":active-vm/name"        editable="true"
                  on-change=":vm/update-name"/>
            <prop label="Image"      bind=":active-vm/image"/>
            <prop label="Digest"     bind=":active-vm/image-digest"/>
            <prop label="Profile"    bind=":active-vm/profile"/>
            <prop label="OS"         bind=":active-vm/os"/>
            <prop label="Uptime"     bind=":active-vm/uptime"/>
            <prop label="Created"    bind=":active-vm/created-at"/>
          </property-inspector>
        </accordion-section>

        <!-- ── SYSTEM ──────────────────────────────────────────────── -->
        <accordion-section id="system" title="System">
          <property-inspector>
            <prop label="vCPUs"    bind=":active-vm/vcpus"
                  editable="true" edit-kind="number"
                  min="1" max="16" step="1"
                  on-change=":vm/update-vcpus"
                  disabled-when="(:active-vm/phase s #{:running :booting})"/>
            <prop label="Memory"   bind=":active-vm/ram-mib" unit="MiB"
                  editable="true" edit-kind="scrub"
                  min="128" max="65536" step="128"
                  on-change=":vm/update-ram"
                  disabled-when="(:active-vm/phase s #{:running :booting})"/>
            <prop label="Mode"     bind=":active-vm/mode"
                  editable="true" edit-kind="segmented"
                  options="[:virtualize :emulate]"
                  on-change=":vm/update-mode"
                  disabled-when="(:active-vm/phase s #{:running :booting})"/>
          </property-inspector>
        </accordion-section>

        <!-- ── DISPLAY ─────────────────────────────────────────────── -->
        <accordion-section id="display" title="Display">
          <property-inspector>
            <prop label="Protocol"    bind=":active-vm/display-protocol"
                  editable="true" edit-kind="select"
                  options="[:virtio-gpu :vga :none]"
                  on-change=":vm/update-display-protocol"
                  disabled-when="(:active-vm/phase s #{:running :booting})"/>
            <prop label="Resolution"  bind=":active-vm/framebuffer-size-summary"/>
            <prop label="Keyboard"    bind=":active-vm/keyboard?"
                  editable="true" edit-kind="switch"
                  on-change=":vm/update-keyboard"/>
            <prop label="Mouse"       bind=":active-vm/mouse?"
                  editable="true" edit-kind="switch"
                  on-change=":vm/update-mouse"/>
            <prop label="Display state" bind=":active-vm/display-ready?"
                  renderer="badge"/>
          </property-inspector>
        </accordion-section>

        <!-- ── STORAGE ─────────────────────────────────────────────── -->
        <accordion-section id="storage" title="Storage">
          <table bind=":active-vm/disks" compact="true"
                 on-add=":vm/attach-disk"
                 on-remove=":vm/detach-disk-confirm">
            <column id="role"   header="Role"    bind=":row/role"/>
            <column id="format" header="Format"  bind=":row/format"/>
            <column id="size"   header="Size"    bind=":row/size" unit="GiB"/>
            <column id="path"   header="Path"    bind=":row/path" tone="muted"/>
            <column id="actions">
              <icon-button icon="eject" tooltip="Detach"
                           on=":vm/detach-disk-confirm"/>
            </column>
          </table>
          <button variant="ghost" icon="plus" label="Attach disk"
                  on=":vm/attach-disk"/>
        </accordion-section>

        <!-- ── SHARING ─────────────────────────────────────────────── -->
        <accordion-section id="sharing" title="Sharing">
          <reorderable-list bind=":active-vm/shares"
                            on-reorder=":vm/reorder-shares">
            <row>
              <drag-handle/>
              <icon name="folder"/>
              <label bind=":row/host-path"/>
              <label bind=":row/tag" tone="muted"/>
              <switch bind=":row/read-only?" label="Read-only"
                      on=":vm/update-share-readonly"/>
              <icon-button icon="x" tooltip="Remove"
                           on=":vm/remove-share-confirm"/>
            </row>
          </reorderable-list>
          <empty-state visible-when="(empty? (:active-vm/shares s))"
                       icon="folder"
                       title="No shared folders"
                       description="Shared folders appear in the guest as mounts."/>
          <button variant="ghost" icon="plus" label="Add folder"
                  on=":vm/add-share"/>
        </accordion-section>

        <!-- ── DEVICES ─────────────────────────────────────────────── -->
        <accordion-section id="devices" title="Devices">
          <table bind=":active-vm/devices" compact="true">
            <column id="kind"    header="Kind"    bind=":row/kind"/>
            <column id="name"    header="Name"    bind=":row/name"/>
            <column id="attached" header="Attached">
              <switch bind=":row/attached?" on=":vm/toggle-device"/>
            </column>
          </table>
          <button variant="ghost" icon="plus" label="Attach USB device"
                  on=":vm/pick-usb"/>
        </accordion-section>

        <!-- ── RAW SPEC — collapsed by default, DEBUG ONLY ─────────── -->
        <accordion-section id="raw" title="Raw spec (developer)" expanded="false">
          <alert tone="info"
                 title="Not intended for end users"
                 body="This is the underlying VM bundle definition."/>
          <code-block bind=":active-vm/raw-spec"
                      lang="edn"
                      wrap="false">
            <copy-button on=":inspector/copy-raw-spec"/>
          </code-block>
        </accordion-section>

      </accordion>

    </region>
  </layout>

  <bindings>
    <derived :active-vm/framebuffer-size-summary
      -> (str (:w size) "×" (:h size) " @ " (:scale size) "x")/>
    <event :vm/update-name             -> (lifecycle/update! :name v)/>
    <event :vm/update-vcpus            -> (lifecycle/update! :vcpus n)/>
    <event :vm/update-ram              -> (lifecycle/update! :ram-mib n)/>
    <event :vm/update-mode             -> (lifecycle/update! :mode k)/>
    <event :vm/update-display-protocol -> (lifecycle/update! :display-protocol k)/>
    <event :vm/update-keyboard         -> (lifecycle/update! :keyboard? b)/>
    <event :vm/update-mouse            -> (lifecycle/update! :mouse? b)/>
    <event :inspector/copy-raw-spec    -> (clipboard/write! (pr-str raw-spec))/ >
  </bindings>

  <gates>
    <gate test="inspector-no-raw-edn-in-default-view"
          evidence="rendered tree has no text nodes matching /\{:[a-z-]+/ outside the collapsed Raw section"/>
    <gate test="inspector-raw-config-collapsed-by-default"
          evidence="accordion-section #raw :expanded === false"/>
    <gate test="inspector-code-block-has-copy-button"
          evidence="CodeBlock subtree contains exactly one copy IconButton"/>
  </gates>
</wireframe>
```

---

