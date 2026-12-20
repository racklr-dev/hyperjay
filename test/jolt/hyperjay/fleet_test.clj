;; fleet_test — T-UI-003/004 gates.
;;   jolt run test/jolt/hyperjay/fleet_test.clj
(ns jolt.hyperjay.fleet-test
  (:require [jolt.hyperjay.ui.fleet :as fl]
            [jolt.hyperjay.fleet :as fleet]
            [clojure.test :refer [deftest is]]))

(defn check! [label ok detail]
  (when-not ok (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

(defn nodes [tree]
  (cond (vector? tree) (cons tree (mapcat nodes (rest tree)))
        (seq? tree) (mapcat nodes tree)
        :else nil))

(check! "fleet-empty-state-when-no-vms"
        (= :empty-state (first (fl/render []))) nil)
(check! "fleet-new-vm-button-opens-wizard"
        (some #(= [:new-vm] (get (second %) :on-click)) (nodes (fl/render []))) nil)
(def vms [{:id 1 :name "weave" :state :running}])
(check! "fleet-row-shows-status-tag"
        (some #(= :status-tag (first %)) (nodes (fl/render vms))) nil)
(check! "fleet-row-context-menu-has-start-stop-clone-delete"
        (let [labels (keep #(when (= :button (first %)) (get (second %) :label)) (nodes (fl/render vms)))]
          (and (some #(= % "Start") labels) (some #(= % "Stop") labels)
               (some #(= % "Clone") labels) (some #(= % "Delete") labels)) labels) nil)
(check! "fleet-click-selects-and-routes-detail"
        (some #(= [:select 1] (get (second %) :on-click)) (nodes (fl/render vms))) nil)
(println "fleet test: ALL PASS")


(deftest summary-counts
  (let [ws (into {} (map (fn [i] [(keyword (str "v" i)) {:state :running}]) (range 42)))]
    (is (= 42 (get (fleet/summary ws) :running 0)))))

(deftest rows-preserve-count
  (let [ws (into {} (map (fn [i] [(keyword (str "v" i)) {:state :running}]) (range 57)))]
    (is (= 57 (count (fleet/rows ws))))))

(deftest rows-failed-first
  (let [rs (fleet/rows {:a {:state :running} :b {:state :failed}})
        fi (first (keep-indexed (fn [i r] (when (= :failed (:state r)) i)) rs))
        ri (first (keep-indexed (fn [i r] (when (= :running (:state r)) i)) rs))]
    (is (< fi ri))))

(deftest filter-only-state
  (is (every? #(= :failed (:state %))
              (fleet/filter-state [{:state :failed} {:state :running}] :failed))))
