;; One-off diagnostic: boot the X11 card, then dump the guest's Xorg log,
;; /dev/dri contents and virtio/drm module state to find why the scanout is
;; all-black. Run: cd hyperjay && jolt run test/xorg_diag.clj
(require '[jolt.hyperjay.cards :as cards]
         '[jolt.hyperjay.vm :as loom]
         '[jolt.microvm :as vm]
         '[clojure.string :as str])

(defn dump! [v label cmd]
  (println (str "=== " label " ==="))
  (let [r (vm/exec! v cmd :root? true :timeout-ms 20000)]
    (println (:stdout r))
    (when-not (str/blank? (:stderr r)) (println "[stderr]" (:stderr r)))))

(let [id (loom/weave! :desktop-x11)]
  (loop [n 0]
    (let [s (get-in @loom/warp [id :state])]
      (if (and (< n 600) (not (#{:running :failed} s)))
        (do (Thread/sleep 500) (recur (inc n)))
        (do
          (println "state:" s)
          (when-let [v (get-in @loom/warp [id :vm])]
            (dump! v "Xorg.0.log" "cat /tmp/Xorg.0.log 2>&1 || true")
            (dump! v "xorg.log" "cat /tmp/xorg.log 2>&1 || true")
            (dump! v "/dev/dri" "ls -la /dev/dri/ 2>&1 || true")
            (dump! v "virtio/drm modules" "grep -iE 'virtio|drm|gpu' /proc/modules 2>/dev/null || true")
            (dump! v "X procs" "ps aux 2>/dev/null | grep -iE 'Xorg|openbox|xterm' | grep -v grep || true"))
          (loom/cut! id))))))