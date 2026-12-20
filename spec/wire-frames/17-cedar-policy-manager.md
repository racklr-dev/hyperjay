# cedar-policy-manager

> Split out of ADDITIONAL-FEATURES-CEDAR.md §4 — Cedar policy manager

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


## covered-by-writ (tbd)
- Edit        -> sets :editor-mode :edit + open
- validation  -> pure/set-validation-mode
TBD: prove set-validation-mode toggles between :strict/:off.
