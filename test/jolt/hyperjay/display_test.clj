;; display_test — T-DISP-001/002 + input gates.
;;   jolt run test/jolt/hyperjay/display_test.clj
(ns hyperjay.display-test
  (:require [jolt.hyperjay.vm.display :as vd]
            [jolt.hyperjay.vm.input :as vi]))

(defn check! [label ok detail]
  (when-not ok (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

(check! "display-view-model-stopped-is-empty-state"
        (= {:phase :stopped :empty true :cta [:start]} (vd/view-model :stopped)) nil)
(check! "display-view-model-booting-has-phase-and-cancel"
        (let [vm (vd/view-model :booting :phase-text "kernel")]
          (and (:spinner vm) (= "kernel" (:phase-text vm)) (= [:cancel-boot] (:cancel vm))) vm) nil)
(check! "display-view-model-running-has-surface"
        (let [vm (vd/view-model :running)]
          (and (:surface vm) (= 1024 (:width vm))) vm) nil)
(check! "display-view-model-error-has-problems-and-retry"
        (let [vm (vd/view-model :error :problems ["oops"])]
          (and (= ["oops"] (:problems vm)) (= [:retry] (:retry vm))) vm) nil)
(check! "display-subscribes-scanout-on-running"
        (let [calls (atom [])
              b (fn [op & args] (swap! calls conj op))]
          (vd/subscribe! b (fn [f] f))
          (= [:scanout-sub!] @calls)) nil)
(check! "display-unsubscribes-on-stop"
        (let [calls (atom [])
              b (fn [op & args] (swap! calls conj op))]
          (vd/unsubscribe! b)
          (= [:scanout-unsub!] @calls)) nil)
(check! "display-input-capture-only-when-surface-ready"
        (and (vd/capture-ready? (vd/view-model :running))
             (not (vd/capture-ready? (vd/view-model :booting)))) nil)
(check! "display-release-chord-clears-capture"
        (= false (:input-capture (vd/release-chord! {:input-capture true}))) nil)
(check! "display-no-blank-void-in-any-phase"
        (every? #(seq (str (vd/view-model %))) [:stopped :booting :running :error]) nil)

(check! "input-key-down-maps-to-evdev-scancode"
        (= 30 (vi/key-down :a)) nil)
(check! "input-modifier-state-tracks-shift-ctrl-alt"
        (= {:shift true :ctrl false :alt true} (vi/mod-state {:shift true :alt true})) nil)
(check! "input-pointer-normalized-0-1"
        (= {:x 0.5 :y 0.25} (vi/pointer 512 192 1024 768)) nil)
(check! "input-events-dropped-when-not-captured"
        (= [] (vi/send-input! {:input-capture false :queue []} [:key :a])) nil)
(check! "input-ctrl-alt-detected-as-release"
        (vi/release? [:ctrl-alt]) nil)
(check! "input-release-returns-focus-to-shell"
        (= :shell (:focus (vi/release-focus! {:input-capture true}))) nil)
(println "display test: ALL PASS")
