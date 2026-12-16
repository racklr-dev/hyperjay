;; Xvfb mount proof for the wizard modal: open the wizard as a REAL modal
;; GtkWindow in a running GTK app, transient for the application's active window
;; (the main window here), then close it, asserting the handle state around both.
;; Also proves surface/modal-open! resolves the presented window — the mechanism
;; open-modal! uses instead of a value-bearing :on-click signal, which would
;; collide with :on-click in glimmer-gtk's signal-value table (keyed by GTK signal
;; NAME) and pass every plain :on-click handler an unwanted argument.
;;
;;   cd /home/jm/projects/jolt/hyperjay
;;   xvfb-run -a jolt run test/modal_mount.clj
;;
;; Exits non-zero on failure. Mirrors glimmer-gtk's reactivity_smoke idiom:
;; drive the loop with g_timeout_add callbacks fired from the :activate handler.
(ns hyperjay.modal-mount
  (:require [glimmer.core :as ui]
            [glimmer-gtk.core]          ; installs the GTK4 backend
            [glimmer-gtk.widget :as w]
            [glimmer-gtk.ffi :as g]
            [jolt.ffi :as ffi]
            [jolt.hyperjay.wizard :as wizard]
            [jolt.hyperjay.surface :as surface]))

(ffi/defcfn gtk-window-get-transient-for "gtk_window_get_transient_for" [:pointer] :pointer)

(def result (atom :pending))

(defn- quitter [app-obj]
  (w/retain-callable!
    (ffi/foreign-callable
      (fn [_]
        (g/g-application-quit app-obj) 0)
      [:pointer] :int :collect-safe)))

(defn -main [& _]
  (try
    (let [app-obj (g/gtk-application-new "hyperjay.modal-mount" g/APPLICATION-DEFAULT-FLAGS)
          activate (fn [_ _]
                     (let [win (g/gtk-application-window-new app-obj)]
                       (g/gtk-window-set-title win "modal mount")
                       (g/gtk-window-set-default-size win 640 480)
                       (ui/mount win :window [:box])  ; a trivial main window
                       (g/gtk-window-present win)
                       ;; Drive the modal dance once the loop is running: open
                       ;; transient for the active window, then close it.
                       (g/g-timeout-add 300
                                        (w/retain-callable!
                                          (ffi/foreign-callable
                                            (fn [_]
                                              (let [m (wizard/open-modal!)]
                                                (reset! result
                                                        {:opened (boolean (and (map? m)
                                                                              (some? (:window m))
                                                                              (some? (:root m))
                                                                              (not= win (:window m))))
                                                         :handle-set (map? @wizard/wizard-modal)
                                                         :transient-for-win (= win (gtk-window-get-transient-for (:window m)))})
                                                (wizard/close-modal!)
                                                (reset! result
                                                        (assoc @result :closed
                                                               (nil? @wizard/wizard-modal)))
                                                (reset! result (assoc @result :pass
                                                                       (and (:opened @result)
                                                                            (:handle-set @result)
                                                                            (:closed @result)
                                                                            (:transient-for-win @result)))))
                                              0)
                                            [:pointer] :int :collect-safe))
                                        ffi/null)
                       (g/g-timeout-add 1200 (quitter app-obj) ffi/null)))
          activate-cb (w/retain-callable!
                        (ffi/foreign-callable activate [:pointer :pointer] :void :collect-safe))]
      (g/g-signal-connect-data app-obj "activate" activate-cb ffi/null ffi/null g/CONNECT-DEFAULT)
      (g/g-application-run app-obj 0 ffi/null)
      (prn :modal-mount :result @result)
      (when (not (:pass @result))
        (let [exit (resolve 'jolt.host/exit)] (when exit (exit 1)))))
    (catch :default e
      (prn :modal-mount-error e)
      (let [exit (resolve 'jolt.host/exit)] (when exit (exit 1))))))

;; jolt run <file> executes top-level forms; -main is not auto-called, so invoke it.
(-main)
