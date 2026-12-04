Feature: Fleet-wide operations (select then act)
  An operator acts on a subset of the warp — reboot, install a package, or edit
  harness policy — instead of one VM at a time.

  Scenario: reboot a selected set of warps
    Given running warps
    When I select some warps and reboot them
    Then the selected warps reboot
    And the unselected warps keep running

  Scenario: install a package across a set of warps
    Given running warps with a package manager
    When I select warps and install a package
    Then the package is installed in each selected warp

  Scenario: set harness policy
    Given the faraday settings are loaded
    When I edit an escalation or mount setting
    Then the setting is written to faraday settings

  Scenario: destructive actions need confirmation
    Given a running warp
    When I choose to cut it
    Then I am asked to confirm before it is cut
