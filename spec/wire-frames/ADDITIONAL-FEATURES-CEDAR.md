Yes. The right analogue is **Amazon Verified Permissions** — the AWS console around Cedar: one **policy store**, a **schema**, **static policies**, a **validation mode**, and a **test bench**. You do not need policy templates or multi-store complexity in v1. Copy the Verified Permissions workflow, not the AWS service surface.

Two Cedar facts drive the UI design:

- A policy is `effect (principal, action, resource)` plus optional `when`/`unless` conditions and a mandatory semicolon. Annotations are optional metadata and do not affect evaluation.
- `forbid` overrides `permit`; if nothing permits, the result is deny. An invalid policy is ignored at runtime, so “no matching permit” also means default deny. The UI must make this visible.

AWS also makes one very useful UX restriction: **editing an existing static policy only allows changing the action or conditions**. Effect, principal, and resource are immutable; changing them requires delete-and-recreate. Copy that behavior — it prevents silent semantic rewrites.

---

## 1) What to copy from Verified Permissions

| AWS concept | hyperjay equivalent |
|---|---|
| Policy store | One default store per deployment/workspace |
| Static policy | Name + description + `permit`/`forbid` + scope + conditions |
| Schema | Entity types, attributes, actions, `appliesTo`, context |
| Strict / Off validation | Default **Strict**; turning off requires explicit confirmation |
| Test bench | Choose principal/action/resource/context, run authorization, show decision + determining policies |
| Policy validation | Parse + schema validation; errors block saves in strict mode |
| Policy editing restriction | Effect/principal/resource locked on edit; **Duplicate** to change them |
| Default deny | Empty policy store means deny everything; show this in the empty state and test bench |

AWS’s validation mode is literally **Strict (recommended)** or **Off**, and switching to Off requires typing a confirmation. That is a good pattern to keep.

Cedar validation needs a schema because the validator has to know the entity types, allowed attributes, actions, principal/resource types, and context shape. Without one, Cedar can parse the policy but cannot tell you that `principal.isAcctive` is a typo or that `principal.username > 2` is comparing a string to a number.

---

## 2) hyperjay authorization model

Suggested Cedar namespace:

```cedar
Hyperjay::User
Hyperjay::Agent
Hyperjay::Service

Hyperjay::VM
Hyperjay::Sandbox
Hyperjay::FlakeImage
Hyperjay::PolicyStore

Hyperjay::Action::"vm.start"
Hyperjay::Action::"vm.stop"
Hyperjay::Action::"vm.pause"
Hyperjay::Action::"vm.resume"
Hyperjay::Action::"vm.delete"
Hyperjay::Action::"sandbox.exec"
Hyperjay::Action::"sandbox.cancel"
Hyperjay::Action::"sandbox.read"
Hyperjay::Action::"flake.build"
Hyperjay::Action::"metadata.read"
Hyperjay::Action::"agent.claim"
```

Map runtime calls to Cedar requests:

- **Principal** — the authenticated token or user: `Hyperjay::Agent::"tok_..."`, `Hyperjay::User::"..."`, or `Hyperjay::Service::"faraday"`.
- **Action** — the MCP tool or metadata endpoint, e.g. `sandbox.exec`, `vm.start`.
- **Resource** — the target VM, sandbox, flake image, or policy store.
- **Context** — request-scoped facts: `mcpTool`, `tokenScopes`, `requestId`, `source`, maybe `agentClaimId`.

Example permit:

```cedar
permit (
  principal is Hyperjay::Agent,
  action == Hyperjay::Action::"sandbox.exec",
  resource is Hyperjay::VM
) when {
  resource.agentEligible == true &&
  resource.phase == "running"
};
```

Example forbid:

```cedar
forbid (
  principal,
  action in [
    Hyperjay::Action::"vm.stop",
    Hyperjay::Action::"vm.delete"
  ],
  resource is Hyperjay::VM
) when {
  resource.protected == true
};
```

The forbid wins even if a permit matches. The test bench should show both the final decision and the determining policies.

---

## 3) Screen placement

Put it under **Settings → Cedar policies**, not as a top-level VM tab. The screen has four internal sections:

1. **Policies** — table + editor sheet.
2. **Schema** — Cedar or JSON schema editor, entity/action summary, “revalidate all policies”.
3. **Test bench** — build an authorization request and see the decision.
4. **Store settings** — validation mode, store ID, export/import.

The header should always show:

- Policy store name
- Validation mode (`Strict` / `Off`) as a status tag
- Schema present / missing
- Policy count
- `New policy` primary action

If no schema exists, show a prominent warning: **without a schema, Cedar can parse but not type-check policies, and mistakes can silently result in deny**. Give a CTA to open the Schema editor.

---

## 4) Wireframe — `cedar-policy-manager`

```xml
<wireframe id="cedar-policy-manager" route="[:settings :cedar]" theme="dark">
  <meta>
    <title>Cedar policy manager</title>
    <purpose>
      Manage the hyperjay Cedar policy store: policies, schema,
      validation mode, and a runtime-equivalent test bench.
      Policies gate MCP tools and metadata API calls.
    </purpose>
    <source-tests>
      cedar-policy-screen-empty-state,
      cedar-policy-table-renders-effect-and-validation,
      cedar-schema-missing-warning-visible,
      cedar-validation-mode-strict-by-default,
      cedar-validation-off-requires-confirm,
      cedar-test-bench-default-deny,
      cedar-test-bench-forbid-overrides-permit
    </source-tests>
  </meta>

  <layout>
    <region name="cedar-region" padding="24" max-width="1080">

      <section-header>
        <title>Cedar policies</title>
        <subtitle bind=":cedar/store-name" tone="muted"/>
        <status-tag bind=":cedar/validation-mode-label"
                    tone=":cedar/validation-mode-tone"/>
        <spacer flex="1"/>
        <button variant="ghost" icon="beaker"
                label="Test bench"
                on=":cedar/open-test-bench"/>
        <button variant="primary" icon="plus"
                label="New policy"
                on=":cedar/open-create-policy"/>
      </section-header>

      <card id="cedar-store-summary">
        <metric label="Policy store" bind=":cedar/store-id"/>
        <metric label="Policies" bind=":cedar/policy-count"/>
        <metric label="Schema" bind=":cedar/schema-summary"/>
        <metric label="Validation" bind=":cedar/validation-mode-label"/>
      </card>

      <alert visible-when="(not (:cedar/schema-present? s))"
             tone="warning"
             title="No schema loaded"
             body="Cedar can parse policies without a schema, but it cannot catch typos or type errors. Invalid policies are ignored at runtime and can silently produce deny.">
        <button variant="ghost" icon="code"
                label="Open schema editor"
                on=":cedar/set-section :schema"/>
      </alert>

      <segmented-control bind=":cedar/section"
                         on=":cedar/set-section">
        <segment value=":policies"   icon="list"     label="Policies"/>
        <segment value=":schema"     icon="code"     label="Schema"/>
        <segment value=":test-bench" icon="beaker"   label="Test bench"/>
        <segment value=":settings"   icon="settings" label="Store settings"/>
      </segmented-control>

      <!-- ═══════════ POLICIES ═══════════ -->
      <state-case section=":policies">

        <filter-bar>
          <text-field bind=":cedar/policy-search"
                      placeholder="Filter by name, ID, principal, action, resource"
                      prefix-icon="search"
                      suffix-icon="x" on-suffix=":cedar/clear-policy-search"/>
          <segmented-control bind=":cedar/policy-filter"
                             on=":cedar/set-policy-filter">
            <segment value=":all"     label="All"/>
            <segment value=":permit"  label="Permit"/>
            <segment value=":forbid"  label="Forbid"/>
            <segment value=":invalid" label="Invalid"/>
          </segmented-control>
          <spacer flex="1"/>
          <button variant="primary" icon="plus"
                  label="New policy"
                  on=":cedar/open-create-policy"/>
        </filter-bar>

        <table bind=":cedar/filtered-policies"
               selected=":cedar/selected-policy-id"
               on-select=":cedar/select-policy"
               on-double-click=":cedar/open-edit-policy"
               on-context-menu=":cedar/open-policy-menu"
               empty-when="(empty? (:cedar/policies s))">

          <column id="validation" width="32" header="">
            <status-dot bind=":row/validation-status"/>
          </column>

          <column id="name" header="Policy" width="auto" sortable="true">
            <row>
              <label bind=":row/name" weight="semibold" nowrap="true"/>
              <label bind=":row/policy-id" font="mono" size="11" tone="muted"/>
            </row>
          </column>

          <column id="effect" header="Effect" width="90">
            <badge bind=":row/effect-label"
                   tone=":row/effect-tone"/>
          </column>

          <column id="scope" header="Scope" width="auto">
            <label bind=":row/scope-summary" nowrap="true"/>
          </column>

          <column id="conditions" header="Conditions" width="120">
            <chips bind=":row/condition-summary" compact="true"/>
          </column>

          <column id="status" header="Validation" width="120">
            <status-tag bind=":row/validation-label"
                        tone=":row/validation-tone"/>
          </column>

          <column id="modified" header="Modified" width="140">
            <label bind=":row/modified-at" tone="muted"/>
          </column>

          <column id="actions" width="100">
            <icon-button icon="pencil" tooltip="Edit policy"
                         on=":cedar/open-edit-policy"/>
            <icon-button icon="copy" tooltip="Duplicate policy"
                         on=":cedar/duplicate-policy"/>
            <icon-button icon="trash" tooltip="Delete policy"
                         danger="true"
                         on=":cedar/delete-policy-confirm"/>
          </column>

          <context-menu on=":cedar/policy-context-action">
            <item label="Edit policy" icon="pencil"
                  on=":cedar/open-edit-policy"/>
            <item label="Duplicate policy" icon="copy"
                  on=":cedar/duplicate-policy"/>
            <item label="Copy policy ID" icon="copy"
                  on=":cedar/copy-policy-id"/>
            <separator/>
            <item label="Delete policy" icon="trash" danger="true"
                  on=":cedar/delete-policy-confirm"/>
          </context-menu>
        </table>

        <empty-state visible-when="(empty? (:cedar/policies s))"
                     icon="shield"
                     title="No Cedar policies"
                     description="Cedar defaults to deny. With no permit policies, all MCP tools and metadata API calls are denied.">
          <button variant="primary" icon="plus"
                  label="Create first policy"
                  on=":cedar/open-create-policy"/>
        </empty-state>

        <empty-state visible-when="(and (seq (:cedar/policies s))
                                        (empty? (:cedar/filtered-policies s)))"
                     icon="filter"
                     title="No policies match the current filter"
                     description="Try a different search, effect, or validation filter."
                     actions="[ghost Clear filters]"
                     on-primary=":cedar/clear-policy-filters"/>

        <confirm-popover bind=":cedar/delete-policy-confirm-id" danger="true">
          <title>Delete policy "<span bind=':cedar/delete-policy-name'/>"?</title>
          <body>Deleting a permit policy can immediately deny access that previously succeeded. Check the Test bench first.</body>
          <button variant="ghost" label="Cancel"
                  on=":cedar/delete-policy-cancel"/>
          <button variant="danger" label="Delete policy"
                  on=":cedar/delete-policy-confirm"/>
        </confirm-popover>

      </state-case>

      <!-- ═══════════ SCHEMA ═══════════ -->
      <state-case section=":schema">

        <row gap="12" align="center">
          <segmented-control bind=":cedar/schema-format"
                             on=":cedar/set-schema-format">
            <segment value=":cedar" label="Cedar schema"/>
            <segment value=":json"  label="JSON schema"/>
          </segmented-control>
          <spacer flex="1"/>
          <button variant="ghost" icon="check"
                  label="Validate all policies"
                  disabled-when="(:cedar/schema-validating? s)"
                  on=":cedar/validate-all-policies"/>
          <button variant="primary" icon="save"
                  label="Save schema"
                  disabled-when="(not (:cedar/schema-valid? s))"
                  on=":cedar/save-schema"/>
        </row>

        <code-editor bind=":cedar/schema-text"
                     on-change=":cedar/set-schema-text"
                     lang=":cedar/schema-format"
                     rows="18"
                     line-numbers="true"
                     placeholder="namespace Hyperjay { ... }"/>

        <alert visible-when=":cedar/schema-parse-error"
               tone="danger"
               title="Schema syntax error"
               body-bind=":cedar/schema-parse-error"/>

        <property-inspector>
          <prop label="Entity types" bind=":cedar/schema-entity-count"/>
          <prop label="Actions" bind=":cedar/schema-action-count"/>
          <prop label="Namespaces" bind=":cedar/schema-namespace-count"/>
          <prop label="Schema hash" bind=":cedar/schema-hash" font="mono"/>
        </property-inspector>

        <alert visible-when="(seq (:cedar/affected-policies s))"
               tone="warning"
               title="Schema change affects existing policies"
               body="These policies would become invalid under the edited schema. Revalidate them before saving.">
          <button variant="ghost" icon="check"
                  label="Validate affected policies"
                  on=":cedar/validate-all-policies"/>
        </alert>

        <table bind=":cedar/affected-policies"
               compact="true"
               empty-when="(empty? (:cedar/affected-policies s))">
          <column id="name" header="Policy" width="auto">
            <label bind=":row/name" weight="semibold"/>
          </column>
          <column id="error" header="Validation error" width="auto">
            <label bind=":row/error" tone="danger"/>
          </column>
          <column id="actions" width="100">
            <button variant="ghost" icon="pencil" label="Open"
                    on=":cedar/open-affected-policy"/>
          </column>
        </table>

        <confirm-popover bind=":cedar/schema-save-confirm?" danger="true">
          <title>Save schema with invalid policies?</title>
          <body bind=":cedar/schema-save-confirm-body"/>
          <button variant="ghost" label="Cancel"
                  on=":cedar/cancel-save-schema"/>
          <button variant="danger" label="Save schema anyway"
                  on=":cedar/confirm-save-schema"/>
        </confirm-popover>

      </state-case>

      <!-- ═══════════ TEST BENCH ═══════════ -->
      <state-case section=":test-bench">

        <card id="cedar-test-request">
          <title>Authorization request</title>
          <property-inspector>
            <prop label="Principal" bind=":cedar/test/principal"
                  editable="true" edit-kind="text"
                  placeholder="Hyperjay::Agent::&quot;tok_...&quot;"
                  on-change=":cedar/set-test-principal"/>
            <prop label="Action" bind=":cedar/test/action"
                  editable="true" edit-kind="select"
                  options=":cedar/schema-actions"
                  on-change=":cedar/set-test-action"/>
            <prop label="Resource" bind=":cedar/test/resource"
                  editable="true" edit-kind="text"
                  placeholder="Hyperjay::VM::&quot;vm-1&quot;"
                  on-change=":cedar/set-test-resource"/>
          </property-inspector>

          <section title="Context (JSON)">
            <code-editor bind=":cedar/test/context"
                         on-change=":cedar/set-test-context"
                         lang="json" rows="6"
                         placeholder="{&quot;mcpTool&quot;: &quot;run_sandbox&quot;}"/>
          </section>

          <section title="Entities (JSON, optional)">
            <code-editor bind=":cedar/test/entities"
                         on-change=":cedar/set-test-entities"
                         lang="json" rows="6"
                         placeholder="[ ... ]"/>
          </section>

          <row gap="8" align="center">
            <button variant="primary" icon="beaker"
                    label="Run authorization"
                    disabled-when="(not (:cedar/test/valid? s))"
                    on=":cedar/run-test"/>
            <button variant="ghost" icon="x"
                    label="Clear"
                    on=":cedar/clear-test"/>
          </row>
        </card>

        <card visible-when=":cedar/test/result" id="cedar-test-result">
          <title>Decision</title>
          <row gap="12" align="center">
            <status-tag bind=":cedar/test/result/decision"
                        tone=":cedar/test/result/tone"/>
            <label bind=":cedar/test/result/reason" tone="muted"/>
          </row>

          <alert visible-when="(= (:cedar/test/result/decision s) :deny)"
                 tone="info"
                 title="Default deny"
                 body="No permit policy matched, or a forbid policy overrode a permit."/>

          <section title="Determining policies">
            <table bind=":cedar/test/result/determining-policies"
                   compact="true">
              <column id="name" header="Policy" width="auto">
                <label bind=":row/name" weight="semibold"/>
              </column>
              <column id="effect" header="Effect" width="90">
                <badge bind=":row/effect-label" tone=":row/effect-tone"/>
              </column>
              <column id="status" header="Result" width="120">
                <status-tag bind=":row/status"/>
              </column>
              <column id="actions" width="80">
                <icon-button icon="pencil" tooltip="Open policy"
                             on=":cedar/open-test-policy"/>
              </column>
            </table>
          </section>

          <accordion label="Raw response" collapsed="true">
            <json-viewer bind=":cedar/test/result/raw"
                         lang="json" copy-button="true"/>
          </accordion>
        </card>

        <empty-state visible-when="(not (:cedar/test/result s))"
                     icon="beaker"
                     title="Test a request"
                     description="The test bench uses the same policy store and authorizer as runtime MCP and metadata API calls."/>

      </state-case>

      <!-- ═══════════ STORE SETTINGS ═══════════ -->
      <state-case section=":settings">

        <property-inspector>
          <prop label="Policy store ID" bind=":cedar/store-id" font="mono"/>
          <prop label="Validation mode"
                bind=":cedar/validation-mode"
                editable="true" edit-kind="segmented"
                options="[:strict :off]"
                on-change=":cedar/set-validation-mode"/>
          <prop label="Default decision" bind=":cedar/default-decision"
                renderer="badge"/>
          <prop label="Schema version" bind=":cedar/schema-version"/>
          <prop label="Last policy change" bind=":cedar/last-policy-change"/>
        </property-inspector>

        <alert tone="warning"
               visible-when="(= (:cedar/validation-mode s) :off)"
               title="Validation is off"
               body="Policy saves are not validated against the schema. Typos and type errors can silently result in deny at runtime."/>

        <confirm-popover bind=":cedar/disable-validation-confirm?" danger="true">
          <title>Turn off policy validation?</title>
          <body>Invalid policies will be saved without schema checks. Type "confirm" to continue.</body>
          <text-field bind=":cedar/confirm-text"
                      placeholder="confirm"
                      on-change=":cedar/set-confirm-text"/>
          <button variant="ghost" label="Cancel"
                  on=":cedar/cancel-disable-validation"/>
          <button variant="danger" label="Turn off validation"
                  disabled-when="(not= (:cedar/confirm-text s) &quot;confirm&quot;)"
                  on=":cedar/confirm-disable-validation"/>
        </confirm-popover>

      </state-case>

    </region>
  </layout>

  <bindings>
    <state :cedar/store-id                    string default="default"/>
    <state :cedar/store-name                  string default="hyperjay"/>
    <state :cedar/section                     keyword default=":policies"/>
    <state :cedar/validation-mode             keyword default=":strict"/>
    <state :cedar/schema-present?             boolean default="false"/>
    <state :cedar/schema-text                 string default=""/>
    <state :cedar/schema-format               keyword default=":cedar"/>
    <state :cedar/schema-valid?               boolean default="false"/>
    <state :cedar/schema-validating?          boolean default="false"/>
    <state :cedar/affected-policies           vector-of policy-error default="[]"/>
    <state :cedar/policies                    vector-of cedar-policy default="[]"/>
    <state :cedar/policy-filter               keyword default=":all"/>
    <state :cedar/policy-search               string default=""/>
    <state :cedar/selected-policy-id          string or nil default="nil"/>
    <state :cedar/editor-open?                boolean default="false"/>
    <state :cedar/editor/mode                 keyword default=":create"/>
    <state :cedar/editor/tab                  keyword default=":form"/>
    <state :cedar/editor/draft                map default="{...}"/>
    <state :cedar/test/result                 map or nil default="nil"/>

    <derived :cedar/validation-mode-label
      -> (case validation-mode :strict "Strict validation" :off "Validation off")/>
    <derived :cedar/default-decision -> :deny/>
    <derived :cedar/filtered-policies
      -> (->> policies (filter effect-matches) (filter text-matches))/>
    <derived :cedar/test/valid?
      -> (and principal action resource (json/valid? context) (json/valid? entities))/>
    <derived :cedar/test/result/tone
      -> (if (= decision :allow) :success :danger)/>

    <event :cedar/set-section          -> (db/assoc :cedar/section k)/>
    <event :cedar/open-create-policy   -> (editor/open :create)/>
    <event :cedar/open-edit-policy     -> (editor/open :edit id)/>
    <event :cedar/duplicate-policy     -> (editor/open-duplicate id)/>
    <event :cedar/delete-policy-confirm -> (policy-store/delete! id)/>
    <event :cedar/save-policy          -> (policy-store/upsert! draft)/>
    <event :cedar/save-schema          -> (schema/save! text format)/>
    <event :cedar/validate-all-policies -> (schema/revalidate-all!)/>
    <event :cedar/run-test             -> (authorizer/test! request)/>
    <event :cedar/set-validation-mode  -> (policy-store/set-validation-mode! mode)/>
  </bindings>

  <gates>
    <gate test="cedar-policy-screen-empty-state"
          evidence="policies=[] → EmptyState contains 'Cedar defaults to deny'"/>
    <gate test="cedar-policy-table-renders-effect-and-validation"
          evidence="each row contains Badge effect and StatusTag validation"/>
    <gate test="cedar-schema-missing-warning-visible"
          evidence="schema-present?=false → Alert 'No schema loaded' visible"/>
    <gate test="cedar-validation-mode-strict-by-default"
          evidence="initial :cedar/validation-mode = :strict"/>
    <gate test="cedar-validation-off-requires-confirm"
          evidence="confirm button disabled until confirm-text='confirm'"/>
    <gate test="cedar-test-bench-default-deny"
          evidence="no matching policy → decision :deny and reason 'default deny'"/>
    <gate test="cedar-test-bench-forbid-overrides-permit"
          evidence="permit and forbid both match → decision :deny, determining includes forbid"/>
  </gates>
</wireframe>
```

---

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

## 6) Critical interaction rules

### Form ↔ Code

- **Code is canonical.** The Form tab is a generator over the parsed policy.
- If the Code tab has a syntax error, **disable the Form tab** and show the error. Do not try to partially parse.
- Switching from Form to Code is always safe: regenerate the canonical policy text.
- Switching from Code to Form is allowed only when the parser can round-trip the policy without losing comments or annotations. If comments/annotations would be dropped, warn before switching.

### Validation

- Run **parse validation** on every editor change, debounced.
- Run **schema validation** on explicit `Validate` or before save.
- Show **errors** in red and **warnings** in amber. Cedar validation distinguishes errors (attribute undefined, wrong operand type) from warnings (comparison always false).
- In strict mode, errors block save; warnings require acknowledgement.
- In off mode, allow save but show the persistent store-level warning.

### Schema changes

- A schema change can invalidate existing policies. Do not silently save it.
- On `Save schema`, run `Validate all policies`. If any become invalid, show the affected-policies table and require explicit confirmation or fix them first.
- In strict mode, prefer blocking save until invalid policies are fixed. In off mode, allow with a danger confirmation.

### Test bench

- Must call the **same authorizer** used by MCP and metadata API, not a separate simulation.
- Show the final decision and the determining policies. For a deny, distinguish:
  - no matching permit (default deny)
  - explicit forbid matched
  - matching policy had a runtime error
- Include a link from each determining policy to its editor.

### Editing restrictions

- On edit, lock **effect**, **principal**, and **resource** and explain why.
- `Duplicate` creates a new policy with the same content but a new ID/name, allowing all fields to be edited.
- `Delete` must warn that removing a permit can immediately deny access.

### Policy store empty state

- “No policies” must say **Cedar defaults to deny**. A blank table with no explanation will make operators think the store is broken.

---

## 7) Enforcement integration — do not make this screen decorative

The policy screen only matters if every runtime call goes through Cedar.

- **MCP tool calls** — map each tool to an action, derive the principal from the bearer token, derive the resource from the target VM/sandbox, and pass MCP/tool context.
- **Metadata API** — `GET /v1/vms`, `POST /v1/agent/claim`, sandbox creation, and result reads should all check Cedar.
- **Agent claims** — `claim_vms` should filter candidate VMs by a `vm.read` or `agent.claim` permit before returning targets.
- **Denied requests** — return a structured error with `decision: deny`, `determining_policies`, and no sensitive resource data.
- **Audit** — record principal, action, resource, decision, and policy IDs for every denied and allowed request. The policy UI and audit log should cross-link.

A useful acceptance test is not “the editor saves a policy” but “a Faraday MCP call to `run_sandbox` is denied by a forbid policy and allowed when the forbid is deleted”.

---

## 8) Tests and harness tasks

Add these to `harness.db`:

**Policy store + validation**

```
cedar-policy-store-initializes-strict
cedar-policy-store-validation-off-requires-confirm
cedar-policy-create-rejects-invalid-in-strict-mode
cedar-policy-delete-removes-policy
cedar-policy-list-filters-effect-and-validation
cedar-policy-edit-action-and-conditions-allowed
cedar-policy-edit-effect-principal-resource-locked
cedar-policy-duplicate-creates-new-id
```

**Schema**

```
cedar-schema-parse-cedar-and-json
cedar-schema-save-revalidates-all-policies
cedar-schema-change-lists-affected-policies
cedar-schema-invalid-policy-blocks-save-in-strict-mode
```

**Editor**

```
cedar-editor-form-generates-cedar
cedar-editor-code-parses-and-validates
cedar-editor-save-disabled-on-schema-error
cedar-editor-warnings-require-acknowledgement
cedar-editor-switch-to-form-disabled-on-syntax-error
cedar-editor-roundtrip-preserves-annotations
```

**Test bench**

```
cedar-test-bench-default-deny
cedar-test-bench-forbid-overrides-permit
cedar-test-bench-allow-determining-policy
cedar-test-bench-runtime-error-listed
cedar-test-bench-uses-runtime-authorizer
```

**Enforcement**

```
mcp-sandbox-exec-denied-by-cedar-forbid
mcp-sandbox-exec-allowed-by-cedar-permit
metadata-list-vms-filtered-by-cedar
agent-claim-respects-cedar-permit
cedar-decision-audit-log-recorded
```

Suggested task order:

1. `T-CEDAR-001` policy store model + schema + validation adapter.
2. `T-CEDAR-002` policy CRUD + immutable-field rules.
3. `T-CEDAR-003` policy manager screen + policy table.
4. `T-CEDAR-004` policy editor Form/Code + validation panel.
5. `T-CEDAR-005` schema editor + revalidate-all flow.
6. `T-CEDAR-006` test bench using runtime authorizer.
7. `T-CEDAR-007` wire Cedar into MCP tool dispatch and metadata API.
8. `T-CEDAR-008` audit + deny responses with determining policies.

---

## 9) CUI mapping notes

Use the CUI components already in the wireframes; the new symbols to audit are:

| Tag | CUI symbol | Fallback |
|---|---|---|
| `code-editor` | `cui_code_editor` | `cui_textarea` / mono `cui_input` + line-number gutter |
| `code-block` | `cui_code_block` | `cui_scroll` + mono `cui_text` |
| `json-viewer` | `cui_json_viewer` | `cui_code_block` with JSON |
| `table` | `cui_table` | `cui_scroll` + row helper, like Orbit’s issue list |
| `segmented-control` | `cui_segmented_control` | `cui_toggle_group` |
| `radio-cards` | `cui_radio_cards` | `cui_toggle_group` |
| `empty-state` | `cui_empty_state` | `cui_column` + `cui_icon` + `cui_text` + `cui_button` |
| `confirm-popover` | `cui_confirm_popover` | `cui_dialog` or `cui_sheet` |
| `status-tag` | `cui_status_tag` | `cui_badge` with tone mapping |

Keep the rule from the earlier plan: **no screen ships until every tag has either a confirmed CUI symbol or a recorded compose recipe**, and no task closes without evidence in `harness.db`.
