;; One-off: does the present path carry rendered content? Boot desktop-x11,
;; sample the PPM non-black count a few times, then force a redraw and check
;; again. Run: cd hyperjay && jolt run test/present_diag.clj
(require '[jolt.hyperjay.cards :as cards]
         '[jolt.hyperjay.vm :as loom]
         '[jolt.microvm :as vm]
         '[jolt.framebuffer :as fb]
         '[jolt.fs :as fs])

(defn nonblack [rgba]
  (loop [i 0 n 0]
    (if (>= i (alength rgba))
      n
      (recur (+ i 4)
             (if (or (pos? (bit-and (aget rgba i) 0xFF))
                     (pos? (bit-and (aget rgba (+ i 1)) 0xFF))
                     (pos? (bit-and (aget rgba (+ i 2)) 0xFF)))
               (inc n) n)))))

(defn sample [path]
  (when (and (fs/exists? path) (pos? (fs/size path)))
    (let [f (fb/frame-file-bytes->frame (fs/read-all-bytes path))
          nb (nonblack (:bytes f))
          total (* (:width f) (:height f))]
      (println (str "  sample: " nb "/" total " non-black (" (format "%.2f" (* 100.0 (/ nb (max 1 total)))) "%)"))
      nb)))

(let [id (loom/weave! :desktop-x11)]
  (loop [n 0]
    (let [s (get-in @loom/warp [id :state])]
      (if (and (< n 600) (not (#{:running :failed} s)))
        (do (Thread/sleep 500) (recur (inc n)))
        (do
          (println "state:" s)
          (when-let [v (get-in @loom/warp [id :vm])]
            (let [path (get-in @loom/warp [id :display :display-path])]
              (println "path:" path)
              (dotimes [i 4]
                (Thread/sleep 1000)
                (sample path))
              (println "--- forcing redraw: xsetroot -solid red ---")
              (println (:stdout (vm/exec! v "DISPLAY=:0 xsetroot -solid red" :root? true :timeout-ms 15000)))
              (dotimes [i 3]
                (Thread/sleep 1000)
                (sample path))))
          (loom/cut! id))))))