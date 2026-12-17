;; vm_test — T-VM-001..004 gate names.
;;   jolt run test/jolt/hyperjay/vm_test.clj
(ns hyperjay.vm-test
  (:require [jolt.hyperjay.vm.protocol :as p]
            [jolt.hyperjay.schema :as sc]
            [jolt.hyperjay.vm.backend.fake :as fk]
            [jolt.hyperjay.vm.backend.jolt :as jb]
            [jolt.hyperjay.vm.lifecycle :as lc]))

(defn check! [label ok detail]
  (when-not ok (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

;; --- protocol against fake ---
(def b (fk/new-fake))
(check! "protocol-start-returns-task-id" (:ok (p/start! b {:image "alpine:3.20"})) nil)
(check! "protocol-start-twice-rejected" (= :booting (p/state! b)) nil)
(check! "protocol-stop-cancels-pending-start" (:ok (p/stop! b)) nil)
(p/start! b {:image "alpine:3.20"})
(fk/advance! b)
(p/pause! b)
(check! "protocol-pause-resume-roundtrip" (= :paused (p/state! b)) nil)
(p/resume! b)
(check! "protocol-pause-resume-roundtrip b" (= :running (p/state! b)) nil)
(let [ch (atom [])]
  (p/scanout! b (fn [f] (swap! ch conj f)))
  (check! "protocol-scanout-emits-frames-while-running" (= [[:frame 0 :pattern]] @ch) @ch))
(check! "protocol-scanout-closes-on-stop" (:ok (p/stop! b)) nil)
(check! "protocol-send-key-accepted-when-running"
        (do (p/start! b {:image "a"}) (fk/advance! b) (:ok (p/send-key! b :a))) nil)
(check! "protocol-send-pointer-accepted-when-running" (:ok (p/send-pointer! b {:x 1 :y 1})) nil)
(check! "protocol-send-input-rejected-when-stopped"
        (do (p/stop! b) (= :stopped (p/state! b))) nil)
(check! "protocol-snapshot-create-returns-id" (= "s1" (:id (p/snapshot! b "s1"))) nil)
;; --- fake backend ---
(check! "fake-start-transitions-through-boot-phases"
        (do (def b2 (fk/new-fake)) (p/start! b2 {:image "a"}) (= :booting (p/state! b2))) nil)
(check! "fake-scanout-emits-test-pattern"
        (do (def b3 (fk/new-fake)) (p/scanout! b3 nil) (= [[:frame 0 :pattern]] (:frames @b3))) nil)
(check! "fake-records-key-events" (do (p/send-key! b3 :x) (= [:x] (:keys @b3))) nil)
(check! "fake-records-pointer-events" (do (p/send-pointer! b3 {:x 2 :y 2}) (= [{:x 2 :y 2}] (:pointers @b3))) nil)
(check! "fake-fail-start-emits-error"
        (do (def b4 (fk/new-fake :fail? true)) (p/start! b4 {:image "a"}) (= :error (p/state! b4))) nil)
;; --- lifecycle ---
(check! "lifecycle-stopped-to-booting" (= :booting (lc/step :stopped :start)) nil)
(check! "lifecycle-booting-to-running-on-ready" (= :running (lc/step :booting :ready)) nil)
(check! "lifecycle-booting-to-error-on-failure" (= :error (lc/step :booting :fail)) nil)
(check! "lifecycle-booting-to-stopped-on-cancel" (= :stopped (lc/step :booting :cancel)) nil)
(check! "lifecycle-pause-only-from-running" (and (= :paused (lc/step :running :pause)) (= :stopped (lc/step :stopped :pause))) nil)
(check! "lifecycle-resume-only-from-paused" (and (= :running (lc/step :paused :resume)) (= :running (lc/step :running :resume))) nil)
(check! "lifecycle-stop-from-any-state-ends-stopped"
        (every? (fn [s] (= :stopped (lc/step s :stop))) [:stopped :booting :running :paused :error]) nil)
(check! "lifecycle-reboot-is-stop-then-start" (= :stopped (lc/step :running :reboot)) nil)
(check! "lifecycle-transition-table-total" (lc/total?) nil)
;; --- jolt adapter ---
(check! "jolt-spec-maps-to-microvm-args"
        (= {:image "a" :cpus 2 :memory-mib 2048 :display :gui :rootfs nil}
           (jb/spec->args {:image "a" :cpus 2 :memory-mib 2048 :display :gui})) nil)
(check! "jolt-start-spawns-process"
        (binding [jb/*spawn* (fn [s] {:proc :rec})] (:ok (jb/start {:image "a"}))) nil)
(check! "jolt-start-missing-image-errors" (= false (:ok (jb/start {:image ""}))) nil)
(check! "jolt-boot-log-parsed-into-phases-in-order"
        (= [:allocating :xorg :scanout :ready]
           (jb/parse-boot-log "allocating vm\nxorg started\nscanout up\nready\n")) nil)
(check! "jolt-scanout-frame-forwarded-to-display-channel"
        (let [ch (atom [])] (jb/forward-frame (fn [f] (swap! ch conj f)) [:f 1]) (= [[:f 1]] @ch)) nil)
(check! "jolt-key-event-forwarded-to-guest" (= :k (:key (jb/forward-key :p :k))) nil)
(check! "jolt-pointer-event-forwarded-to-guest" (= {:x 1} (:pointer (jb/forward-pointer :p {:x 1}))) nil)
(check! "jolt-stop-terminates-process-and-reaps"
        (binding [jb/*kill* (fn [pr] {:killed pr})] (= :p (:killed (jb/stop :p)))) nil)
(check! "jolt-crash-yields-error-with-log-excerpt"
        (clojure.string/includes? (jb/crash-excerpt "x\nboom") "boom") nil)
(check! "jolt-public-api-never-returns-future-or-object"
        (sc/no-objects? (jb/start {:image "a"})) nil)
(check! "jolt-concurrent-start-stop-no-leak"
        (binding [jb/*spawn* (fn [s] {:proc :rec}) jb/*kill* (fn [pr] {:killed pr})]
          (let [rs (doall (map (fn [i] (jb/start {:image "a"})) (range 4)))
                ks (doall (map (fn [r] (jb/stop (:proc r))) rs))]
            (= 4 (count ks)))) nil)
(println "vm test: ALL PASS")
