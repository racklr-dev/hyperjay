;; jolt.hyperjay.detail — the VM detail page, 1:1 with spec/utm-ux-cui-spec.md:
;; header + state-badge + toolbar, console-view with display modes, and a 320px
;; side-panel with snapshot/drive lists. Snapshots panel toggled from toolbar.
(ns jolt.hyperjay.detail
  (:require [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.surface-cui :as sc]
            [jolt.hyperjay.surface :as surface]
            [jolt.hyperjay.pages :as pages]))

(defonce display-mode (atom :gui))
(defonce show-snapshots (atom false))

(defn- state-badge [state]
  [:box {:width 12 :height 12 :radius 6
         :bg (case state :running "#22c55e" :paused "#f59e0b" :failed "#ef4444" "#6b7280")}])

(defn- toolbar [id]
  (let [st (:state (get @loom/vms id))]
    [:row {:gap 8}
     [:button {:label "Start" :on-click #(when (#{:stopped :paused} st) (loom/start-card! id))}]
     [:button {:label "Pause" :on-click #(when (= :running st) (loom/pause! id))}]
     [:button {:label "Resume" :on-click #(when (= :paused st) (loom/resume! id))}]
     [:button {:label "Reboot" :on-click #(when (= :running st) (loom/reboot! id))}]
     [:button {:label "Stop" :on-click #(loom/stop! id)}]
     [:button {:label "Delete" :on-click #(loom/delete! id)}]
     [:button {:label "Snapshots" :on-click #(swap! show-snapshots not)}]
     [:button {:label "Settings" :on-click #(reset! pages/current-page :settings)}]
     [:button {:label "USB Devices" :on-click #(reset! pages/current-page :usb)}]
     [:button {:label "⛶ Fullscreen" :on-click #(swap! pages/fullscreen? not)}]
     [:button {:label "⧉ Detach" :on-click #(clojure.java.shell/sh "xterm" "-e" "jolt" "-Sdeps" "{:paths [\"src\"]}" "-m" "jolt.hyperjay.vm-window" (name id))}]]))

(defn- console-view [id]
  (let [e (get @loom/vms id)]
    [:box {:width 500 :bg "#111827" :pad 8}
     (if (and e (= :running (:state e)) (:display e))
       (or (when-let [s (sc/ascii-for id)] (do @loom/frame-tick [:label {:label s}])) [:secondary {:text "console"}])
       [:secondary {:text (str "console (" (name @display-mode) ")")}])]))

(defn- side-panel [id]
  [:vbox {:gap 8 :width 320 :pad 8}
   [:label {:label "VM Details"}]
   [:secondary {:text (str "state: " (get @loom/vms id))}]
   [:button {:label "Save Snapshot" :on-click #(loom/stamp! id)}]
   (if-let [snaps (seq (loom/snapshots id))]
     (into [:vbox {:gap 4}]
           (map (fn [s] [:row {:gap 4} [:secondary {:text s}]
                        [:button {:label "Restore" :on-click #(loom/restore-snapshot! id s)}]])
                snaps))
     [:secondary {:text "No snapshots"}])])

(defn- snapshots-view [id]
  [:vbox {:gap 8 :pad 8}
   [:label {:label "Snapshots"}]
   [:button {:label "Save Snapshot" :on-click #(loom/stamp! id)}]
   (if-let [snaps (seq (loom/snapshots id))]
     (into [:vbox {:gap 4}]
           (map (fn [s] [:row {:gap 4} [:secondary {:text s}]
                        [:button {:label "Restore" :on-click #(loom/restore-snapshot! id s)}]
                        [:button {:label "Delete" :on-click #(loom/delete-snapshot! id s)}]])
                snaps))
     [:secondary {:text "No snapshots"}])])

(defn detail-view [id]
  (let [e (get @loom/vms id)]
    [:vbox {:gap 8 :pad 8}
     [:row {:gap 8 :align :center}
      (state-badge (:state e))
      [:label {:label (str (:name e))}]
      [:secondary {:text (str (:state e))}]]
     (toolbar id)
     [:row {:gap 8}
      [:button {:label "gui" :on-click #(reset! display-mode :gui)}]
      [:button {:label "terminal" :on-click #(reset! display-mode :terminal)}]
      [:button {:label "headless" :on-click #(reset! display-mode :headless)}]]
     [:row {:gap 8}
      (console-view id)
      (side-panel id)]
     (when @show-snapshots (snapshots-view id))]))
