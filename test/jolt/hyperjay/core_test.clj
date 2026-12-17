;; core_test — T-CORE-001 gate: schema + db atoms, exact inventory names.
;;   cd /home/jm/projects/jolt/hyperjay && jolt run test/jolt/hyperjay/core_test.clj
(ns hyperjay.core-test
  (:require [jolt.hyperjay.schema :as sc]
            [jolt.hyperjay.db :as db]))

(defn check! [label ok detail]
  (when-not ok (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

;; schema-state-has-no-java-objects
(check! "schema-state-has-no-java-objects"
        (and (sc/no-objects? {:a 1 :b "x"})
             (not (sc/no-objects? {:f (future 1)}))
             (not (sc/no-objects? {:a (atom 1)}))
             (not (sc/no-objects? {:a (fn [] 1)})))
        nil)
;; schema-new-vm-draft-valid-shape
(check! "schema-new-vm-draft-valid-shape"
        (and (sc/valid-draft? db/default-draft)
             (not (sc/valid-draft? (assoc db/default-draft :mode :both)))
             (not (sc/valid-draft? (assoc db/default-draft :cpus "2"))))
        nil)
;; schema-vm-view-model-valid-shape
(check! "schema-vm-view-model-valid-shape"
        (sc/valid-view-model? {:id "w1" :name "w1" :state :running :phases []})
        nil)
;; schema-rejects-raw-edn-in-view-model
(check! "schema-rejects-raw-edn-in-view-model"
        (not (sc/reject-raw-edn? {:id "w1" :name "w1" :state :running :phases [] :raw-edn "{:a 1}"}))
        nil)
;; db-init-empty-fleet-and-draft
(db/init!)
(check! "db-init-empty-fleet-and-draft"
        (and (empty? (:fleet @db/app-state)) (= db/default-draft (:draft @db/app-state)))
        @db/app-state)
;; db-select-vm-sets-selected-id
(db/select-vm! :w1)
(check! "db-select-vm-sets-selected-id" (= :w1 (:selected @db/app-state)) @db/app-state)
;; db-new-vm-step-bounds-1-to-5
(db/init!)
(doseq [i (range 8)] (db/next-step!))
(check! "db-new-vm-step-bounds-1-to-5" (= 5 (:step @db/app-state)) @db/app-state)
(doseq [i (range 8)] (db/back-step!))
(check! "db-new-vm-step-bounds-1-to-5 low" (= 1 (:step @db/app-state)) @db/app-state)
;; db-state-snapshot-deep-clean-no-futures
(swap! db/app-state assoc :fleet {:w1 {:state :running :f (future 1)}})
(check! "db-state-snapshot-deep-clean-no-futures"
        (sc/no-objects? (db/snapshot))
        (db/snapshot))
;; db-assoc-draft-merges-partial
(db/init!)
(db/assoc-draft! {:name "vm1"})
(check! "db-assoc-draft-merges-partial" (= "vm1" (:name (:draft @db/app-state))) (:draft @db/app-state))
(println "core test: ALL PASS")
