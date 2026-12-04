;; jolt.hyperjay.surface — backend-neutral display/window facade. ui.clj and
;; wizard.clj call these instead of touching glimmer-gtk directly; a backend
;; (GTK or CUI) installs its impl via install!. Layer 2 of the GTK4->glimmer-cui
;; swap: the GTK-specific window lifecycle, modal windows, clipboard, a11y and
;; framebuffer all live behind this one seam.
(ns jolt.hyperjay.surface)

(defonce ^:private impl (atom nil))

(defn install! [m]
  "Install a backend impl: a map of kw -> fn. Keys: :window-open? :raise!
  :ensure-syncing! :close-all! :copy! :silence! :modal-open! :modal-close!
  :mount-fb! :close-fb! :send-input!."
  (reset! impl m))

(defn- call [k & args]
  (apply (get @impl k (fn [& _] nil)) args))

(defn window-open? [id] (call :window-open? id))
(defn raise! [id] (call :raise! id))
(defn ensure-syncing! [] (call :ensure-syncing!))
(defn close-all! [] (call :close-all!))
(defn copy! [s] (call :copy! s))
(defn silence! [] (call :silence!))
(defn modal-open! [opts] (call :modal-open! opts))
(defn modal-close! [h] (call :modal-close! h))
(defn mount-fb! [warp-id] (call :mount-fb! warp-id))
(defn close-fb! [warp-id] (call :close-fb! warp-id))
(defn send-input! [warp-id ev] (call :send-input! warp-id ev))
(defn framebuffer [warp-id entry] (call :framebuffer warp-id entry))