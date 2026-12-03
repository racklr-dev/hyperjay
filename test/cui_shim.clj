;; Headless: mount hyperjay's GTK tag vocabulary (via jolt.hyperjay.cui) on
;; glimmer-cui and screenshot it — proves layer 1 (the tag shim) end to end.
;;
;;   jolt run test/cui_shim.clj
(ns hyperjay.cui-shim
  (:require [glimmer-cui.headless :as h]
            [jolt.hyperjay.cui :as cui]))

(cui/install!)

(defn bench-like
  "A GTK-tagged tree mirroring the bench's sidebar + inspector shape."
  []
  [:vbox {:spacing 8 :margin 8}
   [:frame {:label "Running"}
    [:scrolled {}
     [:vbox {}
      [:button {:label "\u25b8 desktop-x11 \u2014 running" :on-click (fn [])}]
      [:button {:label "  desktop-wayland \u2014 booting" :on-click (fn [])}]
      [:label {:markup [:i "Nothing running yet."]}]]]]
   [:frame {:label "Inspector"}
    [:vbox {}
     [:label {:markup [:b "desktop-x11"]}]
     [:selectable-label {:label "state:  running"}]
     [:selectable-label {:label "card:   desktop-x11"}]
     [:entry {:placeholder "save name"}]
     [:separator]
     [:hbox {}
      [:button {:label "Attach console" :on-click (fn [])}]
      [:button {:label "Reboot" :on-click (fn [])}]
      [:button {:label "Cut" :on-click (fn [])}]]]]])

(let [s (h/open {:width 640 :height 480})]
  (h/mount! s [bench-like])
  (h/step! s 6)
  (h/screenshot! s "target/cui-shim.png")
  (h/close! s)
  (println "cui shim: screenshot written"))