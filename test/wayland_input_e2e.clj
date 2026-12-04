;; Real-VM e2e for the Wayland input fix (udevd + no WLR_LIBINPUT_NO_DEVICES):
;; boots the :desktop-wayland card with keyboard+mouse attached and verifies
;; the guest enumerates both input devices and sway comes up.
;;
;;   cd /home/jm/projects/jolt/hyperjay
;;   jolt run test/wayland_input_e2e.clj
(ns hyperjay.wayland-input-e2e
  (:require [jolt.hyperjay.vm :as loom]
            [jolt.microvm :as vm]
            [clojure.string :as str]))

(defn poll-state [id]
  (loop [n 0]
    (let [s (get-in @loom/warp [id :state])]
      (if (and (< n 240) (not (#{:running :failed} s)))
        (do (Thread/sleep 500) (recur (inc n)))
        (get @loom/warp id)))))

(defn check! [label ok detail]
  (println (str (if ok "PASS " "FAIL ") label (when detail (str "  " detail))))
  (flush)
  (when-not ok (throw (ex-info (str "check failed: " label) {}))))

(defn exec [id cmd & {:keys [root?] :or {root? true}}]
  (vm/exec (get-in @loom/warp [id :vm]) cmd :root? root?))

(let [id (loom/weave! :desktop-wayland)]
  (println (str "weaving " id " (wayland) ..."))
  (try
    (let [e (poll-state id)]
      (check! "desktop-wayland boots to :running" (= :running (:state e))
              (str "state=" (:state e) " err=" (:error e))))

    (let [r (exec id "grep -c 'libkrun Virtual Keyboard' /proc/bus/input/devices")]
      (check! "guest sees the keyboard" (= "1" (str/trim (:stdout r))) nil))
    (let [r (exec id "grep -c 'libkrun Mouse' /proc/bus/input/devices")]
      (check! "guest sees the mouse" (= "1" (str/trim (:stdout r))) nil))
    (let [r (exec id "pidof sway")]
      (check! "sway is running" (seq (str/trim (:stdout r))) nil))
    (let [r (exec id "pidof udevd")]
      (check! "udevd is running" (seq (str/trim (:stdout r))) nil))
    (let [r (exec id "cat /tmp/sway.log 2>/dev/null | grep -ci 'libinput' || true")]
      (check! "sway log mentions libinput" (pos? (Integer/parseInt (str/trim (str/replace (:stdout r) #"[^0-9]" ""))))
              (str "out=" (pr-str (:stdout r)))))
    (println "wayland input e2e: ALL PASS")
    (finally
      (try (loom/cut! id) (catch Exception _)))))
