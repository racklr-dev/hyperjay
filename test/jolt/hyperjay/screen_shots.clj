(ns jolt.hyperjay.screen-shots
  "Capture live screenshots of every view + handler transition into
  spec/wire-frames/screen-shots/live/, named <nn><.a>-<view>-<nnn>-<transition>.png.
  Turn on with HYPERJAY_SHOTS=1; off by default so the suite stays fast."
  (:require [glimmer-cui.headless :as h]
            [hyperjay.wire-frames.app :as app]
            [clojure.java.io :as io]))

(def dir "spec/wire-frames/screen-shots/live")

(defn shot! [nn view n transition]
  (let [s (h/open {:width 1000 :height 700 :theme :dark})]
    (h/mount! s [app/app])
    (swap! app/nav assoc :screen view)
    (h/step! s 2)
    (.mkdirs (io/file dir))
    (let [p (str dir "/" nn "-" (name view) "-" (format "%03d" n) "-" transition ".png")]
      (h/screenshot! s p)
      (h/close! s)
      (println :shot p))))

(defn -main [& _]
  (doseq [[nn view] [["01a" :fleet-home] ["01a" :create-vm] ["01a" :display]
                     ["01a" :console] ["01a" :settings] ["01a" :devices]]]
    (shot! nn view 1 "initial"))
  ;; handler transitions
  (shot! "01b" :display 1 "booting")
  (println :shots-done))

(when (= "1" (System/getenv "HYPERJAY_SHOTS")) (-main))
