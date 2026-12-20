# cedar-policy-editor

> Split out of ADDITIONAL-FEATURES-CEDAR.md §5 — Cedar policy editor

## 5) Wireframe — `cedar-policy-editor`

Use a wide **sheet** rather than a centered modal; a code editor and validation messages need horizontal room.

```xml
<wireframe id="cedar-policy-editor" route=":overlay" theme="dark">
  <meta>
    <title>Cedar policy editor</title>
    <purpose>
      Create or edit a static Cedar policy. Form and Code tabs stay in
      sync through canonical Cedar. Validation errors block save in
      strict mode. Effect, principal, and resource are immutable on
      edit; Duplicate creates a new policy.
    </purpose>
    <source-tests>
      cedar-editor-form-generates-cedar,
      cedar-editor-code-parses-and-validates,
      cedar-editor-save-disabled-on-schema-error,
      cedar-static-policy-effect-principal-resource-locked-on-edit,
      cedar-editor-switch-to-form-disabled-on-syntax-error,
      cedar-editor-warnings-require-acknowledgement
    </source-tests>
  </meta>

  <sheet bind=":cedar/editor-open?"
         side="right" size="760"
         title-bind=":cedar/editor/title"
         on-dismiss=":cedar/editor/close">

    <row gap="8" align="center">
      <status-tag bind=":cedar/editor/validation-label"
                  tone=":cedar/editor/validation-tone"/>
      <label bind=":cedar/editor/dirty-label" tone="muted"/>
      <spacer flex="1"/>
      <button variant="ghost" icon="copy"
              label="Duplicate"
              visible-when="(= (:cedar/editor/mode s) :edit)"
              on=":cedar/editor/duplicate"/>
    </row>

    <tabs bind=":cedar/editor/tab"
          on=":cedar/editor/set-tab">
      <tab id="form" icon="list" label="Form"
           disabled-when=":cedar/editor/code-syntax-error"/>
      <tab id="code" icon="code" label="Code"/>
    </tabs>

    <!-- ═══════════ FORM ═══════════ -->
    <state-case tab=":form">

      <text-field label="Policy name"
                  bind=":cedar/editor/draft/name"
                  placeholder="e.g. agents-may-run-sandboxes-on-running-vms"
                  required="true"/>

      <text-field label="Description"
                  bind=":cedar/editor/draft/description"
                  placeholder="What this policy is for"/>

      <section title="Effect" required="true">
        <segmented-control bind=":cedar/editor/draft/effect"
                           on=":cedar/editor/set-effect"
                           disabled-when="(= (:cedar/editor/mode s) :edit)">
          <segment value=":permit" icon="check" label="Permit"/>
          <segment value=":forbid" icon="x" label="Forbid"/>
        </segmented-control>
        <helper-text visible-when="(= (:cedar/editor/mode s) :edit)">
          Effect cannot be changed on an existing static policy.
          Use Duplicate to create a new policy with a different effect.
        </helper-text>
      </section>

      <section title="Principal scope" required="true">
        <select bind=":cedar/editor/draft/principal-kind"
                on-change=":cedar/editor/set-principal-kind"
                disabled-when="(= (:cedar/editor/mode s) :edit)">
          <option value=":any" label="Any principal"/>
          <option value=":eq"  label="== entity"/>
          <option value=":in"  label="in entity or group"/>
          <option value=":is"  label="is entity type"/>
        </select>
        <text-field bind=":cedar/editor/draft/principal-value"
                    visible-when="(not= (:cedar/editor/draft/principal-kind s) :any)"
                    placeholder="Hyperjay::Agent::&quot;tok_...&quot;"
                    font="mono"
                    disabled-when="(= (:cedar/editor/mode s) :edit)"/>
        <helper-text visible-when="(= (:cedar/editor/mode s) :edit)">
          Principal cannot be changed on an existing static policy.
        </helper-text>
      </section>

      <section title="Action scope" required="true">
        <select bind=":cedar/editor/draft/action-kind"
                on-change=":cedar/editor/set-action-kind">
          <option value=":any" label="Any action"/>
          <option value=":eq"  label="== action"/>
          <option value=":in"  label="in action group or set"/>
        </select>
        <text-field bind=":cedar/editor/draft/action-value"
                    visible-when="(not= (:cedar/editor/draft/action-kind s) :any)"
                    placeholder="Hyperjay::Action::&quot;sandbox.exec&quot;"
                    font="mono"/>
        <helper-text>Action and conditions are editable on an existing policy.</helper-text>
      </section>

      <section title="Resource scope" required="true">
        <select bind=":cedar/editor/draft/resource-kind"
                on-change=":cedar/editor/set-resource-kind"
                disabled-when="(= (:cedar/editor/mode s) :edit)">
          <option value=":any" label="Any resource"/>
          <option value=":eq"  label="== entity"/>
          <option value=":in"  label="in entity or group"/>
          <option value=":is"  label="is entity type"/>
        </select>
        <text-field bind=":cedar/editor/draft/resource-value"
                    visible-when="(not= (:cedar/editor/draft/resource-kind s) :any)"
                    placeholder="Hyperjay::VM::&quot;vm-1&quot;"
                    font="mono"
                    disabled-when="(= (:cedar/editor/mode s) :edit)"/>
        <helper-text visible-when="(= (:cedar/editor/mode s) :edit)">
          Resource cannot be changed on an existing static policy.
        </helper-text>
      </section>

      <section title="Conditions">
        <helper-text>
          Every when clause must evaluate true; every unless clause
          must evaluate false for the policy to match.
        </helper-text>

        <reorderable-list bind=":cedar/editor/draft/conditions"
                          on-reorder=":cedar/editor/reorder-conditions">
          <row>
            <drag-handle/>
            <select bind=":row/kind" on-change=":cedar/editor/set-condition-kind">
              <option value=":when" label="when"/>
              <option value=":unless" label="unless"/>
            </select>
            <code-editor bind=":row/expression"
                         on-change=":cedar/editor/set-condition-expr"
                         lang="cedar" rows="2"
                         placeholder="resource.agentEligible == true"/>
            <icon-button icon="x" tooltip="Remove condition"
                         on=":cedar/editor/remove-condition"/>
          </row>
        </reorderable-list>

        <button variant="ghost" icon="plus"
                label="Add condition"
                on=":cedar/editor/add-condition"/>
      </section>

      <section title="Generated policy">
        <code-block bind=":cedar/editor/generated-cedar"
                    lang="cedar"
                    copy-button="true"/>
      </section>

    </state-case>

    <!-- ═══════════ CODE ═══════════ -->
    <state-case tab=":code">
      <code-editor bind=":cedar/editor/draft/cedar-text"
                   on-change=":cedar/editor/set-code"
                   lang="cedar"
                   rows="24"
                   line-numbers="true"
                   placeholder="permit (principal, action, resource);"/>
      <helper-text>
        The Code tab is canonical. Switching back to Form requires a
        syntactically valid policy.
      </helper-text>
    </state-case>

    <!-- ═══════════ VALIDATION ═══════════ -->
    <section title="Validation">
      <alert visible-when=":cedar/editor/parse-error"
             tone="danger"
             title="Cedar syntax error"
             body-bind=":cedar/editor/parse-error"/>

      <alert visible-when="(seq (:cedar/editor/validation-errors s))"
             tone="danger"
             title="Schema validation errors"
             body="These errors would make the policy invalid against the current schema.">
        <list-tree bind=":cedar/editor/validation-errors">
          <row>
            <label bind=":row/message"/>
            <label bind=":row/location" font="mono" tone="muted"/>
          </row>
        </list-tree>
      </alert>

      <alert visible-when="(and (empty? (:cedar/editor/validation-errors s))
                                (seq (:cedar/editor/validation-warnings s)))"
             tone="warning"
             title="Validation warnings"
             body="The policy is valid, but some expressions may always be false or redundant.">
        <list-tree bind=":cedar/editor/validation-warnings">
          <row>
            <label bind=":row/message"/>
            <label bind=":row/location" font="mono" tone="muted"/>
          </row>
        </list-tree>
        <checkbox bind=":cedar/editor/draft/ack-warnings"
                  label="I understand these warnings"/>
      </alert>

      <alert visible-when=":cedar/editor/valid?"
             tone="success"
             title="Policy is valid"
             body-bind=":cedar/editor/valid-body"/>
    </section>

    <footer>
      <button variant="ghost" label="Cancel"
              on=":cedar/editor/close"/>
      <spacer flex="1"/>
      <button variant="ghost" icon="check"
              label="Validate"
              on=":cedar/editor/validate"/>
      <button variant="primary" icon="save"
              label-bind=":cedar/editor/save-label"
              disabled-when="(not (:cedar/editor/saveable? s))"
              on=":cedar/editor/save"/>
    </footer>
  </sheet>
</wireframe>
```

The editor’s `saveable?` predicate should be:

```clojure
(and valid?
     dirty?
     (not parse-error?)
     (empty? validation-errors)
     (or (empty? validation-warnings) ack-warnings)
     (or (not= validation-mode :strict) valid?))
```

That mirrors AWS’s behavior: when validation is on, a policy that fails validation is rejected and the update is not saved.

---


## covered-by-writ (tbd)
- Save       -> pure/save-policy    (map? guard, conj :valid)
- Duplicate  -> pure/duplicate-policy (name-copy)
- Principal  -> pure/set-principal-kind
TBD: prove save-policy assigns :validation :valid and unique id.
