Feature: VM workspace (drill into one vm)
  Clicking a vm steps into a contextually-scoped workspace: the framebuffer,
  its health and the panels that show what is happening inside it.

  @covered-by jolt.hyperjay.workspace/workspace
  @stub P2 workspace
  Scenario: stepping into a vm scopes everything to it
    Given vms are running
    When I focus one vm
    Then the workspace shows only that vm's framebuffer and status

  @covered-by jolt.hyperjay.workspace/health-panel
  @stub P1 vm-health
  Scenario: health panel shows resources
    Given a focused vm
    When the health panel is shown
    Then it shows cpu, memory and disk for that vm

  @covered-by jolt.hyperjay.workspace/processes-panel
  @stub P1 vm-processes
  Scenario: processes panel lists guest processes
    Given a focused vm
    When the processes panel is shown
    Then it lists the guest processes

  @covered-by jolt.hyperjay.workspace/commands-panel
  @stub P1 vm-commands
  Scenario: commands panel shows shell history
    Given a focused vm
    When the commands panel is shown
    Then it shows the shell commands that have run

  @covered-by jolt.hyperjay.workspace/network-panel
  @stub P1 vm-network
  Scenario: network panel shows egress
    Given a focused vm
    When the network panel is shown
    Then it shows the network requests the guest has made
