# image-flake-builder

> Split out of ADDITIONAL-FEATURES.md §2 — Extend image with Nix flake

# 2) Nix flakes → OCI image

## 2.1 Pipeline model

The supervisor runs a flake build in a disposable sandbox microVM (same mechanism as feature 1):

1. Resolve base OCI image → rootfs layer.
2. Add Nix store layer with flake source (`URL` | `Path` | `Inline flake.nix`).
3. Run `nix build <outputs> --no-link --print-out-paths` inside the sandbox; network off unless "Allow network" or substituters set.
4. Commit result as derived OCI image:
   - ref: `hyperjay/<base>+flake:<short-hash>` or a user tag
   - metadata: `{parent, flake: {source, outputs, lock_hash}, build: {log, size, digest}}`
5. Derived images appear in the image catalog with a "Nix flake" badge and lineage.

```c
typedef struct {
    bool open;
    char base_image[128];
    flake_source_kind kind;      /* URL | PATH | INLINE */
    char url[512];
    char path[512];
    char inline_nix[8192];
    char outputs[4][128]; int outputs_n;
    char output_draft[128];
    bool allow_network, use_cache;
    char substituters[256];
    bool building;
    float progress;
    char *log; size_t log_len;
    char error[512];
    char result_image[160];
    char result_digest[80];
    char result_size[32];
} flake_build;
```

## 2.2 Wireframe — `image-flake-builder` (dialog)

```xml
<wireframe id="image-flake-builder" route=":overlay" theme="dark">
  <meta>
    <title>Extend image with Nix flake</title>
    <purpose>
      Attach a flake to an OCI image, build its outputs in a sandbox,
      and register the result as a derived image usable by VMs.
      Opened from wizard Step 2 ("Add Nix flake…"), Inspector image
      section, or an image catalog row action.
    </purpose>
    <source-tests>
      flake-builder-url-path-inline-validation,
      flake-build-streams-log-and-creates-derived-image,
      flake-result-use-as-image-updates-wizard,
      flake-build-network-default-off,
      flake-build-runs-in-sandbox
    </source-tests>
  </meta>

  <dialog bind=":flake/builder-open?"
          modal="true" width="720"
          title="Extend image with Nix flake"
          on-dismiss=":flake/close">

    <property-inspector>
      <prop label="Base image" bind=":flake/base-image"/>
    </property-inspector>

    <segmented-control label="Flake source"
                       bind=":flake/source-kind"
                       on-change=":flake/set-source-kind">
      <segment value=":url"    icon="link" label="URL"/>
      <segment value=":path"   icon="folder" label="Path"/>
      <segment value=":inline" icon="code" label="Inline"/>
    </segmented-control>

    <state-case source-kind=":url">
      <text-field bind=":flake/url"
                  on-change=":flake/set-url"
                  font="mono"
                  placeholder="github:owner/repo#pkg or https://…/flake.nix"/>
    </state-case>

    <state-case source-kind=":path">
      <row gap="8" align="center">
        <label bind=":flake/path" font="mono" width="fill"/>
        <button variant="ghost" icon="folder" label="Choose…"
                on=":flake/pick-path"/>
      </row>
      <file-picker visible-when=":flake/picking-path?"
                   mode="file"
                   accept="[flake.nix]"
                   on-select=":flake/set-path"
                   on-cancel=":flake/cancel-pick"/>
    </state-case>

    <state-case source-kind=":inline">
      <code-editor bind=":flake/inline-nix"
                   on-change=":flake/set-inline"
                   lang="nix" rows="12"
                   placeholder="{ description = \"my flake\"; outputs = ...; }"/>
      <button variant="ghost" icon="plus"
              label="Insert minimal flake template"
              on=":flake/insert-template"/>
    </state-case>

    <section title="Outputs">
      <row gap="8" align="center">
        <text-field bind=":flake/output-draft"
                    on-change=":flake/set-output-draft"
                    font="mono"
                    placeholder="packages.x86_64-linux.default"
                    width="fill"/>
        <button variant="ghost" icon="plus" label="Add"
                disabled-when="(str/blank? (:flake/output-draft s))"
                on=":flake/add-output"/>
      </row>
      <chips bind=":flake/outputs" on-remove=":flake/remove-output"/>
      <helper-text visible-when="(zero? (:flake/outputs-count s))">
        No outputs selected. The flake's default package is built if supported.
      </helper-text>
    </section>

    <accordion label="Build options" collapsed="true">
      <switch label="Allow network during build"
              bind=":flake/allow-network?"
              on-change=":flake/set-allow-network"/>
      <switch label="Use binary cache"
              bind=":flake/use-cache?"
              on-change=":flake/set-use-cache"/>
      <text-field label="Extra substituters"
                  bind=":flake/substituters"
                  font="mono"
                  placeholder="https://cache.nixos.org"/>
    </accordion>

    <alert tone="warning"
           title="Flakes execute untrusted build code"
           body="Builds run in a disposable sandbox microVM with CPU/memory limits. Network is off by default."/>

    <progress visible-when=":flake/building?"
              bind=":flake/progress"/>

    <log-console visible-when="(:flake/log s)"
                 bind=":flake/log"
                 follow-tail="true"
                 font="mono"/>

    <alert tone="danger"
           visible-when=":flake/error"
           title="Flake build failed"
           body-bind=":flake/error"/>

    <card visible-when=":flake/result-image">
      <metric label="New image" bind=":flake/result-image" font="mono"/>
      <metric label="Digest"    bind=":flake/result-digest" font="mono"/>
      <metric label="Size"      bind=":flake/result-size"/>
      <row gap="8" align="center">
        <button variant="primary" icon="check"
                label="Use as image"
                on=":flake/use-result"/>
        <copy-button bind=":flake/result-image"
                     tooltip="Copy image ref"/>
      </row>
    </card>

    <footer>
      <button variant="ghost" label="Close" on=":flake/close"/>
      <spacer flex="1"/>
      <confirm-button variant="primary"
                      label="Build flake image"
                      disabled-when="(or (:flake/building? s)
                                         (not (:flake/valid? s)))"
                      on=":flake/build"/>
    </footer>
  </dialog>
</wireframe>
```

Hooks into existing screens:

```xml
<!-- Wizard Step 2 — under the image combobox and preset section -->
<accordion label="Extend with Nix flake (optional)" collapsed="true">
  <helper-text>Add packages or a devShell from a flake to this image.</helper-text>
  <button variant="ghost" icon="box"
          label="Open flake builder…"
          on=":flake/open-builder-for-wizard"/>
  <chips visible-when=":new-vm/flake" bind=":new-vm/flake-summary"
         on-remove=":new-vm/remove-flake"/>
</accordion>

<!-- Inspector → Image property / accordion section -->
<accordion-section id="image-flake" title="Nix flake">
  <property-inspector>
    <prop label="Flake source" bind=":active-vm/flake-source"/>
    <prop label="Outputs"      bind=":active-vm/flake-outputs"/>
    <prop label="Derived ref"  bind=":active-vm/image"/>
  </property-inspector>
  <button variant="ghost" icon="box"
          label="Extend with Nix flake…"
          on=":flake/open-builder-for-vm"/>
</accordion-section>
```

## 2.3 C lowering snippets

```c
/* build log streaming */
if (s->flake.log_len)
    cui_log_console(ui, "flake-log", s->flake.log, s->flake.log_len,
                    .follow_tail = true, .font = CUI_FONT_MONO);

/* result card */
if (s->flake.result_image[0]) {
    cui_card(ui, .pad = 14, .gap = 8) {
        cui_text(ui, "New image", .size = 12, .color = CUI_COLOR_TEXT_SECONDARY);
        cui_row(ui, .gap = 8, .align = CUI_ALIGN_CENTER) {
            cui_text(ui, s->flake.result_image, .font = CUI_FONT_MONO,
                     .width = CUI_FILL, .nowrap = true);
            cui_copy_button(ui, "copy-flake-ref", s->flake.result_image);
        }
        if (cui_button(ui, "Use as image", .icon = CUI_ICON_CHECK,
                       .variant = CUI_BUTTON_PRIMARY, .size = CUI_SIZE_SM))
            flake_use_as_image(s);
    }
}
```

Security gate: `flake-build-network-default-off` and `flake-build-runs-in-sandbox` are mandatory — the UI must never expose a build path that runs `nix` on the host.

---


## covered-by-writ (tbd)
- Choose…    -> stub choose-path! (canned)
- Build      -> pure/build-flake  (sets :building? :log)
- Add output -> pure/add-output   (conj + clear draft)
TBD: prove add-output clears :output-draft and appends.
