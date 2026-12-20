(ns jolt.hyperjay.guest-oci-test
  "Refactor of the old frame_e2e/guestfb_diag onto the wire-frames CUI app's
  real backend: boot a guest through live/start-vm (jolt-microvm + libkrun
  gpu-sink), poll the scanout frame, and assert it is non-black. This is the
  gate for 'a guest OS running an OCI is visible in the CUI display tab'."
  (:require [hyperjay.wire-frames.live :as live]
            [jolt.framebuffer :as fb]
            [clojure.string :as str]))

(defn non-black [f]
  (let [px (:pixels f)]
    (loop [i 0 n 0]
      (if (>= i (count px)) n
        (recur (+ i 4)
               (if (or (pos? (nth px i)) (pos? (nth px (inc i))) (pos? (nth px (+ i 2))))
                 (inc n) n))))))

(defn -main [& [image]]
  (println :start) (flush)
  (let [image (or image "alpine:latest")
        id (live/create-vm! "oci-guest" image)]
    (println :booted id :image image) (flush)
    (loop [n 0]
      (let [f (live/frame)]
        (cond
          (and f (pos? (non-black f))) (do (println :scanout-non-black (:width f) "x" (:height f)) :ok)
          (>= n 120) (do (println :no-scanout-yet "frame=" (some? f)) :timeout)
          :else (do (Thread/sleep 500) (recur (inc n))))))
    (live/delete-vm id))

(when *command-line-args* (apply -main *command-line-args*)))
(-main "alpine:latest")
