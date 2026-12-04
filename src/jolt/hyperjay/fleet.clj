;; jolt.hyperjay.fleet — the fleet data layer (P0). Pure functions over the
;; loom's warp map that the fleet view renders and its BDD steps assert on.
;; UI-free: this is the durable, testable core; the table/metric rendering is a
;; separate layer on top.
(ns jolt.hyperjay.fleet
  (:require [clojure.string :as str]))

(def ^:private state-rank {:failed 0 :booting 1 :running 2})

(defn summary
  "Aggregate warp counts by state, e.g. {:running 42 :booting 3 :failed 5}."
  [warps]
  (frequencies (map :state (vals warps))))

(defn summary-str
  "The one-line aggregate: '42 running, 3 booting, 5 failed'."
  [warps]
  (let [s (summary warps)]
    (str (:running s 0) " running, " (:booting s 0) " booting, " (:failed s 0) " failed")))

(defn- row
  "One fleet row from a [warp-id entry] pair."
  [[id e]]
  {:id id
   :state (:state e)
   :name (:name e)
   :card (:card-id e)
   :ip (get-in e [:display :ip])
   :uptime (:uptime e)})  ; :uptime is added by the loom later (P-follow-up)

(defn rows
  "Ordered fleet rows: failed first (they need attention), then booting, then
  running."
  [warps]
  (vec (sort-by (comp state-rank :state) (map row warps))))

(defn filter-state
  "Only the rows in `state` (:running/:booting/:failed)."
  [rows state]
  (vec (filter #(= state (:state %)) rows)))
