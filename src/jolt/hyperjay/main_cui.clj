;; jolt.hyperjay.main-cui — the glimmer-cui entry point for the bench. Same
;; bench as the GTK entry, different backend: install the CUI tag shim + surface,
;; then glimmer's run mounts it on CUI's window loop.
;;
;;   jolt run -m jolt.hyperjay.main-cui
(ns jolt.hyperjay.main-cui
  (:require [glimmer.core :as ui]
            [glimmer-cui.core]                  ; installs the CUI backend
            [jolt.hyperjay.ui :as bench]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.cui :as cui]
            [jolt.hyperjay.surface-cui :as scui]
            [jolt.host :as host]))

(defn -main [& _]
  (host/agent-threads-daemon!)
  (cui/install!)   ; register hyperjay's GTK tags on glimmer-cui
  (scui/install!)  ; CUI surface (embedded framebuffer texture)
  (try
    (ui/run bench/bench :title "hyperjay — the loom" :width 1080 :height 680)
    (finally
      (loom/shutdown!))))