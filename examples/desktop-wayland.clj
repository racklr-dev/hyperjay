;; Weave the Wayland desktop card headlessly: boot the microVM and start the
;; desktop on the virtio-gpu scanout. Headless there is no window — run the
;; bench (`jolt run -m jolt.hyperjay`) to view the scanout. Press Enter to cut.
;;
;;   jolt run examples/desktop-wayland.clj
(require '[jolt.hyperjay.cards :as cards]
         '[jolt.hyperjay.vm :as loom])

(let [id (loom/weave! :desktop-wayland)]
  (while (not (#{:running :failed} (get-in @loom/warp [id :state])))
    (Thread/sleep 250))
  (let [e (get @loom/warp id)]
    (if (= :running (:state e))
      (do
        (println "Wayland desktop up on the virtio-gpu scanout (headless). Press Enter to cut the thread.")
        (read-line))
      (println "weave failed:" (:error e))))
  (loom/cut! id))
