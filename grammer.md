<!-- ============================================================ -->
<!-- Extended component families                                  -->
<!-- ============================================================ -->

<component_family> ::= "actions" | "inputs" | "pickers"
                     | "disclosure" | "data views" | "charts"
                     | "motion" | "ai interface" | "developer tools"
                     | "instruments" | "creative controls" | "canvas"
                     | "bars" | "voice" | "conversation" | "capture"
                     | <identifier>

<component_definition> ::= "component" ":" <indent>
                           <component_body>
                           <dedent>

<component_body> ::= <component_identity>
                     <component_family_property>?
                     <component_extends>?
                     <component_status>?
                     <component_description>?
                     <component_named_options>?
                     <component_property_block>?
                     <component_variant_block>?
                     <component_state_block>?
                     <component_event_block>?
                     <component_slot_block>?
                     <component_part_block>?
                     <component_keyboard_block>?
                     <component_a11y_block>?
                     <component_return_block>?
                     <component_example_block>?

<component_family_property> ::= "family" ":" <component_family>

<!-- ============================================================ -->
<!-- Named options (the ".option = value" style in the document)  -->
<!-- ============================================================ -->

<component_named_options> ::= "named options" ":" <indent>
                             <named_option_definition>+
                             <dedent>

<named_option_definition> ::= "-"? <named_option_name> ":" <named_option_type>
<named_option_name> ::= <identifier>
<named_option_type> ::= <property_type_value> | <identifier>

<component_state_block> ::= "states" ":" <indent> <state_def>+ <dedent>
<state_def> ::= "-"? <identifier> ( <text> )?
<text> ::= <quoted_string>

<component_variant_block> ::= "variants" ":" <indent> <variant>+ <dedent>
<variant> ::= <identifier> ":" <indent> <property_assignment>+ <dedent>
<property_assignment> ::= "-"? <property_name> ":" <property_value>

<!-- Example: icon, item_icons, variant, size, disabled,
     exclusive, icon_only, segmented, etc. -->

<component_keyboard_block> ::= "keyboard" ":" <indent>
                               <keyboard_binding>+
                               <dedent>

<keyboard_binding> ::= "-"? <key_combo> ":" <keyboard_action>
<keyboard_action> ::= <identifier>
                    | <quoted_string>

<!-- ============================================================ -->
<!-- Action-result semantics                                      -->
<!-- ============================================================ -->

<component_return_block> ::= "returns" ":" <indent>
                             <return_semantics>+
                             <dedent>

<return_semantics> ::= "-"? <identifier> ":" <return_value>
<return_value> ::= <number>
                 | <quoted_string>
                 | "true" | "false"
                 | <identifier>

<!-- Example: 0 = main action, 1+i = menu item i, -1 otherwise -->

<!-- ============================================================ -->
<!-- Example components from the document                         -->
<!-- ============================================================ -->

<!-- Split button: main action plus menu of related actions -->
<split_button_component> ::= "component" ":" <indent>
                             "name" ":" "split button"
                             "family" ":" "actions"
                             "description" ":" "A main action with a menu of related actions behind a chevron"
                             "named options" ":" <indent>
                               "-" "variant" ":" "string"
                               "-" "size" ":" "string"
                               "-" "icon" ":" "string"
                               "-" "item_icons" ":" "array"
                               "-" "disabled" ":" "boolean"
                             <dedent>
                             "keyboard" ":" <indent>
                               "-" "Tab" ":" "focus main part or chevron"
                               "-" "Enter" ":" "activate focused part"
                               "-" "Space" ":" "activate focused part"
                               "-" "ArrowUp" ":" "move highlight in open menu"
                               "-" "ArrowDown" ":" "move highlight in open menu"
                               "-" "Escape" ":" "close menu"
                             <dedent>
                             "returns" ":" <indent>
                               "-" "main" ":" 0
                               "-" "menu item" ":" "1 + i"
                               "-" "otherwise" ":" -1
                             <dedent>
                             <dedent>

<!-- Toggle group: joined toggle buttons, each on or off,
     or exactly one on at a time -->
<toggle_group_component> ::= "component" ":" <indent>
                             "name" ":" "toggle group"
                             "family" ":" "actions"
                             "description" ":" "A row of joined toggle buttons, each on or off, or exactly one on at a time"
                             "named options" ":" <indent>
                               "-" "exclusive" ":" "boolean"
                               "-" "icon_only" ":" "boolean"
                               "-" "icons" ":" "array"
                             <dedent>
                             "keyboard" ":" <indent>
                               "-" "Tab" ":" "move through toggles"
                               "-" "ArrowLeft" ":" "move focus one item"
                               "-" "ArrowRight" ":" "move focus one item"
                               "-" "Enter" ":" "flip focused toggle"
                               "-" "Space" ":" "flip focused toggle"
                             <dedent>
                             <dedent>

<!-- Confirm button: destructive action with second-click confirmation -->
<confirm_button_component> ::= "component" ":" <indent>
                               "name" ":" "confirm button"
                               "family" ":" "actions"
                               "description" ":" "A button for destructive actions that asks for a second click before it fires"
                               "named options" ":" <indent>
                                 "-" "icon" ":" "string"
                               <dedent>
                               <dedent>

<!-- ============================================================ -->
<!-- Full component list per family (non-exhaustive)              -->
<!-- ============================================================ -->

<extended_component_name> ::= <component_name>

<actions_components> ::= "split button" | "toggle group" | "confirm button"
                       | <extended_component_name>

<inputs_components> ::= <extended_component_name>
                      <!-- richer inputs described in the document -->

<pickers_components> ::= <extended_component_name>

<disclosure_components> ::= <extended_component_name>

<data_view_components> ::= "data grid" | "property inspector"
                         | <extended_component_name>

<chart_components> ::= "dot-matrix chart" | <extended_component_name>

<motion_components> ::= "shimmer text" | "typewriter" | "word reveal"
                      | "spotlight cards" | "loader" | "waveform"
                      | "now playing" | <extended_component_name>

<ai_interface_components> ::= <extended_component_name>

<developer_tool_components> ::= "command palette" | "node editor"
                              | <extended_component_name>

<instrument_components> ::= "dot-matrix chart" | <extended_component_name>

<creative_control_components> ::= <extended_component_name>

<canvas_components> ::= <extended_component_name>

<bar_components> ::= <extended_component_name>

<voice_components> ::= <extended_component_name>

<conversation_components> ::= "chat bubble" | "comment" | "presence"
                            | "rolling counter" | "ticker"
                            | "carousel" | "image compare"
                            | "card stack" | <extended_component_name>

<capture_components> ::= "dropzone" | "avatar upload"
                       | "signature pad" | <extended_component_name>

<!-- ============================================================ -->
<!-- Extend configuration with an optional component catalog      -->
<!-- ============================================================ -->

<configuration> ::= <config_block>+ <component_catalog>?

<component_catalog> ::= <catalog_keyword> ":"
                        <indent>
                        <catalog_property>*
                        <catalog_component_definition>+
                        <dedent>

<catalog_keyword> ::= "component catalog" | "catalog" | "component library"
                    | "ui catalog"

<catalog_property> ::= "-"? <catalog_id_property>
                     | "-"? <catalog_version_property>
                     | "-"? <catalog_description_property>
                     | "-"? <catalog_status_property>

<catalog_status_property> ::= <catalog_status_keyword> ":" <catalog_status_value>
<catalog_status_keyword> ::= "status" | "stability"
<catalog_status_value> ::= "stable" | "beta" | "experimental" | "deprecated"

<catalog_id_property> ::= <catalog_id_keyword> ":" <catalog_id_value>
<catalog_id_keyword> ::= "id" | "catalog id" | "identifier"
<catalog_id_value> ::= <identifier> | <quoted_string>

<catalog_version_property> ::= <catalog_version_keyword> ":" <version_number>
<catalog_version_keyword> ::= "version" | "catalog version"

<catalog_description_property> ::= <catalog_description_keyword> ":" <quoted_string>
<catalog_description_keyword> ::= "description" | "about"

<!-- ============================================================ -->
<!-- Catalog component definitions                                -->
<!-- ============================================================ -->

<catalog_component_definition> ::= <catalog_component_keyword> ":"
                                   <indent>
                                   <catalog_component_body>
                                   <dedent>

<catalog_component_keyword> ::= "component" | "widget" | "control"

<catalog_component_body> ::= <component_body>

<component_name_property> ::= <component_name_keyword> ":" <catalog_component_name>
<component_name_keyword> ::= "name" | "type" | "component name"

<catalog_component_name> ::= <identifier>

<component_extends_property> ::= <component_extends_keyword> ":" <catalog_component_name>
<component_extends_keyword> ::= "extends" | "inherits" | "based on"

<component_description_property> ::= <component_description_keyword> ":" <quoted_string>
<component_description_keyword> ::= "description" | "about"

<!-- Property schema -->

<component_property_schema> ::= <component_property_keyword> ":"
                                <indent>
                                <component_property_schema_body>
                                <dedent>

<component_property_keyword> ::= "property" | "prop" | "attribute"

<component_property_schema_body> ::= <component_property_name_property>
                                     <component_property_type_property>?
                                     <component_property_default_property>?
                                     <component_property_enum_property>?
                                     <component_property_required_property>?

<component_property_name_property> ::= <component_property_name_keyword> ":" <identifier>
<component_property_name_keyword> ::= "name"

<component_property_type_property> ::= <component_property_type_keyword> ":" <component_property_type_value>
<component_property_type_keyword> ::= "type"
<component_property_type_value> ::= "string" | "number" | "boolean" | "color" | "url"
                                  | "function" | "array" | "object" | "any"

<component_property_default_property> ::= <component_property_default_keyword> ":" <property_value>
<component_property_default_keyword> ::= "default" | "default value"

<component_property_enum_property> ::= <component_property_enum_keyword> ":" <component_property_enum_list>
<component_property_enum_keyword> ::= "enum" | "allowed values" | "options"

<component_property_enum_list> ::= <property_value> ("," <property_value>)*

<component_property_required_property> ::= <component_property_required_keyword> ":" <boolean>
<component_property_required_keyword> ::= "required" | "mandatory"

<property_value> ::= <quoted_string> | <number> | "true" | "false" | <identifier> | <array>
<array> ::= "[" <property_value> ("," <property_value>)* "]"
<length> ::= <number> ( "px" | "rem" | "%" )?

<!-- Modifiers -->

<component_modifier_list> ::= <component_modifier_keyword> ":"
                              <indent>
                              <catalog_component_name>+
                              <dedent>

<component_modifier_keyword> ::= "modifiers" | "supported modifiers" | "variants"

<!-- Events -->

<component_event_list> ::= <component_event_keyword> ":"
                           <indent>
                           <component_event_name>+
                           <dedent>

<component_event_keyword> ::= "events" | "emits" | "callbacks"
<component_event_name> ::= <identifier> ( "(" <event_param> ("," <event_param>)* ")" )?
<event_param> ::= <identifier> ":" <component_property_type_value>

<!-- Children / slots -->

<component_children_property> ::= <component_children_keyword> ":" <component_children_constraint>
<component_children_keyword> ::= "children" | "slots" | "accepts"

<component_children_constraint> ::= <boolean>
                                  | <catalog_component_name> ("," <catalog_component_name>)*
                                  | "*"

<!-- ============================================================ -->
<!-- Allow catalog components as page elements                    -->
<!-- ============================================================ -->

<element_type> ::= "button" | "btn" | "input" | "field" | "form" | "header" | "footer"
                 | "section" | "div" | "container" | "card" | "modal" | "drawer"
                 | "navigation" | "nav" | "menu" | "list" | "table" | "grid"
                 | "image" | "img" | "icon" | "text" | "heading" | "title"
                 | "paragraph" | "link" | "dropdown" | "select" | "checkbox"
                 | "radio" | "toggle" | "slider" | "tabs" | "accordion"
                 | "badge" | "alert" | "toast" | "tooltip" | "popover"
                 | "carousel" | "gallery" | "avatar" | "spinner" | "loader"
                 | "breadcrumbs" | "pagination" | "stepper" | "sidebar"
                 | "page-header" | "empty-state" | "form-actions" | "side-panel" | "note" | "toolbar"
                 | <catalog_element_type>
                 | <custom_element>

<catalog_element_type> ::= <catalog_component_name>

<!-- ============================================================ -->
<!-- Catalog property binding in page definitions                 -->
<!-- ============================================================ -->

<property_phrase> ::= <with_keyword> <property_descriptor>
                    | <property_descriptor>
                    | <connector>? <property_name> <connector>? <property_value>
                    | <catalog_property_binding>

<catalog_property_binding> ::= <property_name> ":" <property_value>
                             | <property_name> "(" <property_value> ")"

<!-- ============================================================ -->
<!-- Page-level productions (section 9 of ui.md)                   -->
<!-- ============================================================ -->

<config_block> ::= <config_keyword> ":" <indent> <config_entry>+ <dedent>
<config_keyword> ::= "tokens" | "spacing" | "radius" | "theme"
<config_entry> ::= "-"? <identifier> ":" <property_value>

<conditional_statement> ::= "if" <property_value> ":" <indent> <page_element>+ <dedent>
                            ( "else" ":" <indent> <page_element>+ <dedent> )?
<loop_statement> ::= "for each" <identifier> "in" <property_value> ":" <indent> <page_element>+ <dedent>
<action_binding> ::= "triggers" ":" <indent> <action>+ <dedent>
<action> ::= "-"? <identifier> <event_param_list>? "goes to" <page_ref>
<event_param_list> ::= "(" <event_param> ("," <event_param>)* ")"
<page_ref> ::= "/" <identifier> | <identifier>
<style_block> ::= "style" ":" <indent> <style_entry>+ <dedent>
<style_entry> ::= "-"? <identifier> ":" <property_value>
<block_properties> ::= "layout" ":" <indent> <layout_entry>+ <dedent>
<layout_entry> ::= "-"? <identifier> ":" <property_value>

<!-- ============================================================ -->
<!-- Component-body sub-blocks referenced by <component_body>      -->
<!-- ============================================================ -->

<component_identity> ::= "name" ":" <component_name>
<component_name> ::= <identifier> | <quoted_string>
<component_extends> ::= "extends" ":" <component_name>
<component_status> ::= "status" ":" <identifier>
<component_description> ::= "description" ":" <quoted_string>
<component_property_block> ::= "properties" ":" <indent> <component_property_schema>+ <dedent>
<component_event_block> ::= "events" ":" <indent> <component_event_name>+ <dedent>
<component_slot_block> ::= "slots" ":" <indent> <slot_spec>+ <dedent>
<slot_spec> ::= "-"? <identifier> ":" <quoted_string>
<component_part_block> ::= "parts" ":" <indent> <part_spec>+ <dedent>
<part_spec> ::= "-"? <identifier> ":" <quoted_string>
<component_a11y_block> ::= "a11y" ":" <indent> <a11y_spec>+ <dedent>
<a11y_spec> ::= "-"? <identifier> ":" <quoted_string>
<component_example_block> ::= "example" ":" <indent> <page_element>+ <dedent>

<!-- ============================================================ -->
<!-- Leaf / helper nonterminals referenced elsewhere                -->
<!-- ============================================================ -->

<key_combo> ::= <quoted_string> | <identifier>
<connector> ::= "to" | "as" | <identifier>
<custom_element> ::= <identifier>
<with_keyword> ::= "with" | "with:"
<property_descriptor> ::= <identifier>
<property_type_value> ::= <component_property_type_value>
