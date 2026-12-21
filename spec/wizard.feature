Feature: Create VM wizard — primary user flow
  The user must be able to create a VM without typing anything.
  Every field has a valid default so Next is always enabled.

  Scenario: Wizard opens with a valid default name
    Given the wizard is reset and I am on the create-vm screen
    Then the wizard name is "vm-1"
    And the wizard step is 0
    And Next is enabled

  Scenario: Happy path — Next six times then Create
    Given the wizard is reset and I am on the create-vm screen
    When I click Next
    Then the wizard step is 1
    And Next is enabled
    When I click Next
    Then the wizard step is 2
    And Next is enabled
    When I click Next
    Then the wizard step is 3
    And Next is enabled
    When I click Next
    Then the wizard step is 4
    And Next is enabled
    When I click Next
    Then the wizard step is 5
    And Next is enabled
    When I click Next
    Then the wizard step is 6
    And Next is not rendered
    And Create is enabled

  Scenario: Create triggers the backend and routes to display
    Given the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 6
    And the fleet has 0 VMs
    When I click Create
    Then the fleet has 1 VM
    And the new VM state is "booting"
    And the current screen is "display"
    And the wizard is reset to step 0 with name "vm-1"

  Scenario: Blank name blocks Next
    Given the wizard is reset and I am on the create-vm screen
    When I set the wizard name to ""
    Then Next is disabled

  Scenario: Typing a name enables Next
    Given the wizard is reset and I am on the create-vm screen
    When I set the wizard name to "custom-vm"
    Then the wizard name is "custom-vm"
    And Next is enabled

  Scenario: Cancel resets the wizard and returns to Fleet
    Given the wizard is reset and I am on the create-vm screen
    When I set the wizard name to "custom-vm"
    When I click Cancel
    Then the current screen is "fleet-home"
    And the wizard name is "vm-1"
    And the wizard step is 0

  Scenario: Back is disabled on step 0, enabled after
    Given the wizard is reset and I am on the create-vm screen
    Then Back is disabled
    When I click Next
    Then Back is enabled

  Scenario: Profile key matches the card catalog
    Given the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 2
    Then the wizard profile is a known profile

  Scenario: Review shows structured props with units
    Given the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 6
    Then the review shows label "Memory" with value "2048 MiB"
    And the review shows label "vCPUs" with value "2 cores"
    And the review does not contain raw concatenated text

  Scenario: Image is validated as a real OCI reference
    Given the wizard is reset and I am on the create-vm screen
    Then the wizard image is not "nixpkgs"
    And the wizard image is not "windows-server"
