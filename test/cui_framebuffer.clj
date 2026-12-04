;; Headless: the CUI framebuffer renders a frame — write a solid-color JFRA
;; frame, set up a fake running warp, mount the bench, screenshot. Proves the
;; cui_image_create/ex/destroy texture path end to end.
;;
;;   jolt run test/cui_framebuffer.clj
(ns hyperjay.cui-framebuffer
  (:require [glimmer-cui.headless :as h]
            [jolt.hyperjay.cui :as cui]
            [jolt.hyperjay.surface-cui :as scui]
            [jolt.hyperjay.ui :as bench]
            [jolt.hyperjay.vm :as loom]
            [jolt.framebuffer :as fb]))

(cui/install!)
(scui/install!)

(defn solid-frame [r g b]
  (let [w 64 h 64 n (* w h 4)
        sb (fn [v] (if (>= v 128) (- v 256) v))
        bytes (byte-array n)]
    (dotimes [i (* w h)]
      (let [o (* 4 i)]
        (aset bytes o (sb r)) (aset bytes (inc o) (sb g)) (aset bytes (+ o 2) (sb b)) (aset bytes (+ o 3) -1)))
    (fb/->frame-file-bytes {:width w :height h :fmt 1 :bytes bytes :damage nil})))

;; write a red 64x64 frame
(java.nio.file.Files/write
  (java.nio.file.Paths/get "/tmp/frame.raw" (into-array String []))
  (solid-frame 255 0 0)
  (into-array java.nio.file.OpenOption []))

;; fake running warp with a display path
(reset! loom/warp {:test {:state :running :name "test-warp"
                          :display {:display-path "/tmp/frame.raw" :width 64 :height 64}
                          :card-id :desktop-x11}})
(reset! loom/focus :test)

(let [s (h/open {:width 640 :height 480})]
  (h/mount! s [bench/bench])
  (h/step! s 10)
  (h/screenshot! s "target/cui-framebuffer.png")
  (h/close! s)
  (println "cui framebuffer: screenshot written"))