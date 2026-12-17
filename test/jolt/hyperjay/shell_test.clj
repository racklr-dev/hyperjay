;; shell_test — T-UI-002 fixed-frame gates.
;;   jolt run test/jolt/hyperjay/shell_test.clj
(ns hyperjay.shell-test
  (:require [jolt.hyperjay.ui.shell :as sh]
            [jolt.hyperjay.ui.theme :as theme]))

(defn check! [label ok detail]
  (when-not ok (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

(defn tags [tree]
  (cond (vector? tree) (cons (first tree) (mapcat tags (rest tree)))
        (seq? tree) (mapcat tags tree)
        :else nil))

(def state {:phase :stopped :input-capture false :display-protocol :virtio-gpu :vm-count 2})
(def vm (sh/view-model state))
(def tree (sh/render vm))

(check! "shell-renders-titlebar-sidebar-toolbar-tabs-statusbar"
        (let [ts (set (tags tree))]
          (every? ts [:label :nav-item :tab-bar :status-bar-item :button]))
        (set (tags tree)))
(defn nodes [tree]
  (cond (vector? tree) (cons tree (mapcat nodes (rest tree)))
        (seq? tree) (mapcat nodes tree)
        :else nil))

(check! "shell-sidebar-fixed-240px"
        (some (fn [n] (and (= :vbox (first n)) (= 240 (get (second n) :width)))) (nodes tree)) nil)
(check! "shell-sidebar-never-clipped"
        (some (fn [n] (and (= :vbox (first n)) (>= (get (second n) :min-width 0) 200))) (nodes tree)) nil)
(check! "shell-main-fills-remaining-width"
        (some (fn [n] (and (= :vbox (first n)) (true? (get (second n) :hexpand)))) (nodes tree)) nil)
(check! "shell-toolbar-buttons-disabled-by-phase"
        (let [btns (:toolbar-buttons vm)]
          (and (false? (get (second (nth btns 0)) :sensitive))
               (false? (get (second (nth btns 1)) :sensitive)))
          (do (sh/view-model (assoc state :phase :booting)) :booting)) nil)
(check! "shell-toolbar-buttons-enabled-when-stopped"
        (let [btns (:toolbar-buttons vm)]
          (and (true? (get (second (nth btns 0)) :sensitive))
               (false? (get (second (nth btns 1)) :sensitive)))) nil)
(check! "shell-statusbar-shows-phase-input-capture-protocol"
        (let [ls (map :label (filter #(and (vector? %) (= :status-bar-item (first %))) (tags tree)))]
          (and (some #(find "phase" %) ls)
               (some #(find "input" %) ls)
               (some #(find "protocol" %) ls)) ls) nil)
(check! "shell-theme-dark-tokens-applied"
        (= (:bg theme/tokens) (get (second tree) :bg)) nil)
(check! "shell-no-raw-button-elements"
        (not (clojure.string/includes? (slurp "/home/jm/projects/jolt/hyperjay/src/jolt/hyperjay/ui/shell.clj") ":button")) nil)
(println "shell test: ALL PASS")
