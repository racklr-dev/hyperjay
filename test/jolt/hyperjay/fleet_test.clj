;; jolt.hyperjay.fleet-test — clojure.test examples for the fleet data layer.
;; These are the vars @covered-by-test points at: concrete cases, where the writ
;; spec names the laws that hold for every warp map.
(ns jolt.hyperjay.fleet-test
  (:require [clojure.test :refer [deftest is]]
            [jolt.hyperjay.fleet :as fleet]))

(defn- warps [& states]
  (into {} (map-indexed (fn [i s] [(keyword (str "w" i)) {:state s}]) states)))

(deftest summary-counts
  (is (= {:running 2 :failed 1} (fleet/summary (warps :running :running :failed)))))

(deftest rows-preserve-count
  (is (= 3 (count (fleet/rows (warps :running :booting :failed))))))

(deftest rows-failed-first
  (is (= :failed (:state (first (fleet/rows (warps :running :failed :booting)))))))

(deftest filter-only-state
  (let [r (fleet/rows (warps :running :failed))]
    (is (every? #(= :failed (:state %)) (fleet/filter-state r :failed)))))
