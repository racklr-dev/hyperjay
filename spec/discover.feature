Feature: Discovery parsing
  The lease/tap parsers that feed the fleet's ip column.

  @covered-by jolt.hyperjay.discover/ip-from-lease-line
  @covered-by-test jolt.hyperjay.discover-test/ip-from-lease-line
  @covered-by-writ jolt.hyperjay.discover-spec
  Scenario: a lease line yields the lease ip
    Given a lease line "1796488105 02:00:00:00:00:49 10.44.73.92 * *"
    Then the lease ip is 10.44.73.92
