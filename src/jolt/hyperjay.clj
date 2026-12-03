;; hyperjay — the loom.
;;
;; Weave jacquard cards into a warp of jolt-microVMs and work the circuit box
;; from a GTK4 bench. jolt from top to bottom: glimmer-gtk draws, jolt-microvm
;; runs, libkrun hosts — native Clojure on Chez Scheme, no JVM.
;;
;; Reading guide — each file is small on purpose, because the heavy lifting is
;; borrowed from jolt libraries:
;;   cards.clj         what you can boot              (the card catalogue)
;;   vm.clj            how it boots and gets cut down (the loom)
;;   ui.clj            what you see                   (the bench)
;;   display.clj       the GL canvas, one per warp    (PPM -> texture -> quad)
;;   display-window.clj one top-level window per warp (lifecycle follows the warp)
;;   wizard.clj        guided creation from a registry tag list
;;   library.clj       saved-warp persistence
;;   gtkx.clj          small GTK4 extras              (selectable text + clipboard)
;;
;; Links:
;;   jolt-microvm (the boot engine)  https://github.com/racklr-dev/jolt-microvm
;;   glimmer / glimmer-gtk (the UI)  https://github.com/jolt-lang/glimmer
;;   jolt docs                       https://nodecode.ai/docs
(ns jolt.hyperjay
  (:require [glimmer.core :as ui]
            [glimmer-gtk.core]        ; installs the GTK4 backend
            [jolt.hyperjay.ui :as bench]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.surface :as surface]
            [jolt.hyperjay.surface-gtk :as surface-gtk]
            [jolt.host :as host]))

(defn -main [& _]
  ;; future/agent threads (wizard tag load, snapshots) are non-daemon by default,
  ;; so a spawned future would keep the process alive after the window closes;
  ;; make them daemon so shutdown!+return actually exits.
  (host/agent-threads-daemon!)
  (surface-gtk/install!)  ; GTK backend (also registers :selectable-label/:primary-button)
  (surface/silence!)      ; before GTK initialises
  (surface/ensure-syncing!)  ; display windows follow the warp map
  (try
    ;; ui/run blocks until the bench window closes under `jolt run`, then
    ;; returns; shutdown! then cuts every warp thread (live microVMs).
    ;; Under an nREPL dev session ui/run hops to the main thread and returns
    ;; immediately — close the bench there with (jolt.hyperjay.vm/shutdown!).
    (ui/run bench/bench
            :title "hyperjay — the loom"
            :width 1080
            :height 680)
    (finally
      (surface/close-all!)  ; no display window outlives the process
      (loom/shutdown!))))
