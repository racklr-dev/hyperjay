;; jolt.hyperjay.ui.components.controls — controlled kit controls.
(ns jolt.hyperjay.ui.components.controls)

(defn segmented [value options on-change]
  [:segmented {:value value :options options :on-change on-change}])

(defn radio-cards [value options on-change]
  [:radio-cards {:value value :options options :on-change on-change}])

(defn combobox [value options on-change & {:keys [loading error] :as _o}]
  (cond loading [:skeleton]
        error   [:alert {:label error}]
        :else   [:select {:value value :options options :on-change on-change}]))

(defn text-field [value on-change placeholder]
  [:input {:value value :on-change on-change :placeholder placeholder}])

(defn number-field [value on-change min max]
  [:number {:value value :on-change on-change :min min :max max}])

(defn scrub-field [value on-change]
  [:scrub {:value value :on-change on-change}])

(defn slider [value on-change min max]
  [:slider {:value value :on-change on-change :min min :max max}])

(defn switch [checked on-change]
  [:switch {:checked checked :on-change on-change}])

(defn checkbox [checked on-change]
  [:checkbox {:checked checked :on-change on-change}])

(defn button [label on-click & {:keys [sensitive tooltip]}]
  [:button {:label label :on-click on-click :sensitive sensitive :tooltip tooltip}])

(defn icon-button [icon on-click tooltip]
  [:icon-button {:icon icon :on-click on-click :tooltip tooltip}])

(defn confirm-button [label valid on-click]
  [:confirm-button {:label label :sensitive valid :on-click on-click}])

(defn button-group [buttons] [:row {:gap 4} buttons])
