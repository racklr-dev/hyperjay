;; Diagnostic: does the X11 desktop now consume the virtio-input devices?
(ns hyperjay.input-diag
  (:require [jolt.hyperjay.cards :as cards]
            [jolt.hyperjay.vm :as loom]
            [jolt.microvm :as vm]
            [clojure.string :as str]))

(defn dump! [v label cmd]
  (println (str "=== " label " ==="))
  (try
    (let [r (vm/exec! v (str cmd " 2>&1 || true") :root? true :timeout-ms 20000)]
      (println (or (str/trim (:stdout r)) "(empty)")))
    (catch Exception e
      (println "(failed:" (or (ex-message e) (str e)) ")"))))

(let [id (loom/weave! :desktop-x11)]
  (println "weaving :desktop-x11 ...")
  (loop [n 0]
    (let [s (get-in @loom/warp [id :state])]
      (if (and (< n 600) (not (#{:running :failed} s)))
        (do (Thread/sleep 500) (recur (inc n)))
        (do
          (println "state:" s)
          (when (= :running s)
            (let [v (get-in @loom/warp [id :vm])]
              (dump! v "pkgs" "apk info -e xf86-input-libinput libinput eudev")
              (dump! v "/sys mounted?" "mount | grep -E ' /sys | /dev ' ")
              (dump! v "udevd running?" "ps aux | grep -E 'udevd|udev' | grep -v grep")
              (dump! v "udev sees event0" "udevadm info --query=all --name=/dev/input/event0")
              (dump! v "Xorg log: adding devices" "grep -iE 'Adding input device|config/udev|libinput|evdev|no input' /tmp/Xorg.0.log")))
          (loom/cut! id))))))