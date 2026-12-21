;; hyperjay — the entry point. jolt run -m jolt.hyperjay starts the wire-frame
;; CUI app (hyperjay.wire-frames.app): one screen per spec/wire-frames/*.md over
;; the stubbed VM, rendered natively by glimmer-cui. The old bench/shell code
;; (main-cui, surface-cui, utm-cui, vm-window) is gone; the wire-frames app is
;; the surface.
(ns jolt.hyperjay
  (:require [hyperjay.wire-frames.main]))

(defn -main [& args]
  (apply hyperjay.wire-frames.main/-main args))
