;; hyperjay — the loom.
;;
;; Weave jacquard cards into a vm of jolt-microVMs and work the circuit box
;; from a glimmer-cui bench. jolt from top to bottom: glimmer-cui draws,
;; jolt-microvm runs, libkrun hosts — native Clojure on Chez Scheme, no JVM.
;;
;;   cards.clj   what you can boot   vm.clj  how it boots   ui.clj  what you see
;;   wizard.clj  guided creation     library.clj  saved-vm persistence
(ns jolt.hyperjay
  (:require [glimmer.core :as ui]
            [glimmer-cui.core]
            [jolt.hyperjay.ui :as bench]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.cui :as cui]
            [jolt.hyperjay.surface-cui :as scui]
            [jolt.host :as host]))

(defn -main [& _]
  (host/agent-threads-daemon!)
  (cui/install!)
  (scui/install!)
  (try
    (ui/run bench/bench :title "hyperjay — the loom" :width 1080 :height 680)
    (finally
      (loom/shutdown!))))
