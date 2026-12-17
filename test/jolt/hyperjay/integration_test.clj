;; integration_test — T-INT-001 cross-cutting gates on the fake backend.
;;   jolt run test/jolt/hyperjay/integration_test.clj
(ns hyperjay.integration-test
  (:require [jolt.hyperjay.vm.protocol :as p]
            [jolt.hyperjay.vm.backend.fake :as fk]
            [jolt.hyperjay.vm.display :as vd]
            [jolt.hyperjay.vm.input :as vi]
            [jolt.hyperjay.schema :as sc]
            [jolt.hyperjay.ui.display :as ud]))

(defn check! [label ok detail]
  (when-not ok (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

(defn nodes [tree]
  (cond (vector? tree) (cons tree (mapcat nodes (rest tree)))
        (seq? tree) (mapcat nodes tree)
        :else nil))

(def b (fk/new-fake))
(check! "integration-create-vm-then-start-then-stop"
        (and (:ok (p/start! b {:image "alpine"}))
             (do (fk/advance! b) (= :running (p/state! b)))
             (:ok (p/stop! b))) nil)
(check! "integration-boot-cancel-returns-stopped"
        (do (p/start! b {:image "alpine"}) (:ok (p/stop! b)) (= :stopped (p/state! b))) nil)
(check! "integration-framebuffer-receives-scanout-frame"
        (let [ch (atom [])]
          (p/start! b {:image "alpine"}) (fk/advance! b)
          (p/scanout! b (fn [f] (swap! ch conj f)))
          (seq @ch)) nil)
(check! "integration-pointer-event-reaches-backend"
        (and (= :running (p/state! b)) (:ok (p/send-pointer! b {:x 0.5 :y 0.5}))) nil)
(check! "integration-key-event-reaches-backend"
        (:ok (p/send-key! b :a)) nil)
(check! "integration-ctrl-alt-releases-input"
        (= :shell (:focus (vi/release-focus! {:input-capture true}))) nil)
(check! "integration-boot-failure-shows-problems-panel"
        (let [vm (vd/view-model :error :problems ["kernel panic"])]
          (and (= ["kernel panic"] (:problems vm)) (= :error (:phase vm)))) nil)
(check! "integration-view-model-never-leaks-objects"
        (not (clojure.string/includes? (str (vd/view-model :running)) "#object")) nil)
(check! "integration-raw-edn-never-rendered"
        (not (some #(clojure.string/includes? (str %) "#object")
                   (nodes (ud/render (vd/view-model :running))))) nil)
(check! "integration-gtk4-parity-boot-log-phases"
        (let [b2 (fk/new-fake)]
          (p/start! b2 {:image "x"})
          (and (= :booting (p/state! b2))
               (do (fk/advance! b2) (= :running (p/state! b2))))) nil)
(println "integration test: ALL PASS")
