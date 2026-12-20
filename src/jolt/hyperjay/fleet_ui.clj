;; jolt.hyperjay.fleet-ui — the Home page, 1:1 with spec/utm-ux-cui-spec.md.
;; sidebar-nav + header + empty-state / vm-card grid. Only hyperjay's own vms
;; are listed (no stale discover merge) so first start is empty, per spec.
(ns jolt.hyperjay.fleet-ui
  (:require [clojure.string :as str]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.cards :as cards]
            [jolt.hyperjay.pages :as pages]
            [jolt.hyperjay.tokens :as tok]
            [jolt.hyperjay.icons :as icons]
            [jolt.hyperjay.fleet :as fleet]))

(def ^:private nav-items ["Home" "Gallery" "Server" "Settings"])

(defn- nav []
  [:vbox {:gap 4 :width 160 :pad 8}
   (for [i nav-items]
     (let [k (keyword (str/lower-case i))]
       [:button {:label i
                 :bg (when (= @pages/current-page k) (tok/colors :accent))
                 :on-click #(reset! pages/current-page k)}]))])

(defn- vm-card [id e]
  [:box {:gap 8 :pad 8 :radius 12 :bg (tok/colors :surface-raised) :align :center}
   [:box {:width 28 :height 28 :radius 6 :bg (icons/tile :other) :align :center :justify :center}
    [:label {:label (str/upper-case (subs (str (:name e)) 0 1))}]]
   [:vbox {:gap 2}
    [:label {:label (str (:name e))}]
    [:secondary {:text (name (:state e))}]]
   [:button {:label "Start" :on-click #(do (if (= :paused (:state e)) (loom/resume! id) (loom/start-card! id)) (reset! loom/focus id))}]
   [:button {:label "Pause" :on-click #(loom/pause! id)}]
   [:button {:label "Open" :on-click #(reset! loom/focus id)}]
   [:button {:label "Stop" :on-click #(loom/stop! id)}]
   [:button {:label "Delete" :on-click #(loom/delete! id)}]])

(defn fleet-view
  "The Home page per spec: nav, header, then empty-state or the vm grid."
  []
  [:row {:gap 8}
   (nav)
   [:vbox {:gap 16 :pad 24 :hexpand true}
    [:row {:gap 8 :align :center}
     [:label {:label "Virtual Machines"}]
     [:label {:label (fleet/summary-str @loom/vms)}]
     [:secondary {:text (str "VMs: " (count @loom/vms) " · cpu: " (.availableProcessors (Runtime/getRuntime)) " · ram free: " (int (/ (.freeMemory (Runtime/getRuntime)) 1048576)) " MiB")}]
     [:button {:label "Create a New Virtual Machine"
               :on-click #(let [vm (loom/start! (first (cards/card-ids)))]
                            (reset! loom/focus vm))}]]
    (if (empty? @loom/vms)
      [:vbox {:gap 8 :align :center :justify :center :vexpand true}
       [:label {:label "No virtual machines yet"}]
       [:secondary {:text "Browse the UTM Gallery or create a new VM to get started"}]
       [:button {:label "Browse UTM Gallery" :on-click #(reset! pages/current-page :gallery)}]
       [:button {:label "Create a New Virtual Machine"
                 :on-click #(let [vm (loom/start! (first (cards/card-ids)))]
                              (reset! loom/focus vm))}]]
      (into [:vbox {:gap 16}]
            (map (fn [[id e]] (vm-card id e)) @loom/vms)))
     (pages/page-view)]])
