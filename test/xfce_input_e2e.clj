;; Real-VM e2e for the operator's goal: drive input into a booted OCI image's
;; X server and SEE it on the scanout.
;;  1. the :xfce card boots to :running and XFCE4 comes up on the virtio-gpu
;;     scanout (X socket + xfce4 process) — no more ssh -X half-baked stub.
;;  2. on the :desktop-x11 card, typing through the virtio-keyboard leg changes
;;     the presented frame (byte-diff), proving host input reaches X and the
;;     scanout captures it.
;;
;;   cd /home/jm/projects/jolt/hyperjay
;;   jolt run test/xfce_input_e2e.clj
(ns hyperjay.xfce-input-e2e
  (:require [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.cards :as cards]
            [jolt.microvm :as vm]
            [clojure.string :as str]))

(defn poll-state [id]
  (loop [n 0]
    (let [s (get-in @loom/vms [id :state])]
      (if (and (< n 600) (not (#{:running :failed} s)))
        (do (Thread/sleep 500) (recur (inc n)))
        (get @loom/vms id)))))

(defn check! [label ok detail]
  (println (str (if ok "PASS " "FAIL ") label (when detail (str "  " detail))))
  (flush)
  (when-not ok (throw (ex-info (str "check failed: " label) {}))))

(defn exec [id cmd & {:keys [root?] :or {root? false}}]
  (vm/exec (get-in @loom/vms [id :vm]) cmd :root? root?))

(defn frame-bytes [id]
  (let [p (get-in @loom/vms [id :vm :display :path])]
    (java.nio.file.Files/readAllBytes (java.nio.file.Paths/get p (make-array String 0)))))

;; 1. the xfce card boots and XFCE4 is up on the scanout
(let [card (cards/make-card :xfce)
      id (loom/start-card! card)]
  (println (str "weaving xfce " id " ..."))
  (try
    (let [e (poll-state id)]
      (check! "xfce boots to :running" (= :running (:state e))
              (str "state=" (:state e) " err=" (:error e))))
    (let [r (exec id "[ -S /tmp/.X11-unix/X0 ] && echo up || echo down")]
      (check! "xfce X11 server socket up" (= "up" (str/trim (:stdout r)))
              (str "out=" (pr-str (:stdout r)))))
    (let [r (exec id "ps aux | grep -c '[s]tartxfce4\\|[x]fce4-session'")]
      (check! "xfce4 session running" (> (try (Integer/parseInt (str/trim (:stdout r))) (catch Exception _ 0)) 0)
              (str "out=" (pr-str (:stdout r)))))
    (finally (try (loom/stop! id) (catch Exception _)))))

;; 2. typing through the virtio-keyboard leg changes the presented frame
(let [card (cards/make-card :desktop-x11)
      id (loom/start-card! card)]
  (println (str "weaving x11 " id " ..."))
  (try
    (poll-state id)
    (Thread/sleep 2500) ; let the xterm paint
    (let [before (frame-bytes id)]
      ;; 'h','e','l','l','o' Linux key codes, press+release each
      (doseq [kd [35 18 38 38 24]]
        (vm/send-key! (get-in @loom/vms [id :vm]) kd true)
        (vm/send-key! (get-in @loom/vms [id :vm]) kd false)
        (Thread/sleep 120))
      (Thread/sleep 2500)
      (let [after (frame-bytes id)]
        (check! "typing changes the scanout frame" (not= (java.util.Arrays/hashCode before)
                                                         (java.util.Arrays/hashCode after))
                (str "before=" (alength before) " after=" (alength after)))))
    (finally (try (loom/stop! id) (catch Exception _)))))

(println "xfce input e2e: ALL PASS")
