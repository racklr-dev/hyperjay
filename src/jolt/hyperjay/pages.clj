;; jolt.hyperjay.pages — the nav-selected pages: Settings and Server, 1:1 with
;; spec/utm-ux-cui-spec.md. current-page atom selects which page renders.
(ns jolt.hyperjay.pages
  (:require [glimmer.ratom :as r]
            [clojure.string :as str]))

(defonce current-page (r/atom :home))

(defonce fullscreen? (r/atom false))

;; Persisted VM defaults (B16): arch / cores / memory / network mode, editable
;; on the Settings page and read by the create wizard when it builds a card.
(defonce settings
  (atom {:arch "aarch64" :cores "2" :memory "2048" :network "shared"}))

(defn- settings-view []
  [:vbox {:gap 8 :pad 8}
   [:label {:label "Settings"}]
   [:row {:gap 8}
    [:button {:label "System" :on-click #(reset! current-page :settings-system)}]
    [:button {:label "Network" :on-click #(reset! current-page :settings-network)}]]
   (case @current-page
     :settings-system
     [:vbox {:gap 8}
      [:label {:label "Architecture"}]
      [:input {:id "arch" :value (:arch @settings) :on-change #(swap! settings assoc :arch %)}]
      [:label {:label "CPU Cores"}]
      [:input {:id "cores" :value (:cores @settings) :on-change #(swap! settings assoc :cores %)}]
      [:label {:label "Memory (MB)"}]
      [:input {:id "memory" :value (:memory @settings) :on-change #(swap! settings assoc :memory %)}]]
     :settings-network
     [:vbox {:gap 8}
      [:label {:label "Network mode"}]
      [:input {:id "network" :value (:network @settings) :on-change #(swap! settings assoc :network %)}]
      [:secondary {:text "The guest shares a VLAN with the host."}]]
     [:secondary {:text "select a tab"}])])

(defn- server-view []
  [:vbox {:gap 8 :pad 8}
   [:label {:label "UTM Server"}]
   [:secondary {:text "Stream QEMU-backed VMs to remote clients"}]
   [:button {:label "Enable UTM Server"}]
   [:secondary {:text "Enable UTM Server to allow remote clients to stream VMs."}]])

(defn- usb-view []
  [:vbox {:gap 8 :pad 8}
   [:label {:label "USB Devices"}]
   [:secondary {:text "No USB devices attached."}]
   [:button {:label "Attach USB…"}]])

(defn- gallery-view []
  [:vbox {:gap 16 :pad 24 :hexpand true}
   [:label {:label "Gallery"}]
   [:secondary {:text "Pick an OS to create a VM."}]
   [:row {:gap 12 :wrap true}
    (for [[os name colour] [["windows" "Windows" "#0078d4"]
                            ["linux" "Linux" "#33cc44"]
                            ["macos" "macOS" "#555555"]]]
      ^{:key os}
      [:card
       [:label {:label name}]
       [:box {:width 40 :height 40 :radius 8 :bg colour :align :center :justify :center}
        [:label {:label (str/upper-case (subs os 0 1))}]]
       [:badge {:text "VM"}]])]])

(defn page-view []
  (case @current-page
    :settings (settings-view)
    :settings-system (settings-view)
    :settings-network (settings-view)
    :server (server-view)
    :usb (usb-view)
    :gallery (gallery-view)
    nil))
