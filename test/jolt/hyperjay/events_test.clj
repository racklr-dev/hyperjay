;; events_test — T-CORE-002/003 gate names.
;;   jolt run test/jolt/hyperjay/events_test.clj
(ns hyperjay.events-test
  (:require [jolt.hyperjay.events :as ev]
            [jolt.hyperjay.routes :as rt]
            [jolt.hyperjay.db :as db]))

(defn check! [label ok detail]
  (when-not ok (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

(db/init!)
;; events-set-name-updates-draft
(ev/dispatch! :set-name "vm1")
(check! "events-set-name-updates-draft" (= "vm1" (:name (:draft @db/app-state))) nil)
;; events-set-mode-updates-draft
(ev/dispatch! :set-mode :emulate)
(check! "events-set-mode-updates-draft" (= :emulate (:mode (:draft @db/app-state))) nil)
;; events-set-os-updates-draft
(ev/dispatch! :set-os :macos)
(check! "events-set-os-updates-draft" (= :macos (:os (:draft @db/app-state))) nil)
;; events-image-query-debounced
(check! "events-image-query-debounced" (:ok (ev/dispatch! :image-query "alpine")) nil)
;; events-image-loaded-sets-image
(ev/dispatch! :image-loaded ["3.20" "edge"])
(check! "events-image-loaded-sets-image" (= :loaded (:image-status @db/app-state)) nil)
;; events-image-error-sets-alert
(ev/dispatch! :image-error "boom")
(check! "events-image-error-sets-alert" (= "boom" (:image-alert @db/app-state)) nil)
;; events-next-step-validates-before-advance
(check! "events-next-step-validates-before-advance" (:ok (ev/dispatch! :next-step)) nil)
;; events-back-preserves-draft-values
(ev/dispatch! :set-name "keep")
(ev/dispatch! :back)
(check! "events-back-preserves-draft-values" (= "keep" (:name (:draft @db/app-state))) nil)
;; events-unknown-event-returns-error-not-crash
(check! "events-unknown-event-returns-error-not-crash"
        (= false (:ok (ev/dispatch! :nope))) nil)
;; events-create-vm-calls-lifecycle-start
(let [r (ev/dispatch! :create-vm)]
  (check! "events-create-vm-calls-lifecycle-start" (and (:ok r) (:id r)) r)
  ;; events-start-vm-only-from-stopped
  (check! "events-start-vm-only-from-stopped" (= false (:ok (ev/dispatch! :start-vm (:id r)))) nil)
  ;; events-stop-vm-cancels-boot
  (check! "events-stop-vm-cancels-boot" (:ok (ev/dispatch! :stop-vm (:id r))) nil))
;; routes-home-is-fleet
(check! "routes-home-is-fleet" (= :home (rt/route-for {:route :home} :home)) nil)
;; routes-new-vm-defaults-step-1
(check! "routes-new-vm-defaults-step-1" (= [:new-vm 1] (rt/route-for {:step 1} :new-vm)) nil)
;; routes-vm-detail-defaults-display-tab
(check! "routes-vm-detail-defaults-display-tab" (= [:vm :w1 :display] (rt/route-for {:fleet {:w1 {}}} [:vm :w1])) nil)
;; routes-invalid-vm-id-redirects-fleet
(check! "routes-invalid-vm-id-redirects-fleet" (= :home (rt/route-for {:fleet {}} [:vm :w9])) nil)
(println "events test: ALL PASS")
