Feature: UTM UX port (home, vm management)
  The bench is a 1:1 UTM: nav, header, empty-state on first start, vm-card
  grid, detail page, snapshots, settings, server.

  @covered-by jolt.hyperjay.fleet-ui/fleet-view
  Scenario: first start is empty
    Given no vms are started
    When the home page is shown
    Then the home shows nav items Home Gallery Server Settings
    And the header reads Virtual Machines
    And the empty state reads No virtual machines yet

  @covered-by jolt.hyperjay.fleet-ui/fleet-view
  Scenario: a running vm renders as a card with actions
    Given 1 vm is running
    When the home page is shown
    Then the home shows a vm-card for the vm
    And the card offers Start and Stop

  @covered-by jolt.hyperjay.fleet-ui/fleet-view
  Scenario: create button starts a vm
    Given no vms are started
    When I press Create a New Virtual Machine
    Then a vm is started

  @covered-by jolt.hyperjay.pages/page-view
  Scenario: nav click switches page
    Given no vms are started
    When I click the Settings nav
    Then the Settings page is shown
