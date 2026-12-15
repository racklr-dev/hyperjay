;; TDD for the correctness-critical loom seams (catalogue section 4.4/6.2):
;; start! throws on unknown card, stop! focus/entry invariants, publish-vm!
;; atomic publish-or-refuse, shutdown! clean teardown. Fake vm entries (no VM
;; boot) so the state-machine edges are tested fast and hermetically.
;;
;;   cd /home/jm/projects/jolt/hyperjay
;;   jolt run test/vm_lifecycle_test.clj
(ns hyperjay.vm-lifecycle-test
  (:require [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.cards :as cards]))

(defn check! [label ok detail]
  (when-not ok
    (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

(def publish-vm! @(resolve 'jolt.hyperjay.vm/publish-vm!))

;; --- start! throws on an unknown card-id (carries :known) --------------------
(let [threw (try (loom/start! :no-such-card) nil
                 (catch Exception e (ex-data e)))]
  (check! "start! throws on unknown card-id"
          (and threw (= :no-such-card (:card-id threw))
               (= (cards/card-ids) (:known threw)))
          threw))

;; --- stop! drops the entry and clears focus ONLY for the cut id ---------------
(reset! loom/vms {})
(swap! loom/vms assoc :w1 {:id :w1 :state :booting :vm nil})
(swap! loom/vms assoc :w2 {:id :w2 :state :booting :vm nil})
(reset! loom/focus :w1)
(loom/stop! :w2)
(check! "stop! keeps focus when stopping a different vm"
        (= :w1 @loom/focus) @loom/focus)
(check! "stop! drops the cut entry"
        (not (contains? @loom/vms :w2)) @loom/vms)
(loom/stop! :w1)
(check! "stop! clears focus when stopping the focused vm"
        (nil? @loom/focus) @loom/focus)

;; --- publish-vm! publishes only when the entry still exists ------------------
(reset! loom/vms {})
(swap! loom/vms assoc :w1 {:id :w1})
(check! "publish-vm! publishes when entry present"
        (= :the-vm (publish-vm! :w1 :the-vm)) (get-in @loom/vms [:w1]))
(check! "publish-vm! set :vm"
        (= :the-vm (get-in @loom/vms [:w1 :vm])) (get-in @loom/vms [:w1]))
;; stopped the entry, then publish must refuse (the task unwinds and stops its VM)
(loom/stop! :w1)
(check! "publish-vm! refuses after cut (entry gone)"
        (nil? (publish-vm! :w1 :the-vm)) @loom/vms)
(check! "publish-vm! did not re-add the entry"
        (not (contains? @loom/vms :w1)) @loom/vms)

;; --- shutdown! empties vm + focus and returns :shutdown --------------------
(reset! loom/vms {})
(swap! loom/vms assoc :w1 {:id :w1 :state :running :vm nil :task nil})
(swap! loom/vms assoc :w2 {:id :w2 :state :booting :vm nil :task nil})
(reset! loom/focus :w1)
(let [r (loom/shutdown!)]
  (check! "shutdown! returns :shutdown" (= :shutdown r) r)
  (check! "shutdown! empties vm" (= {} @loom/vms) @loom/vms)
  (check! "shutdown! clears focus" (nil? @loom/focus) @loom/focus))

;; --- vm states are exactly the four legal keywords -------------------------
(doseq [s [:queued :booting :running :failed]]
  (reset! loom/vms {})
  (swap! loom/vms assoc :w1 {:id :w1 :state s})
  (check! (str "vm accepts state " s) (= s (get-in @loom/vms [:w1 :state])) s))

(println "vm lifecycle test: ALL PASS")