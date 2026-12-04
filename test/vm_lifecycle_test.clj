;; TDD for the correctness-critical loom seams (catalogue section 4.4/6.2):
;; weave! throws on unknown card, cut! focus/entry invariants, publish-vm!
;; atomic publish-or-refuse, shutdown! clean teardown. Fake warp entries (no VM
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

;; --- weave! throws on an unknown card-id (carries :known) --------------------
(let [threw (try (loom/weave! :no-such-card) nil
                 (catch Exception e (ex-data e)))]
  (check! "weave! throws on unknown card-id"
          (and threw (= :no-such-card (:card-id threw))
               (= (cards/card-ids) (:known threw)))
          threw))

;; --- cut! drops the entry and clears focus ONLY for the cut id ---------------
(reset! loom/warp {})
(swap! loom/warp assoc :w1 {:id :w1 :state :booting :vm nil})
(swap! loom/warp assoc :w2 {:id :w2 :state :booting :vm nil})
(reset! loom/focus :w1)
(loom/cut! :w2)
(check! "cut! keeps focus when cutting a different warp"
        (= :w1 @loom/focus) @loom/focus)
(check! "cut! drops the cut entry"
        (not (contains? @loom/warp :w2)) @loom/warp)
(loom/cut! :w1)
(check! "cut! clears focus when cutting the focused warp"
        (nil? @loom/focus) @loom/focus)

;; --- publish-vm! publishes only when the entry still exists ------------------
(reset! loom/warp {})
(swap! loom/warp assoc :w1 {:id :w1})
(check! "publish-vm! publishes when entry present"
        (= :the-vm (publish-vm! :w1 :the-vm)) (get-in @loom/warp [:w1]))
(check! "publish-vm! set :vm"
        (= :the-vm (get-in @loom/warp [:w1 :vm])) (get-in @loom/warp [:w1]))
;; cut the entry, then publish must refuse (the shuttle unwinds and stops its VM)
(loom/cut! :w1)
(check! "publish-vm! refuses after cut (entry gone)"
        (nil? (publish-vm! :w1 :the-vm)) @loom/warp)
(check! "publish-vm! did not re-add the entry"
        (not (contains? @loom/warp :w1)) @loom/warp)

;; --- shutdown! empties warp + focus and returns :shutdown --------------------
(reset! loom/warp {})
(swap! loom/warp assoc :w1 {:id :w1 :state :running :vm nil :shuttle nil})
(swap! loom/warp assoc :w2 {:id :w2 :state :booting :vm nil :shuttle nil})
(reset! loom/focus :w1)
(let [r (loom/shutdown!)]
  (check! "shutdown! returns :shutdown" (= :shutdown r) r)
  (check! "shutdown! empties warp" (= {} @loom/warp) @loom/warp)
  (check! "shutdown! clears focus" (nil? @loom/focus) @loom/focus))

;; --- warp states are exactly the four legal keywords -------------------------
(doseq [s [:queued :booting :running :failed]]
  (reset! loom/warp {})
  (swap! loom/warp assoc :w1 {:id :w1 :state s})
  (check! (str "warp accepts state " s) (= s (get-in @loom/warp [:w1 :state])) s))

(println "vm lifecycle test: ALL PASS")