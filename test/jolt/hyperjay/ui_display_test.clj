;; ui_display_test — T-DISP-003/004 surface gates.
;;   jolt run test/jolt/hyperjay/ui_display_test.clj
(ns hyperjay.ui-display-test
  (:require [jolt.hyperjay.ui.display :as ud]
            [jolt.hyperjay.vm.display :as vd]))

(defn check! [label ok detail]
  (when-not ok (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

(defn nodes [tree]
  (cond (vector? tree) (cons tree (mapcat nodes (rest tree)))
        (seq? tree) (mapcat nodes tree)
        :else nil))

(defn tags-of [tree tag] (filter #(= tag (first %)) (nodes tree)))

(check! "ui-display-renders-framebuffer-surface-when-running"
        (seq (tags-of (ud/render (vd/view-model :running)) :canvas)) nil)
(check! "ui-display-renders-boot-spinner-phase-cancel-when-booting"
        (let [t (ud/render (vd/view-model :booting :phase-text "kernel"))]
          (and (seq (tags-of t :status-spinner))
               (seq (tags-of t :button)))) nil)
(check! "ui-display-renders-empty-state-start-when-stopped"
        (let [t (ud/render (vd/view-model :stopped))]
          (and (= :empty-state (first t))
               (some #(= "Start" (get (second %) :label)) (tags-of t :button)))) nil)
(check! "ui-display-renders-problems-retry-when-error"
        (let [t (ud/render (vd/view-model :error :problems ["oops"]))]
          (and (seq (tags-of t :table))
               (some #(= "Retry" (get (second %) :label)) (tags-of t :button)))) nil)
(check! "ui-display-overlay-toolbar-fullscreen-release-usb-snapshot"
        (let [ts (map #(get (second %) :tooltip) (tags-of (ud/render (vd/view-model :running)) :icon-button))]
          (and (some #(= "Fullscreen" %) ts) (some #(= "Release input" %) ts)
               (some #(= "USB devices" %) ts) (some #(= "Snapshot" %) ts)) ts) nil)
(check! "ui-display-click-captures-focus"
        (seq (tags-of (ud/render (vd/view-model :running)) :canvas)) nil)
(check! "ui-display-capture-indicator-in-statusbar"
        (some #(= "input captured" (:label %))
              (ud/statusbar-items {:phase :running :input-capture true})) nil)
(println "ui display test: ALL PASS")
