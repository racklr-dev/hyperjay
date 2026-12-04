;; Real-VM e2e for the frame path: the desktop's virtio-gpu scanout presents
;; frames, the libkrun display backend writes each one to a P6 PPM at
;; :display-path, and hyperjay reads it back with jolt.framebuffer/ppm->rgba.
;; Proves the WRITE+READ seam end-to-end (PPM written, decoded, correct size),
;; then asserts the content is NOT all-black.
;;
;; STATUS: the seam checks PASS; the non-black check currently FAILS — the
;; guest->host virtio-gpu scanout presents an all-zero buffer (the open
;; black-scanout bug, see HYPERJAY_REFACTOR.md open-work #2). This test is the
;; regression gate for that fix.
;;
;;   cd /home/jm/projects/jolt/hyperjay
;;   jolt run test/frame_e2e.clj
(ns hyperjay.frame-e2e
  (:require [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.cards :as cards]
            [jolt.framebuffer :as fb]
            [jolt.fs :as fs]
            [clojure.string :as str]))

(defn poll-state [id]
  (loop [n 0]
    (let [s (get-in @loom/warp [id :state])]
      (if (and (< n 600) (not (#{:running :failed} s)))
        (do (Thread/sleep 500) (recur (inc n)))
        (get @loom/warp id)))))

(defn check! [label ok detail]
  (println (str (if ok "PASS " "FAIL ") label (when detail (str "  " detail))))
  (flush)
  (when-not ok (throw (ex-info (str "check failed: " label) {}))))

(defn wait-file [path timeout-ms]
  (loop [n 0]
    (cond
      (and (fs/exists? path) (pos? (fs/size path))) path
      (>= (* n 250) timeout-ms) nil
      :else (do (Thread/sleep 250) (recur (inc n))))))

(defn non-black-count [rgba-bytes]
  ;; count pixels where any of R,G,B is non-zero; alpha is always 255
  (loop [i 0 n 0]
    (if (>= i (alength rgba-bytes))
      n
      (recur (+ i 4)
             (if (or (pos? (bit-and (aget rgba-bytes i) 0xFF))
                     (pos? (bit-and (aget rgba-bytes (+ i 1)) 0xFF))
                     (pos? (bit-and (aget rgba-bytes (+ i 2)) 0xFF)))
               (inc n) n)))))

(defn read-nonblack [path]
  ;; read+decode the PPM and count non-black pixels; nil while unreadable
  (try
    (let [frame (fb/frame-file-bytes->frame (fs/read-all-bytes path))]
      [(non-black-count (:bytes frame)) (* (:width frame) (:height frame))])
    (catch Exception _ nil)))

(defn wait-nonblack [path timeout-ms]
  ;; the modeset writes a black PPM before the desktop's first paint, so
  ;; poll until the scanout carries content rather than reading once
  (loop [n 0]
    (if-let [[nonblack total] (read-nonblack path)]
      (if (or (pos? nonblack) (>= (* n 250) timeout-ms))
        [nonblack total]
        (do (Thread/sleep 250) (recur (inc n))))
      (if (>= (* n 250) timeout-ms)
        [0 0]
        (do (Thread/sleep 250) (recur (inc n)))))))

(let [card (cards/make-card :desktop-x11)
      id (loom/weave-card! card)]
  (println (str "weaving " id " ..."))
  (try
    (let [e (poll-state id)]
      (check! "desktop-x11 boots to :running" (= :running (:state e))
              (str "state=" (:state e) " err=" (:error e))))

    (let [disp (get-in @loom/warp [id :display])]
      (check! "display carries a :display-path" (some? (:display-path disp))
              (pr-str disp))
      (check! "display declares 1280x720" (and (= 1280 (:width disp)) (= 720 (:height disp)))
              (str (:width disp) "x" (:height disp)))

      ;; the runner rewrites the PPM on every presented frame; give the desktop
      ;; a moment to present its first non-empty frame, then read it back
      (let [path (:display-path disp)
            _ (check! "PPM written" (some? (wait-file path 30000))
                      (str "path=" path))
            [nonblack total] (wait-nonblack path 30000)]
        (println (str "frame: " nonblack " / " total " non-black pixels ("
                      (format "%.2f" (* 100.0 (/ nonblack (max 1 total)))) "%)"))
        (check! "frame is NOT all black (real scanout)" (pos? nonblack)
                (str nonblack " non-black pixels"))

        ;; read again a moment later: a live desktop keeps presenting, so the
        ;; signature (mtime+size) should have moved at least once
        (let [sig1 [(fs/file-time->millis (fs/last-modified-time path)) (fs/size path)]]
          (Thread/sleep 3000)
          (let [sig2 [(fs/file-time->millis (fs/last-modified-time path)) (fs/size path)]]
            (println (str "frame signature: " sig1 " -> " sig2))
            (check! "frame keeps updating (live scanout)" (not= sig1 sig2)
                    (str sig1 " vs " sig2))))))

    (println "frame e2e: ALL PASS")
    (finally
      (try (loom/cut! id) (catch Exception _)))))
