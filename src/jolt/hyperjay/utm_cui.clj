;; jolt.hyperjay.utm-cui — UTM's UI ported to hyperjay on glimmer-cui.
;;
;; UTM is the macOS VM manager: a sidebar of machines, a create-VM wizard, and a
;; per-machine inspector with power/console actions. This is that shape, in a
;; native CUI window, driven by the same reactive atoms as the GTK bench
;; (jolt.hyperjay.vm's warp/focus, the card rack, the library). Only glimmer-cui
;; native tags are used — column/row/card/button/text/heading/secondary/input —
;; so it renders on CUI with no GTK backend.
;;
;;   jolt run -m jolt.hyperjay.utm-cui
(ns jolt.hyperjay.utm-cui
  (:require [glimmer.core :as g]
            [glimmer.ratom :as r]
            [glimmer-cui.core]                 ; installs the CUI backend
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.cards :as cards]
            [jolt.hyperjay.library :as lib]))

;; --- navigation state -------------------------------------------------------
;; :fleet (home), :new (wizard), or a warp id (inspector). One reactive atom,
;; like the bench's loom/focus, so every screen re-renders off it.
(defonce view (r/atom :fleet))
(defonce wizard-name (r/atom ""))

(defn- go! [v] (reset! view v))

;; --- fleet (home) -----------------------------------------------------------
(defn- fleet-row [[id e]]
  [:button {:label (str (name (:state e)) "  " (or (:name e) id))
            :on-click #(do (reset! loom/focus id) (go! id))}])

(defn fleet-view
  "Home: the machine list plus the create entry, UTM's sidebar shape."
  []
  [:column {:pad 16 :gap 8}
   [:heading {:text "UTM — hyperjay" :level 2}]
   [:secondary {:text "Weave a card into a machine, or open the wizard."}]
   (if (seq @loom/warp)
     [:card [:column {:gap 4} (for [[id e] @loom/warp] [fleet-row [id e]])]]
     [:secondary {:text "No machines yet — weave a card below."}])
   [:separator]
   [:button {:label "+ New VM…" :on-click #(go! :new)}]
   [:card [:column {:gap 4}
           [:secondary {:text "Weave a card"}]
           (for [id (cards/card-ids)]
             [:button {:label (str "+ " (:name (cards/card-by-id id)))
                       :on-click #(let [w (loom/weave! id)]
                                    (reset! loom/focus w)
                                    (go! w))}])]]])

;; --- wizard (create) --------------------------------------------------------
(defn new-view
  "The create-VM wizard: name it, pick a card, weave."
  []
  [:column {:pad 16 :gap 8}
   [:heading {:text "New machine" :level 2}]
   [:input {:id "vm-name" :value wizard-name :label "machine name"
            :on-change #(reset! wizard-name %)}]
   [:secondary {:text "Pick a card to weave:"}]
   (for [id (cards/card-ids)]
     [:button {:label (str "Weave " (:name (cards/card-by-id id)))
               :on-click #(let [n (or (seq @wizard-name) (:name (cards/card-by-id id)))
                               w (loom/weave! id)]
                            (reset! loom/focus w)
                            (reset! wizard-name "")
                            (go! w))}])
   [:button {:label "← Back" :on-click #(go! :fleet)}]])

;; --- inspector (a machine) --------------------------------------------------
(defn- inspector [id]
  (let [e (get @loom/warp id)]
    [:column {:pad 16 :gap 8}
     [:heading {:text (or (:name e) (str id)) :level 2}]
     [:secondary {:text (str "state: " (name (:state e)) "  card: " (:card-id e))}]
     (when-let [d (:display e)]
       [:secondary {:text (str "ip: " (:ip d) "  " (:width d) "×" (:height d))}])
     (when (:error e) [:secondary {:text (str "error: " (:error e))}])
     [:separator]
     (when (= :running (:state e))
       [:row {:gap 8}
        [:button {:label "Console" :on-click #(loom/attach! id)}]
        [:button {:label "Reboot"  :on-click #(loom/reboot! id)}]])
     (when (= :failed (:state e))
       [:button {:label "Re-weave" :on-click #(let [n (loom/weave-card! (:card e))]
                                                (reset! loom/focus n) (go! n))}])
     [:button {:label "Stop" :on-click #(do (loom/cut! id) (go! :fleet))}]
     [:button {:label "← Fleet" :on-click #(go! :fleet)}]]))

;; --- app --------------------------------------------------------------------
(defn utm-app
  "The UTM port: fleet home, create wizard, or the focused machine's inspector."
  []
  (let [v @view]
    (cond
      (= v :new)   [new-view]
      (identical? v :fleet) [fleet-view]
      :else        [inspector v])))

(defn -main [& _]
  (g/run utm-app :title "UTM — hyperjay" :width 720 :height 560))
