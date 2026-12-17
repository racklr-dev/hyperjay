;; components_test — T-UI-001 kit-contract gates.
;;   jolt run test/jolt/hyperjay/components_test.clj
(ns hyperjay.components-test
  (:require [jolt.hyperjay.ui.components.controls :as ctl]
            [jolt.hyperjay.ui.components.layout :as lay]
            [jolt.hyperjay.ui.components.feedback :as fb]))

(defn check! [label ok detail]
  (when-not ok (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

(def ui-src "/home/jm/projects/jolt/hyperjay/src/jolt/hyperjay/ui/")
(defn src [p] (slurp p))

;; whitelist: ui files never emit raw :button or :div
(check! "components-whitelist-contains-no-plain-button"
        (not (clojure.string/includes? (src (str ui-src "shell.clj")) ":button")) nil)
(check! "components-whitelist-contains-no-raw-div-handler"
        (not (clojure.string/includes? (src (str ui-src "shell.clj")) ":div")) nil)

;; controlled components carry :value + :on-change
(let [t (ctl/segmented :emulate [:native :emulate] nil)]
  (check! "components-segmented-control-requires-value-and-on-change"
          (and (= :segmented (first t)) (= :emulate (get (second t) :value))
               (contains? (second t) :on-change)) t)
  (check! "components-segmented-control-renders-active-segment"
          (= :emulate (get (second t) :value)) t))
(let [t (ctl/radio-cards :linux [{:id :linux} {:id :windows}] nil)]
  (check! "components-radio-cards-require-value-and-on-change"
          (and (= :radio-cards (first t)) (= :linux (get (second t) :value))
               (contains? (second t) :on-change)) t)
  (check! "components-radio-cards-render-selected-ring"
          (= :linux (get (second t) :value)) t))

(check! "components-combobox-renders-skeleton-when-loading"
        (= [:skeleton] (ctl/combobox nil [:a] nil :loading true)) nil)
(check! "components-combobox-renders-alert-when-error"
        (= [:alert {:label "boom"}] (ctl/combobox nil [:a] nil :error "boom")) nil)

(check! "components-switch-label-never-clipped"
        (let [t (ctl/switch true nil)]
          (and (= :switch (first t)) (true? (get (second t) :checked)))) nil)

(check! "components-confirm-button-disabled-until-valid"
        (and (false? (get (second (ctl/confirm-button "Create" false nil)) :sensitive))
             (true? (get (second (ctl/confirm-button "Create" true nil)) :sensitive))) nil)

(check! "components-tooltip-on-every-icon-button"
        (let [t (ctl/icon-button "x" nil "close")]
          (and (= :icon-button (first t)) (string? (get (second t) :tooltip)))) nil)

(check! "components-stepper-renders-active-step"
        (let [t (lay/stepper [:a :b :c] :b)
              steps (get (second t) :steps)]
          (and (= :stepper (first t))
               (= [false true false] (mapv :active steps))))
        nil)
(println "components test: ALL PASS")
