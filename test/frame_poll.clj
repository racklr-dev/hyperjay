;; Poll the scanout PPM over time after boot to find when (if ever) the
;; desktop becomes non-black. Settles whether the all-black frame is a timing
;; race vs a real render bug.
(ns hyperjay.frame-poll
  (:require [jolt.hyperjay.cards :as cards]
            [jolt.hyperjay.vm :as loom]
            [jolt.framebuffer :as fb]
            [jolt.fs :as fs]))
(defn poll-state [id]
  (loop [n 0]
    (let [s (get-in @loom/warp [id :state])]
      (if (and (< n 600) (not (#{:running :failed} s)))
        (do (Thread/sleep 500) (recur (inc n)))
        (get @loom/warp id)))))
(defn non-black-count [rgba-bytes]
  (loop [i 0 n 0]
    (if (>= i (alength rgba-bytes))
      n
      (recur (+ i 4)
             (if (or (pos? (bit-and (aget rgba-bytes i) 0xFF))
                     (pos? (bit-and (aget rgba-bytes (+ i 1)) 0xFF))
                     (pos? (bit-and (aget rgba-bytes (+ i 2)) 0xFF)))
               (inc n) n)))))
(let [id (loom/weave! :desktop-x11)]
  (try
    (let [e (poll-state id)]
      (println (str "state: " (:state e)))
      (let [path (get-in @loom/warp [id :display :display-path])]
        (println "display-path: " path)
        (dotimes [i 30]
          (Thread/sleep 1000)
          (if (and path (fs/exists? path))
            (let [raw (fs/read-all-bytes path)
                  frame (fb/frame-file-bytes->frame raw)
                  nb (non-black-count (:bytes frame))]
              (println (format "t=%2ds non-black=%d size=%d" (+ i 1) nb (alength (:bytes frame)))))
            (println (format "t=%2ds PPM missing" (+ i 1)))))))
    (finally (try (loom/cut! id) (catch Exception _)))))
