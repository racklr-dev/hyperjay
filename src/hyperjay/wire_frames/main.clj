(ns hyperjay.wire-frames.main
  "Native entry: run the wire-frame app through glimmer-cui's CUI backend."
  (:require [glimmer.core :as g]
            [glimmer-cui.core]
            [hyperjay.wire-frames.app :as app]))

(defn -main [& _]
  (g/run app/app :title "Hyperjay" :width 1280 :height 800))
