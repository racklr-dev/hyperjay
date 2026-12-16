;; jolt.hyperjay.detail — the VM detail page, 1:1 with spec/utm-ux-cui-spec.md:
;; header + state-badge + toolbar, console-view, and a 320px side-panel with
;; snapshot/drive/usb lists.
(ns jolt.hyperjay.detail
  (:require [jolt.hyperjay.vm :as loom]))

(defn- state-badge [state]
  [:box {:width 12 :height 12 :radius 6
         :bg (case state :running "#22c55e" :paused "#f59e0b" :failed "#ef4444" "#6b7280")}])

(defn- toolbar [{:keys [id state]}]
  [:row {:gap 8}
   [:button {:label "Start" :on-click #(when (#{:stopped :paused} state) (loom/start-card! id))}]
   [:button {:label "Stop" :on-click #(loom/stop! id)}]
   [:button {:label "Snapshots"}]
   [:button {:label "Settings"}]
   [:button {:label "USB Devices"}]])

(defn- side-panel [{:keys [id]}]
  [:vbox {:gap 8 :width 320 :pad 8}
   [:label {:label "VM Details"}]
   [:secondary {:text (str "state: " (get @loom/vms id))}]
   [:button {:label "Save Snapshot" :on-click #(loom/stamp! id)}]
   (if-let [snaps (seq (loom/snapshots id))]
     (into [:vbox {:gap 4}] (map (fn [s] [:row {:gap 4} [:secondary {:text s} [:button {:label "Restore"}]]]) snaps))
     [:secondary {:text "No snapshots"}])])

(defn detail-view [id]
  (let [e (get @loom/vms id)]
    [:vbox {:gap 8 :pad 8}
     [:row {:gap 8 :align :center}
      (state-badge (:state e))
      [:label {:label (str (:name e))}]
      [:secondary {:text (str (:state e))}]]
     (toolbar e)
     [:row {:gap 8}
      [:box {:width 500 :bg "#111827"} [:secondary {:text "console"}]]
      (side-panel e)]]))
