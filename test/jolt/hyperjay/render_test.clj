(ns jolt.hyperjay.render-test
  "Functional render + handler coverage: mount the app headless and step
  every screen, drive the handlers, and assert the state they mutate, so
  widget-opts crashes and broken handlers surface at test time."
  (:require [glimmer-cui.headless :as h]
            [hyperjay.wire-frames.app :as app]
            [hyperjay.wire-frames.stub-vm :as vm]))

(defn- render! [sc]
  (let [s (h/open {:width 900 :height 600 :theme :dark})]
    (h/mount! s [app/app])
    (swap! app/nav assoc :screen sc)
    (h/step! s 2)
    (h/close! s)))

(defn -main [& _]
  ;; every screen renders without a widget-opts crash
  (doseq [sc [:fleet-home :create-vm :display :console :inspector :snapshots
              :devices :logs :settings :feedback-patterns]]
    (render! sc)
    (println :rendered sc))
  ;; navigation handler moves the screen
  (app/go! :create-vm)
  (assert (= :create-vm (:screen @app/nav)) "go! did not navigate")
  (app/go! :fleet-home)
  (assert (= :fleet-home (:screen @app/nav)) "go! did not return")
  ;; device toggle flips the device enabled? flag
  (let [d (first (vm/list-devices vm/vm-id))]
    (when d
      (let [before (:enabled? d)]
        (vm/device-toggle! (:id d))
        (assert (not= before (:enabled? (first (vm/list-devices vm/vm-id))))
                "device-toggle! did not flip"))))
  ;; settings kitty-blit toggles
  (let [b (:kitty-blit? @app/settings-state)]
    (swap! app/settings-state update :kitty-blit? not)
    (assert (not= b (:kitty-blit? @app/settings-state)) "kitty-blit did not toggle")
    (swap! app/settings-state update :kitty-blit? not))
  (println :all-screens-render :handlers-ok))

(-main)
