;; jolt.hyperjay.pages — the nav-selected pages: Settings and Server, 1:1 with
;; spec/utm-ux-cui-spec.md. current-page atom selects which page renders.
(ns jolt.hyperjay.pages
  (:require [glimmer.ratom :as r]
            [clojure.string :as str]
            [jolt.hyperjay.tokens :as tok]
            [jolt.hyperjay.wizard :as wizard]
            [jolt.hyperjay.vm :as loom]))

(defonce current-page (r/atom :home))

(defonce fullscreen? (r/atom false))

;; Persisted VM defaults (B16): arch / cores / memory / network mode, editable
;; on the Settings page and read by the create wizard when it builds a card.
(defonce settings
  (atom {:arch "aarch64" :cores "2" :memory "2048" :network "shared"}))

(defonce server
  "UTM Server state: enabled flag and the read-only stream address."
  (r/atom {:enabled false :address "https://host.local:32443"}))

(def arch-options ["aarch64" "x86_64"])
(def network-options ["shared" "bridged" "host"]) 

(defn- enum-select [k opts]
  [:row {:gap 4}
   (for [o opts]
     ^{:key o}
     [:button {:label o :bg (when (= o (k @settings)) (tok/colors :accent))
               :on-click #(swap! settings assoc k o)}])])

(defn- settings-view []
  [:vbox {:gap 8 :pad 8}
   [:label {:label "Settings"}]
   [:row {:gap 4}
    (for [t [:settings-system :settings-network :settings-storage :settings-sharing :settings-display :settings-advanced]]
      ^{:key t}
      [:button {:label (str/capitalize (second (str/split (name t) #"-")))
                :bg (when (= @current-page t) (tok/colors :accent))
                :on-click #(reset! current-page t)}])]
   (case @current-page
     :settings-system
     [:vbox {:gap 8}
      [:label {:label "Architecture"}]
      (enum-select :arch arch-options)
      [:label {:label "CPU Cores"}]
      [:input {:id "cores" :value (:cores @settings) :on-change #(swap! settings assoc :cores %)}]
      [:label {:label "Memory (MB)"}]
      [:input {:id "memory" :value (:memory @settings) :on-change #(swap! settings assoc :memory %)}]]
     :settings-network
     [:vbox {:gap 8}
      [:label {:label "Network mode"}]
      (enum-select :network network-options)
      [:secondary {:text ({"shared" "The guest shares a VLAN with the host."
                           "bridged" "The guest bridges onto the host network."
                           "host" "The guest uses the host's network stack."} (:network @settings))}]]
     :settings-storage
     [:vbox {:gap 8} [:label {:label "Storage"}] [:secondary {:text "Default disk image settings."}]]
     :settings-sharing
     [:vbox {:gap 8} [:label {:label "Sharing"}] [:secondary {:text "Directory sharing defaults."}]]
     :settings-display
     [:vbox {:gap 8} [:label {:label "Display"}] [:secondary {:text "Default display output."}]]
     :settings-advanced
     [:vbox {:gap 8} [:label {:label "Advanced"}] [:secondary {:text "Advanced options."}]]
     [:secondary {:text "select a tab"}])])

(defn- server-view []
  [:vbox {:gap 8 :pad 8}
   [:label {:label "UTM Server"}]
   [:secondary {:text "Stream QEMU-backed VMs to remote clients"}]
   [:row {:gap 8}
    [:button {:label (if (:enabled @server) "Disable UTM Server" "Enable UTM Server")
              :on-click #(swap! server update :enabled not)}]
    [:button {:label "Copy Address" :on-click #(nil)}]
    (when (:enabled @server)
      [:secondary {:text (str "Address: " (:address @server))}])]
   (when-not (:enabled @server)
     [:secondary {:text "Enable UTM Server to allow remote clients to stream VMs."}])])

(defn- usb-view []
  [:vbox {:gap 8 :pad 8}
   [:label {:label "USB Devices"}]
   [:secondary {:text "No USB devices attached."}]
   [:button {:label "Attach USB…" :on-click #(nil)}]])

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
       {:on-click #(wizard/open-modal!)}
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
