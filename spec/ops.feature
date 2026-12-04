Feature: Fleet-wide operations (select then act)
  An operator acts on a subset of the warp — reboot, install a package, or edit
  harness policy — instead of one VM at a time.

  @covered-by jolt.hyperjay.ops/reboot-selected
  @stub P4 select-act
  Scenario: reboot a selected set of warps
    Given running warps
    When I select some warps and reboot them
    Then the selected warps reboot
    And the unselected warps keep running

  @covered-by jolt.hyperjay.ops/install-package
  @stub P4 select-act
  Scenario: install a package across a set of warps
    Given running warps with a package manager
    When I select warps and install a package
    Then the package is installed in each selected warp

  @covered-by jolt.hyperjay.ops/set-policy
  @stub P4 policy
  Scenario: set harness policy
    Given the faraday settings are loaded
    When I edit an escalation or mount setting
    Then the setting is written to faraday settings

  @covered-by jolt.hyperjay.ops/confirm-cut
  @stub P4 confirm
  Scenario: destructive actions need confirmation
    Given a running warp
    When I choose to cut it
    Then I am asked to confirm before it is cut
