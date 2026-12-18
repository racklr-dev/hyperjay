# Screen 01 — Create Virtual Machine (7-step wizard)

```xml
<wireframe id="create-vm" route="[:new-vm step]" theme="dark">
  <meta>
    <title>New Virtual Machine</title>
    <purpose>
      Guided 7-step wizard that builds a VM spec and submits it to
      hyperjay.vm.lifecycle/start. Replaces the previous broken form.
      Every selection control is a controlled component bound to
      :new-vm/* and wired through :new-vm/set-* events.
    </purpose>
    <source-tests>
      wizard-render-uses-stepper-not-number-pills,
      wizard-step-1-uses-text-field-for-name,
      wizard-step-1-uses-segmented-control-for-mode,
      wizard-step-1-uses-radio-cards-for-os,
      wizard-step-2-uses-combobox-for-image,
      wizard-step-2-no-orphan-registry-label,
      wizard-step-2-loading-uses-skeleton-not-button,
      wizard-step-3-uses-radio-cards-with-descriptions,
      wizard-step-3-profiles-not-derived-from-name,
      wizard-step-4-uses-number-field-or-scrub-field,
      wizard-step-5-switch-label-not-clipped,
      wizard-next-disabled-on-invalid-step,
      wizard-create-disabled-until-valid,
      wizard-back-preserves-all-values,
      wizard-review-uses-property-inspector,
      wizard-no-plain-pills-anywhere
    </source-tests>
  </meta>

  <layout>
    <region name="wizard-container" width="720" align="center" padding="32">

      <!-- WIZARD CHROME ------------------------------------------------ -->
      <wizard-header>
        <title>New Virtual Machine</title>
        <subtitle bind=":new-vm/name" placeholder="Untitled VM"/>
        <close-button icon="x" on=":new-vm/cancel"/>
      </wizard-header>

      <stepper bind=":new-vm/step" total="7" clickable-steps="visited"
               on=":new-vm/goto">
        <!-- CUI: Breadcrumb, pagination and stepper.
             Not numbered pills. Steps are labelled, the active step
             is highlighted with a filled indicator, completed steps
             show a check, and future steps are greyed. -->
        <step index="1" label="Basics"     icon="info"/>
        <step index="2" label="Image"      icon="box"/>
        <step index="3" label="Profile"    icon="layers"/>
        <step index="4" label="Resources"  icon="cpu"/>
        <step index="5" label="Storage"    icon="drive"/>
        <step index="6" label="Sharing"    icon="folder"/>
        <step index="7" label="Review"     icon="check-circle"/>
      </stepper>

      <!-- STEP BODY ---------------------------------------------------- -->
      <step-body bind=":new-vm/step">

        <!-- ═══════════════ STEP 1 — BASICS ═══════════════ -->
        <state-case step="1">
          <section title="Name" required="true">
            <text-field bind=":new-vm/name"
                        on=":new-vm/set-name"
                        placeholder="e.g. dev-alpine"
                        max-length="64"
                        autofocus="true"
                        validation=":new-vm/name-valid?"
                        error-bind=":new-vm/name-error"
                        suffix-icon="check" visible-when=":new-vm/name-valid?"/>
            <!-- Name validation: non-empty, unique within fleet, no control chars. -->
          </section>

          <section title="Execution mode" required="true">
            <segmented-control bind=":new-vm/mode" on=":new-vm/set-mode">
              <segment value=":virtualize" icon="zap"  label="Virtualize"
                       tooltip="Hardware acceleration via hypervisor. Faster; requires host support."/>
              <segment value=":emulate"    icon="cpu"  label="Emulate"
                       tooltip="Full CPU emulation. Portable; slower."/>
            </segmented-control>
            <helper-text bind=":new-vm/mode-helper"/>
              <!-- "Virtualize uses Apple Hypervisor / KVM / HVF." -->
          </section>

          <section title="Operating system" required="true">
            <radio-cards bind=":new-vm/os" on=":new-vm/set-os" columns="3">
              <option value=":windows" icon="windows-logo" title="Windows"
                      desc="Windows 10 / 11 guest profiles"/>
              <option value=":linux"   icon="linux-logo"   title="Linux"
                      desc="Alpine, Ubuntu, Fedora, Arch profiles"/>
              <option value=":macos"   icon="apple-logo"   title="macOS"
                      desc="Virtualization.framework guests"/>
            </radio-cards>
          </section>
        </state-case>

        <!-- ═══════════════ STEP 2 — IMAGE ═══════════════ -->
        <state-case step="2">
          <section title="Image" required="true">
            <combobox bind=":new-vm/image-search"
                      value-bind=":new-vm/image"
                      on-search=":new-vm/search-image"
                      on-select=":new-vm/select-image"
                      placeholder="Search docker.io, ghcr.io, or enter a local path"
                      prefix-icon="box"
                      suffix-icon="x" on-suffix=":new-vm/clear-image"
                      visible-when=":new-vm/image"/>
            <!-- The registry path (e.g. docker.io/library/alpine)
                 appears INSIDE the combobox value chip, never as an
                 orphan label above it. -->

            <combobox-popover visible-when=":new-vm/image-popover-open?">
              <state-case image-status=":loading">
                <skeleton-group rows="5" avatar="true"/>
              </state-case>
              <state-case image-status=":error">
                <alert tone="danger"
                       title="Could not fetch image"
                       body-bind=":new-vm/image-error"/>
                <button variant="ghost" icon="refresh"
                        label="Retry" on=":new-vm/search-image"/>
              </state-case>
              <state-case image-status=":loaded">
                <list-tree bind=":new-vm/image-results"
                           on-select=":new-vm/select-image">
                  <row>
                    <icon bind=":row/registry-icon"/>
                    <label bind=":row/ref"/>
                    <status-tag bind=":row/arch" compact="true"/>
                    <label bind=":row/size" tone="muted"/>
                  </row>
                </list-tree>
              </state-case>
              <state-case image-status=":idle">
                <empty-state icon="box"
                             title="No image selected"
                             description="Pick a preset below or search a registry."/>
              </state-case>
            </combobox-popover>

            <section title="Presets">
              <!-- Presets are curated image+profile combos from the
                   catalog. Never derived from the VM name. -->
              <toggle-group bind=":new-vm/preset" on=":new-vm/select-preset">
                <option value=":alpine-3.20" label="Alpine 3.20" desc="Minimal musl base"/>
                <option value=":alpine-3.20-weave" label="Weave Alpine 3.20"
                        desc="Alpine + weave networking"/>
                <option value=":ubuntu-24.04" label="Ubuntu 24.04" desc="glibc base"/>
              </toggle-group>
            </section>

            <card visible-when=":new-vm/image">
              <metric label="Digest"  bind=":new-vm/image-digest"/>
              <metric label="Arch"    bind=":new-vm/image-arch"/>
              <metric label="Size"    bind=":new-vm/image-size"/>
            </card>
          </section>
        </state-case>

        <!-- ═══════════════ STEP 3 — PROFILE ═══════════════ -->
        <state-case step="3">
          <section title="Desktop profile" required="true">
            <radio-cards bind=":new-vm/profile"
                         on=":new-vm/set-profile"
                         columns="2">
              <option value=":x11-desktop"
                      icon="monitor"
                      title="X11 desktop"
                      desc="Xorg + openbox + xterm on virtio-gpu scanout"/>
              <option value=":wayland-desktop"
                      icon="monitor"
                      title="Wayland desktop"
                      desc="Weston/Sway on virtio-gpu"/>
              <option value=":single-x11-app"
                      icon="app-window"
                      title="Single X11 app"
                      desc="Run one application fullscreen, no WM"/>
              <option value=":xfce4-desktop"
                      icon="layout"
                      title="XFCE4 desktop"
                      desc="Full desktop environment"/>
              <option value=":headless"
                      icon="terminal"
                      title="Headless"
                      desc="No display; serial console only"/>
            </radio-cards>
            <helper-text bind=":new-vm/profile-helper"/>
              <!-- e.g. "X11 desktop boots to openbox with xterm." -->
          </section>
        </state-case>

        <!-- ═══════════════ STEP 4 — RESOURCES ═══════════════ -->
        <state-case step="4">
          <section title="CPU and memory">
            <row>
              <number-field bind=":new-vm/vcpus"
                            on=":new-vm/set-vcpus"
                            label="vCPUs"
                            min="1" max="16" step="1"
                            suffix="cores"/>
              <slider bind=":new-vm/vcpus" min="1" max="16"
                      on=":new-vm/set-vcpus"
                      ticks="true" show-value="true"/>
            </row>
            <row>
              <scrub-field bind=":new-vm/ram-mib"
                           on=":new-vm/set-ram"
                           label="Memory"
                           min="128" max="65536" step="128"
                           unit="MiB"
                           presets="[512,1024,2048,4096,8192]"/>
            </row>
            <alert tone="warning"
                   visible-when=":new-vm/ram-exceeds-host?"
                   title="Memory exceeds host available"
                   body="The VM may fail to start or pressure the host."/>
          </section>

          <section title="Display">
            <select bind=":new-vm/display-protocol"
                    on=":new-vm/set-display-protocol"
                    label="Protocol">
              <option value=":virtio-gpu" label="virtio-gpu (recommended)"/>
              <option value=":vga"        label="VGA (legacy)"/>
              <option value=":none"       label="None (headless)"/>
            </select>
            <switch bind=":new-vm/keyboard?" on=":new-vm/set-keyboard" label="Enable keyboard"/>
            <switch bind=":new-vm/mouse?"    on=":new-vm/set-mouse"    label="Enable mouse"/>
          </section>
        </state-case>

        <!-- ═══════════════ STEP 5 — STORAGE ═══════════════ -->
        <state-case step="5">
          <section title="Storage">
            <row>
              <switch bind=":new-vm/storage-create?"
                      on=":new-vm/set-storage-create"
                      label="Custom disk size / format"/>
                <!-- Label alignment: label column 200px, control column
                     auto, never overlapping. -->
            </row>

            <visible-when=":new-vm/storage-create?">
              <number-field bind=":new-vm/storage-size-mib"
                            on=":new-vm/set-storage-size"
                            label="Size (MiB)"
                            min="512" max="1048576" step="512"/>
              <select bind=":new-vm/storage-format"
                      on=":new-vm/set-storage-format"
                      label="Format">
                <option value=":qcow2" label="qcow2"/>
                <option value=":raw"   label="raw"/>
              </select>
              <label bind=":new-vm/storage-path" tone="muted"/>
                <!-- Default: ~/.hyperjay/vms/<name>/disk.qcow2 -->
            </visible-when>

            <visible-when="(not (:new-vm/storage-create? s))">
              <label tone="muted">
                Default disk image; created on first boot.
              </label>
            </visible-when>

            <section title="Attach existing disk (optional)">
              <dropzone on-drop=":new-vm/attach-disk"
                        accept="[.qcow2,.raw,.img,.vmdk,.vdi]"
                        label="Drop a disk image here or"/>
              <file-picker on-select=":new-vm/attach-disk"
                           accept="[.qcow2,.raw,.img,.vmdk,.vdi]"
                           label="Browse…"/>
            </section>
          </section>
        </state-case>

        <!-- ═══════════════ STEP 6 — SHARING ═══════════════ -->
        <state-case step="6">
          <section title="Shared directories">
            <reorderable-list bind=":new-vm/shares"
                              on-reorder=":new-vm/reorder-shares">
              <row>
                <drag-handle/>
                <icon name="folder"/>
                <label bind=":row/host-path"/>
                <label bind=":row/tag" tone="muted"/>
                <switch bind=":row/read-only?" label="Read-only"
                        on=":new-vm/set-share-readonly"/>
                <icon-button icon="x" tooltip="Remove share"
                             on=":new-vm/remove-share"/>
              </row>
            </reorderable-list>

            <empty-state visible-when="(empty? (:new-vm/shares s))"
                         icon="folder"
                         title="No directories shared"
                         description="Add a host folder to expose inside the guest."/>

            <button variant="ghost" icon="plus"
                    label="Add folder" on=":new-vm/add-share"/>
            <file-picker visible-when=":new-vm/adding-share?"
                         on-select=":new-vm/confirm-share"
                         on-cancel=":new-vm/cancel-share"
                         mode="directory"/>
          </section>
        </state-case>

        <!-- ═══════════════ STEP 7 — REVIEW ═══════════════ -->
        <state-case step="7">
          <section title="Review">
            <property-inspector bind=":new-vm/effective-spec">
              <group label="Basics">
                <prop label="Name"     bind=":new-vm/name"/>
                <prop label="Mode"     bind=":new-vm/mode"/>
                <prop label="OS"       bind=":new-vm/os"/>
              </group>
              <group label="Image">
                <prop label="Image"    bind=":new-vm/image"/>
                <prop label="Digest"   bind=":new-vm/image-digest"/>
              </group>
              <group label="Profile">
                <prop label="Profile"  bind=":new-vm/profile"/>
                <prop label="Display"  bind=":new-vm/display-protocol"/>
                <prop label="Input"    bind=":new-vm/input-summary"/>
              </group>
              <group label="Resources">
                <prop label="vCPUs"    bind=":new-vm/vcpus"/>
                <prop label="Memory"   bind=":new-vm/ram-mib" unit="MiB"/>
              </group>
              <group label="Storage">
                <prop label="Mode"     bind=":new-vm/storage-mode-summary"/>
                <prop label="Size"     bind=":new-vm/storage-size-mib" unit="MiB"/>
                <prop label="Format"   bind=":new-vm/storage-format"/>
                <prop label="Attached" bind=":new-vm/attached-disks-summary"/>
              </group>
              <group label="Sharing">
                <prop label="Folders"  bind=":new-vm/shares-count"/>
              </group>
              <accordion label="Raw spec (developer)" collapsed="true">
                <code-block bind=":new-vm/raw-spec" lang="edn"/>
              </accordion>
            </property-inspector>
          </section>
        </state-case>

      </step-body>

      <!-- WIZARD FOOTER ------------------------------------------------- -->
      <wizard-footer>
        <button variant="ghost" icon="arrow-left"
                label="Back"
                on=":new-vm/back"
                disabled-when="(= (:new-vm/step s) 1)"/>

        <spacer flex="1"/>

        <button variant="ghost"
                label="Cancel"
                on=":new-vm/cancel"/>

        <confirm-button variant="primary"
                        label="Next"
                        on=":new-vm/next"
                        visible-when="(< (:new-vm/step s) 7)"
                        disabled-when="(not (:new-vm/valid-step? s))"/>

        <confirm-button variant="primary"
                        label="Create Virtual Machine"
                        on=":new-vm/create"
                        visible-when="(= (:new-vm/step s) 7)"
                        disabled-when="(not (:new-vm/valid-all? s))"
                        requires-confirm="false"/>
      </wizard-footer>

      <!-- IN-PROGRESS OVERLAY WHEN CREATE IS DISPATCHED ---------------- -->
      <dialog bind=":new-vm/creating?" modal="true" title="Creating virtual machine">
        <progress bind=":new-vm/create-progress"/>
        <status-spinner label="<phase text>"/>
          <!-- phase text from :new-vm/create-phase:
               "Provisioning disk", "Resolving image", "Registering VM" -->
        <button variant="ghost" label="Cancel"
                on=":new-vm/cancel-create"/>
      </dialog>

      <!-- ERROR STATE ON CREATE ---------------------------------------- -->
      <alert tone="danger"
             visible-when=":new-vm/create-error"
             title="Could not create virtual machine"
             body-bind=":new-vm/create-error">
        <button variant="ghost" icon="refresh"
                label="Retry" on=":new-vm/create"/>
        <button variant="ghost"
                label="Back to review" on=":new-vm/goto 7"/>
      </alert>

    </region>
  </layout>

  <bindings>
    <state :new-vm/step             int 1..7 default="1"/>
    <state :new-vm/visited          set of int default="#{1}"/>
    <state :new-vm/name             string default=""/>
    <state :new-vm/mode             #{:virtualize :emulate} default=":virtualize"/>
    <state :new-vm/os               #{:windows :linux :macos} default=":linux"/>
    <state :new-vm/image-search     string default=""/>
    <state :new-vm/image-status     #{:idle :loading :loaded :error} default=":idle"/>
    <state :new-vm/image            string or nil default="nil"/>
    <state :new-vm/image-results    vector-of image-result default="[]"/>
    <state :new-vm/preset           keyword or nil default="nil"/>
    <state :new-vm/profile          keyword or nil default="nil"/>
    <state :new-vm/vcpus            int default="2"/>
    <state :new-vm/ram-mib          int default="1024"/>
    <state :new-vm/display-protocol #{:virtio-gpu :vga :none} default=":virtio-gpu"/>
    <state :new-vm/keyboard?        boolean default="true"/>
    <state :new-vm/mouse?           boolean default="true"/>
    <state :new-vm/storage-create?  boolean default="true"/>
    <state :new-vm/storage-size-mib int default="2048"/>
    <state :new-vm/storage-format   #{:qcow2 :raw} default=":qcow2"/>
    <state :new-vm/shares           vector-of share default="[]"/>
    <state :new-vm/creating?        boolean default="false"/>
    <state :new-vm/create-progress  float 0..1 default="0"/>
    <state :new-vm/create-error     string or nil default="nil"/>

    <derived :new-vm/name-valid?    -> (and (seq name) (unique-in-fleet? name) (<= (count name) 64))/>
    <derived :new-vm/valid-step?    -> per-step validator (name, image, profile, ...)/>
    <derived :new-vm/valid-all?     -> (every? step-valid? (range 1 8))/>

    <event :new-vm/set-name         -> (db/assoc-in [:new-vm :name] v)/>
    <event :new-vm/set-mode         -> (db/assoc-in [:new-vm :mode] v)/>
    <event :new-vm/set-os           -> (db/assoc-in [:new-vm :os] v)/>
    <event :new-vm/search-image     -> (async/fetch-image-search! q)/>
    <event :new-vm/select-image     -> (db/assoc-in [:new-vm :image] ref)/>
    <event :new-vm/select-preset    -> (apply-preset! preset)/>
    <event :new-vm/set-profile      -> (db/assoc-in [:new-vm :profile] p)/>
    <event :new-vm/set-vcpus        -> (db/assoc-in [:new-vm :vcpus] n)/>
    <event :new-vm/set-ram          -> (db/assoc-in [:new-vm :ram-mib] n)/>
    <event :new-vm/add-share        -> (db/assoc-in [:new-vm :adding-share?] true)/>
    <event :new-vm/confirm-share    -> (db/update :new-vm/shares conj share)/>
    <event :new-vm/remove-share     -> (db/update :new-vm/shares remove-idx)/>
    <event :new-vm/next             -> (when valid-step? (advance!))/ >
    <event :new-vm/back             -> (when (> step 1) (retreat!))/ >
    <event :new-vm/goto             -> (when (visited? n) (db/assoc-in [:new-vm :step] n))/ >
    <event :new-vm/create           -> (lifecycle/start! (:new-vm s))/ >
    <event :new-vm/cancel           -> (db/assoc :route :fleet)/ >
  </bindings>

  <gates>
    <gate test="wizard-render-uses-stepper-not-number-pills"
          evidence="rendered tree contains Stepper, zero bare :button with numeric label"/>
    <gate test="wizard-step-2-no-orphan-registry-label"
          evidence="no standalone text node matching registry regex outside Combobox"/>
    <gate test="wizard-step-2-loading-uses-skeleton-not-button"
          evidence="when image-status=:loading, tree contains SkeletonGroup and zero Button with label 'Loading...'"/>
    <gate test="wizard-step-3-profiles-not-derived-from-name"
          evidence="set name='asdf' → profile labels identical to catalog, none contain 'asdf'"/>
    <gate test="wizard-step-5-switch-label-not-clipped"
          evidence="bounding-box(switch-label) ∩ bounding-box(switch-control) = ∅"/>
    <gate test="wizard-create-disabled-until-valid"
          evidence="with image=nil, ConfirmButton 'Create Virtual Machine' disabled=true"/>
    <gate test="wizard-back-preserves-all-values"
          evidence="fill step 1 → next → back → name unchanged"/>
    <gate test="wizard-no-plain-pills-anywhere"
          evidence="all interactive controls are instances of ui/components/*"/>
  </gates>
</wireframe>
```

---

