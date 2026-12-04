;; Xvfb functional test of the registry-wizard path — the one that crashed with
;; an ArityException when :on-click-root poisoned every :on-click handler. Drives
;; the real GTK loop: open the modal, trigger the Browse-tags load (the exact
;; handler that used to receive a stray argument), let the tag fetch settle,
;; select a tag and profile, re-render the pane, then close. Weave is NOT run
;; here (it boots a microVM); the card it would weave is covered by wizard_smoke.
;;
;;   cd /home/jm/projects/jolt/hyperjay
;;   xvfb-run -a jolt run test/wizard_flow.clj
;;
;; Success: modal opened, the tag load settled to :loaded or a graceful :error
;; (no arity crash), the pane re-rendered, and the modal closed. Fails (non-zero
;; exit) otherwise. agent-threads-daemon! lets the process exit after the
;; load-tags! future instead of lingering on the non-daemon agent pool.
(ns hyperjay.wizard-flow
  (:require [glimmer.core :as ui]
            [glimmer-gtk.core]          ; installs the GTK4 backend
            [glimmer-gtk.widget :as w]
            [glimmer-gtk.ffi :as g]
            [jolt.ffi :as ffi]
            [jolt.host :as host]
            [jolt.hyperjay.wizard :as wizard]))

(host/agent-threads-daemon!)

(def result (atom {:opened false :status nil :tag-count 0 :pane-rendered false :closed false}))

(defn- at [app-obj ms f]
  (g/g-timeout-add ms
                   (w/retain-callable!
                     (ffi/foreign-callable
                       (fn [_] (f) 0)
                       [:pointer] :int :collect-safe))
                   ffi/null))

(defn -main [& _]
  (let [app-obj (g/gtk-application-new "hyperjay.wizard-flow" g/APPLICATION-DEFAULT-FLAGS)
        activate (fn [_ _]
                   (let [win (g/gtk-application-window-new app-obj)]
                     (g/gtk-window-set-title win "wizard flow")
                     (g/gtk-window-set-default-size win 640 480)
                     (ui/mount win :window [:box])
                     (g/gtk-window-present win)
                     ;; open the modal and fire the Browse-tags load.
                     (at app-obj 300 (fn []
                                       (let [m (wizard/open-modal!)]
                                         (reset! result (assoc @result :opened (some? (:window m)))))
                                       (wizard/load-tags!)))
                     ;; after the fetch settles, select + re-render + close.
                     (at app-obj 2200 (fn []
                                        (let [st (:status @wizard/wizard)
                                              tags (:tags @wizard/wizard)]
                                          (when (seq tags)
                                            (swap! wizard/wizard assoc
                                                   :image (wizard/with-tag (:image @wizard/wizard) (first tags))))
                                          (swap! wizard/wizard assoc :profile :desktop-wayland)
                                          (reset! result (assoc @result
                                                                :status st
                                                                :tag-count (count tags)
                                                                :pane-rendered (vector? (wizard/wizard-pane))))
                                          (wizard/close-modal!)
                                          (reset! result (assoc @result :closed (nil? @wizard/wizard-modal))))))
                     ;; score and quit.
                     (at app-obj 2600 (fn []
                                        (reset! result (assoc @result :pass
                                                               (and (:opened @result)
                                                                    (#{:loaded :error} (:status @result))
                                                                    (:pane-rendered @result)
                                                                    (:closed @result))))
                                        (g/g-application-quit app-obj)))))
        activate-cb (w/retain-callable!
                      (ffi/foreign-callable activate [:pointer :pointer] :void :collect-safe))]
    (g/g-signal-connect-data app-obj "activate" activate-cb ffi/null ffi/null g/CONNECT-DEFAULT)
    (g/g-application-run app-obj 0 ffi/null)
    (prn :wizard-flow :result @result)
    (when-not (:pass @result)
      (throw (ex-info "wizard flow failed" @result)))))

;; jolt run <file> executes top-level forms; -main is not auto-called, so invoke it.
(-main)
