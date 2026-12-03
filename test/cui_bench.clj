;; Headless: mount the REAL bench (jolt.hyperjay.ui/bench) on glimmer-cui via
;; the tag shim + surface facade — proves layer 2 end to end. Screenshot to
;; target/cui-bench.png.
;;
;;   jolt run test/cui_bench.clj
(ns hyperjay.cui-bench
  (:require [glimmer-cui.headless :as h]
            [jolt.hyperjay.cui :as cui]
            [jolt.hyperjay.surface-cui :as scui]
            [jolt.hyperjay.ui :as bench]))

(cui/install!)
(scui/install!)

(let [s (h/open {:width 1080 :height 680})]
  (h/mount! s [bench/bench])
  (h/step! s 10)
  (h/screenshot! s "target/cui-bench.png")
  (h/close! s)
  (println "cui bench: screenshot written"))