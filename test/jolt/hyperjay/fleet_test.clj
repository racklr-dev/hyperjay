;; fleet_test — pins fleet ordering + filtering (spec/fleet.feature).
(ns jolt.hyperjay.fleet-test
  (:require [jolt.hyperjay.fleet :as fleet]
            [clojure.test :refer [deftest is]]))

(deftest summary-counts
  (is (= {:running 1 :failed 1} (fleet/summary {:a {:state :running} :b {:state :failed}}))))

(deftest rows-preserve-count
  (let [vms {1 {:state :running} 2 {:state :failed} 3 {:state :booting}}]
    (is (= 3 (count (fleet/rows vms))))))

(deftest rows-failed-first
  (let [rs (fleet/rows {1 {:state :running} 2 {:state :failed} 3 {:state :booting}})]
    (is (= :failed (:state (first rs))))))

(deftest filter-only-state
  (let [rs (fleet/rows {1 {:state :running} 2 {:state :failed}})]
    (is (= [2] (map :id (fleet/filter-state rs :failed))))))
