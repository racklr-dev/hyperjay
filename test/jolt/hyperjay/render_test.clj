(ns jolt.hyperjay.render-test
  "Functional render coverage: mount the app headless and step each screen,
  so widget-opts crashes surface at test time, not on the operator's desk."
  (:require [glimmer-cui.headless :as h]
            [hyperjay.wire-frames.app :as app]))

(defn- render! [sc]
  (let [s (h/open {:width 900 :height 600 :theme :dark})]
    (h/mount! s [app/app])
    (swap! app/nav assoc :screen sc)
    (h/step! s 2)
    (h/close! s)))

(defn -main [& _]
  (doseq [sc [:fleet-home :create-vm :display :console :inspector :snapshots
              :devices :logs :settings :feedback-patterns]]
    (render! sc)
    (println :rendered sc))
  (println :all-screens-render))
