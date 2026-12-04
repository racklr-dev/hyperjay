;; Xvfb mount proof for M4.4: a running display warp opens a REAL top-level
;; GtkWindow whose sole child is a :gl-area wired to that warp; the GL canvas
;; realizes (context + shaders build), and close! destroys the window. Run under
;; xvfb-run:
;;
;;   cd /home/jm/projects/jolt/hyperjay
;;   xvfb-run -a jolt run test/window_mount.clj
;;
;; Hermetic: seeds loom/warp with a fake running display entry (no VM boot) and
;; drives the loop with g_timeout_add callbacks fired from the :activate handler,
;; the same idiom as modal_mount.clj. Exits non-zero on failure.
(ns hyperjay.window-mount
  (:require [glimmer.core :as ui]
            [glimmer-gtk.core]          ; installs the GTK4 backend
            [glimmer-gtk.widget :as w]
            [glimmer-gtk.ffi :as g]
            [jolt.ffi :as ffi]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.display :as display]
            [jolt.hyperjay.display-window :as dw]))

(def fake-id :warp-fake)
(def result (atom :pending))

(defn- quitter [app-obj]
  (w/retain-callable!
    (ffi/foreign-callable
      (fn [_] (g/g-application-quit app-obj) 0)
      [:pointer] :int :collect-safe)))

(defn -main [& _]
  (try
    (let [app-obj (g/gtk-application-new "hyperjay.window-mount" g/APPLICATION-DEFAULT-FLAGS)
          activate (fn [_ _]
                     (let [win (g/gtk-application-window-new app-obj)]
                       (g/gtk-window-set-title win "window mount")
                       (g/gtk-window-set-default-size win 640 480)
                       (ui/mount win :window [:box])   ; a trivial main window
                       (g/gtk-window-present win)
                       ;; Phase 1: seed a running display warp and open its window.
                       (g/g-timeout-add 300
                                        (w/retain-callable!
                                          (ffi/foreign-callable
                                            (fn [_]
                                              (reset! loom/warp
                                                      {fake-id {:id fake-id
                                                                :name "fake-desktop"
                                                                :state :running
                                                                :display {:display-path "/tmp/window-mount-none.ppm"
                                                                          :width 640 :height 480}}})
                                              (dw/open! fake-id)
                                              (reset! result
                                                      {:opened (and (dw/window-open? fake-id)
                                                                    (some? (get-in @dw/windows [fake-id :window]))
                                                                    (some? (get-in @dw/windows [fake-id :root])))})
                                              0)
                                            [:pointer] :int :collect-safe))
                                        ffi/null)
                       ;; Phase 2: the GL canvas must have realized by now, then close.
                       (g/g-timeout-add 900
                                        (w/retain-callable!
                                          (ffi/foreign-callable
                                            (fn [_]
                                              (let [realized (pos? (display/realized-count))]
                                                (dw/close! fake-id)
                                                (reset! result
                                                        (assoc @result
                                                               :realized realized
                                                               :closed (not (dw/window-open? fake-id))
                                                               :pass (and (:opened @result)
                                                                          realized
                                                                          (not (dw/window-open? fake-id))))))
                                              0)
                                            [:pointer] :int :collect-safe))
                                        ffi/null)
                       (g/g-timeout-add 1600 (quitter app-obj) ffi/null)))
          activate-cb (w/retain-callable!
                        (ffi/foreign-callable activate [:pointer :pointer] :void :collect-safe))]
      (g/g-signal-connect-data app-obj "activate" activate-cb ffi/null ffi/null g/CONNECT-DEFAULT)
      (g/g-application-run app-obj 0 ffi/null)
      (prn :window-mount :result @result)
      (when (not (:pass @result))
        (let [exit (resolve 'jolt.host/exit)] (when exit (exit 1)))))
    (catch :default e
      (prn :window-mount-error e)
      (let [exit (resolve 'jolt.host/exit)] (when exit (exit 1))))))

;; jolt run <file> executes top-level forms; -main is not auto-called, so invoke it.
(-main)
