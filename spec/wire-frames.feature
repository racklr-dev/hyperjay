Feature: Wire-frame CUI app (the parallel-VM surface)
  Every screen of the wire-frame app renders from its spec doc in
  spec/wire-frames/. Each scenario is triangulated: @covered-by names the
  screen fn (TDD), @covered-by-test the clojure.test var (BDD example),
  the law spec over the stub-VM data layer (formal).

  @covered-by hyperjay.wire-frames.app/app-shell
  @covered-by-test jolt.hyperjay.wire-frames-test/app-shell-title
  @covered-by-writ jolt.hyperjay.wire-frames-spec
  Scenario: app shell wraps a body in chrome
    When I render the app shell with body "shell-body"
    Then the rendered screen contains "shell-body"

  @covered-by hyperjay.wire-frames.app/fleet-home
  @covered-by-test jolt.hyperjay.wire-frames-test/fleet-home-rows
  @covered-by-writ jolt.hyperjay.wire-frames-spec
  Scenario: fleet table lists every stub vm
    Given the wire-frame app is on the fleet-home screen
    When I render the fleet-home screen
    Then the rendered screen contains "Fleet"
    And the rendered screen contains "alpine-dev"
    And the rendered screen contains "10.0.2.15"
    And the fleet table shows 3 vm rows

  @covered-by hyperjay.wire-frames.app/create-vm
  @covered-by-test jolt.hyperjay.wire-frames-test/create-vm-validation
  @covered-by-writ jolt.hyperjay.wire-frames-spec
  Scenario: create-vm wizard validates the name
    Given the wire-frame app is on the create-vm screen
    When I set the wizard name to ""
    And I render the create-vm screen
    Then the rendered screen contains "Create VM"
    And the rendered screen contains "Name is required"

  @covered-by hyperjay.wire-frames.app/vm-toolbar
  @covered-by-test jolt.hyperjay.wire-frames-test/toolbar-actions
  @covered-by-writ jolt.hyperjay.wire-frames-spec
  Scenario: vm toolbar offers every lifecycle action
    Given the wire-frame app is on the vm-toolbar screen
    When I render the vm-toolbar screen
    Then the rendered screen contains "Start"
    And the rendered screen contains "Stop"
    And the rendered screen contains "Delete"
    And the rendered screen contains "Restart"
    And the rendered screen contains "Duplicate"
    And the rendered screen contains "Rename"

  @covered-by hyperjay.wire-frames.app/display-tab
  @covered-by-test jolt.hyperjay.wire-frames-test/display-scanout
  @covered-by-writ jolt.hyperjay.wire-frames-spec
  Scenario: display tab shows the scanout placeholder
    Given the wire-frame app is on the display screen
    When I render the display screen
    Then the rendered screen contains "Display — alpine-dev"
    And the scanout surface is drawn

  @covered-by hyperjay.wire-frames.app/console-tab
  @covered-by-test jolt.hyperjay.wire-frames-test/console-stub
  @covered-by-writ jolt.hyperjay.wire-frames-spec
  Scenario: console tab shows the stub console
    Given the wire-frame app is on the console screen
    When I render the console screen
    Then the rendered screen contains "Console"
    And the rendered screen contains "[stub console]"

  @covered-by hyperjay.wire-frames.app/inspector-tab
  @covered-by-test jolt.hyperjay.wire-frames-test/inspector-edn
  @covered-by-writ jolt.hyperjay.wire-frames-spec
  Scenario: inspector tab shows overview and raw EDN
    Given the wire-frame app is on the inspector screen
    When I render the inspector screen
    Then the rendered screen contains "Inspector"
    And the rendered screen contains "os linux  arch x86_64"
    And the rendered screen contains "stub-vm-01"

  @covered-by hyperjay.wire-frames.app/snapshots-tab
  @covered-by-test jolt.hyperjay.wire-frames-test/snapshots-delete-confirm
  @covered-by-writ jolt.hyperjay.wire-frames-spec
  Scenario: snapshots tab lists snapshots behind a confirm
    Given the wire-frame app is on the snapshots screen
    When I render the snapshots screen
    Then the rendered screen contains "Snapshots"
    And the rendered screen contains "before-upgrade"
    And the rendered screen contains "Delete snapshot?"

  @covered-by hyperjay.wire-frames.app/devices-tab
  @covered-by-test jolt.hyperjay.wire-frames-test/devices-attached
  @covered-by-writ jolt.hyperjay.wire-frames-spec
  Scenario: devices tab lists attached virtio devices
    Given the wire-frame app is on the devices screen
    When I render the devices screen
    Then the rendered screen contains "Devices"
    And the rendered screen contains "virtio-nic"
    And the rendered screen contains "virtio-gpu"

  @covered-by hyperjay.wire-frames.app/logs-tab
  @covered-by-test jolt.hyperjay.wire-frames-test/logs-tail
  @covered-by-writ jolt.hyperjay.wire-frames-spec
  Scenario: logs tab tails the guest log newest first
    Given the wire-frame app is on the logs screen
    When I render the logs screen
    Then the rendered screen contains "Logs"
    And the rendered screen contains "modeset ok 1920x1080"
    And the rendered screen contains "Follow"

  @covered-by hyperjay.wire-frames.app/command-palette
  @covered-by-test jolt.hyperjay.wire-frames-test/palette-commands
  @covered-by-writ jolt.hyperjay.wire-frames-spec
  Scenario: command palette offers navigation and VM commands
    Given the wire-frame app is on the command-palette screen
    When I render the command-palette screen
    Then the rendered screen contains "Go: Fleet"
    And the rendered screen contains "Start VM"
    And the rendered screen contains "Toggle theme"

  @covered-by hyperjay.wire-frames.app/settings
  @covered-by-test jolt.hyperjay.wire-frames-test/settings-toggles
  @covered-by-writ jolt.hyperjay.wire-frames-spec
  Scenario: settings tab exposes theme, blit and refresh
    Given the wire-frame app is on the settings screen
    When I render the settings screen
    Then the rendered screen contains "Settings"
    And the rendered screen contains "kitty blit"
    And the rendered screen contains "Refresh (ms)"

  @covered-by hyperjay.wire-frames.app/feedback-patterns
  @covered-by-test jolt.hyperjay.wire-frames-test/feedback-patterns
  @covered-by-writ jolt.hyperjay.wire-frames-spec
  Scenario: feedback patterns show banners, toasts and problems
    Given the wire-frame app is on the feedback-patterns screen
    When I render the feedback-patterns screen
    Then the rendered screen contains "Feedback patterns"
    And the rendered screen contains "Disk nearly full"
    And the rendered screen contains "modeset failed"

  @covered-by hyperjay.wire-frames.app/go!
  @covered-by-test jolt.hyperjay.wire-frames-test/nav-roundtrip
  @covered-by-writ jolt.hyperjay.wire-frames-spec
  Scenario: navigation round-trips through the screen atom
    Given the wire-frame app is on the fleet-home screen
    When the app navigates to settings and back
    Then the app is on the fleet-home screen

  Scenario: interactive widgets carry accessible names
    @covered-by hyperjay.wire-frames.app/fleet-home
    @covered-by-test jolt.hyperjay.wire-frames-test/a11y-interactive-names
    Given the fleet and display screens
    Then every button, switch, icon-button, number and slider has a non-blank label
