;; Xvfb mount smoke for the whole bench after the M4.3 sidebar change: mounts
;; the real three-pane bench (sidebar/content/inspector, with the new
;; "+ New from registry…" modal button) and auto-quits. Exits non-zero if any
;; widget fails to mount or a signal fails to wire.
;;
;;   cd /home/jm/projects/jolt/hyperjay
;;   xvfb-run -a jolt run test/bench_mount.clj
(ns hyperjay.bench-mount
  (:require [glimmer.core :as ui]
            [glimmer-gtk.core]           ; installs the GTK4 backend
            [jolt.hyperjay.ui :as bench]
            [jolt.hyperjay.surface :as surface]))

(surface/silence!)   ; before GTK initialises
(ui/run bench/bench :title "bench mount smoke" :width 1080 :height 680 :auto-quit-ms 1500)
(println "bench mount: OK")