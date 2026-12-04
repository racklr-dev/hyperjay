;; Decisive #3: after LIBGL_ALWAYS_SOFTWARE=1, is the scanout non-black?
;; Run: cd hyperjay && /home/jm/.local/bin/jolt run test/guestfb_diag.clj
(require '[jolt.hyperjay.cards :as cards]
         '[jolt.hyperjay.vm :as loom]
         '[jolt.microvm :as vm]
         '[jolt.framebuffer :as fb]
         '[jolt.fs :as fs]
         '[clojure.string :as str])

(defn run! [v label cmd]
  (println (str "=== " label " ==="))
  (let [r (vm/exec! v cmd :root? true :timeout-ms 20000)]
    (println (:stdout r))
    (when-not (str/blank? (:stderr r)) (println "[stderr]" (:stderr r)))))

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
      (println (str "  HOST PPM: " nb "/" total " non-black (" (format "%.2f" (* 100.0 (/ nb (max 1 total)))) "%)"))
      nb)))

(let [id (loom/weave! :desktop-x11)]
  (loop [n 0]
    (let [s (get-in @loom/warp [id :state])]
      (if (and (< n 600) (not (#{:running :failed} s)))
        (do (Thread/sleep 500) (recur (inc n)))
        (do
          (println "state:" s)
          (when-let [v (get-in @loom/warp [id :vm])]
            (run! v "accel/glamor in log" "grep -iE 'glamor|accel|dri|swrast|llvmpipe|virtio_gpu|shadow' /tmp/Xorg.0.log 2>&1 | head -30")
            (let [path (get-in @loom/warp [id :display :display-path])]
              (dotimes [_ 3] (Thread/sleep 1500) (sample path))))
          (loom/cut! id))))))
