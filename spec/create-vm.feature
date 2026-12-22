Feature: Create VM wizard — primary flow and image picker
  The wizard must be completable with default values. The Image step must
  present a catalog, registry search, local cache and manual reference,
  with a preview showing digest, size and OS.

  # ─── flow ────────────────────────────────────────────────────────────
  Scenario: Defaults unlock the primary flow
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    Then the wizard name is "vm-1"
    And the wizard step is 0
    And Next is enabled

  Scenario: Next six times then Create
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    When I click Next
    Then the wizard step is 1
    When I click Next
    Then the wizard step is 2
    When I click Next
    Then the wizard step is 3
    When I click Next
    Then the wizard step is 4
    When I click Next
    Then the wizard step is 5
    When I click Next
    Then the wizard step is 6
    And Next is not rendered
    And Create is enabled

  Scenario: Create boots the VM and routes to display
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 6
    When I click Create
    Then the fleet has 1 VM
    And the new VM state is "booting"
    And the current screen is "display"
    And the wizard step is 0
    And the wizard name is "vm-1"

  Scenario: Back is disabled on step 0, enabled after
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    And Back is disabled
    When I click Next
    Then Back is enabled

  Scenario: Cancel resets and returns to Fleet
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    When I set the wizard name to "custom-vm"
    And I click Cancel
    Then the current screen is "fleet-home"
    And the wizard step is 0

  # ─── image step ──────────────────────────────────────────────────────
  Scenario: Image step never shows a bare tag
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 1
    Then the wizard image is "alpine:3.20"
    And the wizard image is not "2.7"
    And the step 1 picker uses source "catalog"

  Scenario: Catalog selection composes a full OCI reference
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 1
    When I pick catalog image "Debian"
    Then the wizard image is "debian:bookworm-slim"

  Scenario: Catalog tag selection replaces the tag
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 1
    When I pick catalog image "Alpine"
    And I pick catalog tag "latest"
    Then the wizard image is "alpine:latest"

  Scenario: Registry search returns composed refs
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 1
    When I set image source to "registry"
    And I search registry for "alpine"
    Then the search results are not empty
    And every search result contains ":"

  Scenario: Selecting a registry result sets the image
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 1
    When I set image source to "registry"
    And I search registry for "alpine"
    And I select registry result "alpine:3.20"
    Then the wizard image is "alpine:3.20"

  Scenario: Local cache reuse marks the image pulled
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 1
    When I set image source to "local"
    And I pick local image "alpine:3.20"
    Then the wizard image is "alpine:3.20"
    And the pull state is "pulled"

  Scenario: Manual reference validates and resolves
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 1
    When I set image source to "manual"
    And I set manual ref to "not a valid ref!!"
    Then Next is disabled
    When I set manual ref to "ghcr.io/owner/app:v1"
    And I resolve the manual manifest
    Then the image digest is set
    And Next is enabled

  Scenario: Mutable tag warning and pin digest
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 1
    Then the preview shows "Mutable tag"
    When I resolve the current image digest
    And I click Pin digest
    Then the wizard image contains "@sha256:"

  Scenario: Pull now transitions to pulled
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 1
    When I click Pull now
    Then the pull state is "pulled"

  Scenario: Next is disabled while pulling
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 1
    When the pull state is set to "pulling"
    Then Next is disabled

  Scenario: Review shows structured props with units
    Given the fleet is empty
    And the wizard is reset and I am on the create-vm screen
    And the wizard is advanced to step 6
    Then the review shows label "Memory" with value "2048 MiB"
    And the review shows label "vCPUs" with value "2 cores"
    And the review does not contain raw concatenated text
