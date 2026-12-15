Feature: Fleet view (the home screen)
  An operator running 10-100 microVMs reads the whole vm at a glance and
  surfaces what needs attention without clicking.

  @covered-by jolt.hyperjay.fleet/summary-str
  @covered-by-test jolt.hyperjay.fleet-test/summary-counts
  @covered-by-writ jolt.hyperjay.fleet-spec
  Scenario: aggregate health summary
    Given 42 vms are running
    And 3 vms are booting
    And 5 vms have failed
    When the fleet view is shown
    Then the summary reads 42 running, 3 booting, 5 failed

  @covered-by jolt.hyperjay.fleet/rows
  @covered-by-test jolt.hyperjay.fleet-test/rows-preserve-count
  @covered-by-writ jolt.hyperjay.fleet-spec
  Scenario: every vm appears as one row
    Given 57 vms are started
    When the fleet view is shown
    Then the table has 57 rows

  @covered-by jolt.hyperjay.fleet/rows
  @covered-by-test jolt.hyperjay.fleet-test/rows-failed-first
  Scenario: failed vms surface first
    Given vms in states running, booting and failed
    When the fleet view is shown
    Then failed vms are ordered before running vms

  @covered-by jolt.hyperjay.fleet/filter-state
  @covered-by-test jolt.hyperjay.fleet-test/filter-only-state
  @covered-by-writ jolt.hyperjay.fleet-spec
  Scenario: filter by state
    Given vms in states running and failed
    When I filter the fleet by failed
    Then only failed vms are listed

  @covered-by jolt.hyperjay.fleet/row
  Scenario: a row shows state, name, card, ip and uptime
    Given a running vm
    When the fleet view is shown
    Then the row shows the state, name, card, ip and uptime

  @covered-by jolt.hyperjay.fleet-ui/fleet-view
  Scenario: the fleet view renders
    Given vms in states running, booting, failed
    When the fleet view is mounted headlessly
    Then the fleet view renders the summary and one row per vm

  @covered-by jolt.hyperjay.discover/tap-from-config
  @covered-by-test jolt.hyperjay.discover-test/tap-from-config
  @covered-by-writ jolt.hyperjay.discover-spec
  Scenario: a runner config yields its tap and ip
    Then parsing yields tap jolt73 and ip 10.44.73.92
