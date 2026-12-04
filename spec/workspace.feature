Feature: VM workspace (drill into one warp)
  Clicking a warp steps into a contextually-scoped workspace: the framebuffer,
  its health and the panels that show what is happening inside it.

  Scenario: stepping into a warp scopes everything to it
    Given warps are running
    When I focus one warp
    Then the workspace shows only that warp's framebuffer and status

  Scenario: health panel shows resources
    Given a focused warp
    When the health panel is shown
    Then it shows cpu, memory and disk for that warp

  Scenario: processes panel lists guest processes
    Given a focused warp
    When the processes panel is shown
    Then it lists the guest processes

  Scenario: commands panel shows shell history
    Given a focused warp
    When the commands panel is shown
    Then it shows the shell commands that have run

  Scenario: network panel shows egress
    Given a focused warp
    When the network panel is shown
    Then it shows the network requests the guest has made
