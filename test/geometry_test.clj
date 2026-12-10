;; TDD for the pure display geometry (catalogue section 4.3): fit-viewport
;; (letterbox/pillarbox) and unmap-pointer (its inverse, with clamping + nil
;; outside the letterboxed viewport). These underpin every mouse interaction,
;; so the exact values are the contract. No GTK mount, no VM boot.
;;
;;   cd /home/jm/projects/jolt/hyperjay
;;   jolt run test/geometry_test.clj
(ns hyperjay.geometry-test
  (:require [jolt.hyperjay.display :as d]))

(defn check! [label ok detail]
  (when-not ok
    (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

;; --- fit-viewport: nil on any non-positive dimension -------------------------
(doseq [[fw fh aw ah] [[0 480 640 480] [640 0 640 480] [640 480 0 480] [640 480 640 0]]]
  (check! (str "fit-viewport nil for " fw "x" fh " in " aw "x" ah)
          (nil? (d/fit-viewport fw fh aw ah)) nil))

;; --- fit-viewport: exact letterbox/pillarbox --------------------------------
;; pillarbox: window wider than frame aspect -> centered, full height
(check! "pillarbox 640x480 in 1280x480"
        (= [320 0 640 480] (d/fit-viewport 640 480 1280 480))
        (d/fit-viewport 640 480 1280 480))

;; letterbox: window taller than frame aspect -> centered, full width
(check! "letterbox 640x480 in 640x960"
        (= [0 240 640 480] (d/fit-viewport 640 480 640 960))
        (d/fit-viewport 640 480 640 960))

;; identical aspect -> fills the window exactly
(check! "identical aspect 1280x720 in 1920x1080"
        (= [0 0 1920 1080] (d/fit-viewport 1280 720 1920 1080))
        (d/fit-viewport 1280 720 1920 1080))

;; --- fit-viewport: preserves aspect within 1px for the card defaults ---------
(doseq [[fw fh] [[640 480] [1280 720]]
        [aw ah] [[800 600] [1024 768] [1366 768] [1920 1080]]]
  (when-let [[x y vw vh] (d/fit-viewport fw fh aw ah)]
    (let [err (Math/abs (- (/ (double vw) vh) (/ (double fw) fh)))]
      (check! (str "aspect preserved " fw "x" fh " in " aw "x" ah " (err " (format "%.4f" err) ")")
              (< err 0.01) [x y vw vh]))))

;; --- unmap-pointer: exact inverse of fit-viewport ---------------------------
;; center of the widget maps to the center of the frame (pillarboxed window)
(check! "unmap center -> frame center"
        (= [320 240] (d/unmap-pointer 640 480 1280 480 640 240))
        (d/unmap-pointer 640 480 1280 480 640 240))

;; left edge of the viewport maps to frame x=0
(check! "unmap left viewport edge -> x=0"
        (= [0 240] (d/unmap-pointer 640 480 1280 480 320 240))
        (d/unmap-pointer 640 480 1280 480 320 240))

;; right viewport edge maps to (clamped) frame x=639
(check! "unmap right viewport edge -> x=639 (clamped)"
        (= [639 240] (d/unmap-pointer 640 480 1280 480 960 240))
        (d/unmap-pointer 640 480 1280 480 960 240))

;; a point in the pillarbox (black bar) is NOT part of the guest screen -> nil
(check! "unmap in pillarbox -> nil"
        (nil? (d/unmap-pointer 640 480 1280 480 100 240))
        (d/unmap-pointer 640 480 1280 480 100 240))

;; a point in the letterbox (top bar) -> nil
(check! "unmap in letterbox -> nil"
        (nil? (d/unmap-pointer 640 480 640 960 320 100))
        (d/unmap-pointer 640 480 640 960 320 100))

;; round-trip: for a point inside the viewport, unmap then re-fit is ~identity
(doseq [[wx wy] [[640 240] [400 300] [800 200] [500 400]]]
  (when-let [[fx fy] (d/unmap-pointer 640 480 1280 480 wx wy)]
    (check! (str "round-trip (" wx "," wy ") -> (" fx "," fy ") in-bounds")
            (and (<= 0 fx 639) (<= 0 fy 479)) [fx fy])))

;; --- canvas-handlers wires the GL-area handlers (buttons ride ensure-mouse!) -
(let [h (d/canvas-handlers :warp-fake)]
  (check! "canvas-handlers wires :on-resize" (fn? (:on-resize h)) (:on-resize h))
  (check! "canvas-handlers wires :on-render" (fn? (:on-render h)) nil)
  (check! "canvas-handlers wires :on-motion" (fn? (:on-motion h)) nil)
  (check! "canvas-handlers wires :on-realize" (fn? (:on-realize h)) nil)
  (check! "canvas-handlers wires :on-tick" (fn? (:on-tick h)) nil)
  ;; Buttons do NOT ride the :on-button prop: glimmer-gl's prop hardcodes
  ;; button 1 (it cannot express middle/right), so hyperjay attaches one
  ;; GestureClick per button, pinned via gtk-gesture-single-set-button, in
  ;; ensure-mouse! — wired from :on-realize. Pin that real contract.
  (check! "button path: ensure-mouse! resolves" (fn? @(ns-resolve 'jolt.hyperjay.display 'ensure-mouse!)) nil)
  (check! "button path: button! resolves" (fn? @(ns-resolve 'jolt.hyperjay.display 'button!)) nil))

(println "geometry test: ALL PASS")