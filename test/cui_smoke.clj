;; Headless smoke: prove glimmer-cui renders a bench-shaped tree with the
;; same glimmer hyperjay pins. Screenshots to target/cui-smoke.png.
;;
;;   jolt run test/cui_smoke.clj
(ns hyperjay.cui-smoke
  (:require [glimmer-cui.headless :as h]))

(defn bench-like
  "A minimal stand-in for the bench's sidebar+inspector shape, in CUI-native
  tags, to prove the backend runs before the shim exists."
  []
  [:column {:pad 12 :gap 8}
   [:heading {:text "hyperjay" :level 1}]
   [:heading {:text "Running" :level 3}]
   [:button {:label "\u25b8 desktop-x11 \u2014 running" :on-click (fn [])}]
   [:button {:label "  desktop-wayland \u2014 booting" :on-click (fn [])}]
   [:separator]
   [:label {:label "state:  running"}]
   [:label {:label "card:   desktop-x11"}]
   [:separator]
   [:row {:gap 8}
    [:button {:label "Attach console" :on-click (fn [])}]
    [:button {:label "Reboot" :on-click (fn [])}]
    [:button {:label "Cut" :on-click (fn [])}]]])

(defn -main [& _]
  (let [s (h/open {:width 640 :height 480})]
    (h/mount! s [bench-like])
    (h/step! s 6)
    (h/screenshot! s "target/cui-smoke.png")
    (h/close! s)
    (println "cui smoke: screenshot written")))

(-main)