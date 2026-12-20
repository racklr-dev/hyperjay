(ns hyperjay.wire-frames.shots
  "Headless pixel shots of every wire-frame screen, for pixel-perfect checks.
  Run: jolt run -m hyperjay.wire-frames.shots"
  (:require [glimmer-cui.headless :as h]
            [hyperjay.wire-frames.app :as app]))

(defn -main [& _]
  (doseq [s [:fleet-home :create-vm :display :console :inspector :snapshots
             :devices :logs :settings :feedback-patterns :vm-toolbar]]
    (let [sess (h/open {:width 1280 :height 800 :theme :dark})]
      (h/mount! sess [app/app])
      (app/go! s)
      (h/step! sess 3)
      (h/screenshot! sess (str "target/wf-" (name s) ".png"))
      (h/close! sess)
      (println "shot" s)))
  (let [sess (h/open {:width 1280 :height 800 :theme :dark})]
    (h/mount! sess [app/app])
    (swap! app/nav assoc :palette-open? true)
    (h/step! sess 3)
    (h/screenshot! sess "target/wf-command-palette.png")
    (h/close! sess)
    (println "shot :command-palette"))
  (println "done"))
