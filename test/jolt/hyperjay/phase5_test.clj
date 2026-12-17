;; phase5_test — T-UI-020..026 gates.
;;   jolt run test/jolt/hyperjay/phase5_test.clj
(ns hyperjay.phase5-test
  (:require [jolt.hyperjay.ui.inspector :as ins]
            [jolt.hyperjay.ui.snapshots :as sn]
            [jolt.hyperjay.ui.devices :as dv]
            [jolt.hyperjay.ui.logs :as lg]
            [jolt.hyperjay.ui.palette :as pa]))

(defn check! [label ok detail]
  (when-not ok (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

(defn nodes [tree]
  (cond (vector? tree) (cons tree (mapcat nodes (rest tree)))
        (seq? tree) (mapcat nodes tree)
        :else nil))

(defn tags-of [tree tag] (filter #(= tag (first %)) (nodes tree)))

(check! "inspector-no-raw-edn-in-default-view"
        (not (clojure.string/includes? (str (ins/render {:vcpu 2 :ram-mb 4096 :display-protocol :virtio-gpu} "{}")) "#object")) nil)
(check! "inspector-raw-config-collapsed-by-default"
        (let [acc (first (tags-of (ins/render {} ":raw") :accordion))]
          (false? (get (second acc) :open?))) nil)
(check! "inspector-shows-resources-and-display-protocol"
        (let [pi (first (tags-of (ins/render {:vcpu 2 :ram-mb 4096 :display-protocol :virtio-gpu} "") :inspector-group))]
          (and (= 2 (get (get (second pi) :props) :vcpu))
               (= :virtio-gpu (get (get (second pi) :props) :protocol)))) nil)
(check! "inspector-code-block-has-copy-button"
        (seq (tags-of (ins/render {} "x") :copy-button)) nil)
(check! "ui-snapshots-empty-state-with-cta"
        (let [t (sn/render [])]
          (and (= :empty-state (first t))
               (some #(= "Snapshot" (get (second %) :label)) (tags-of t :button)))) nil)
(check! "ui-snapshots-list-row-restore-delete-confirm"
        (let [t (sn/render [{:id 1 :ts "now"}])]
          (and (seq (tags-of t :source-list))
               (seq (tags-of t :confirm-popover))
               (some #(= "Delete" (get (second %) :label)) (tags-of t :button)))) nil)
(check! "ui-devices-table-toggle-attach"
        (let [t (dv/render [{:id 1 :name "x" :attached true}])]
          (and (seq (tags-of t :table)) (seq (tags-of t :switch)))) nil)
(check! "ui-logs-console-level-filter-segmented"
        (seq (tags-of (lg/render ["l"] :info "q") :segmented)) nil)
(check! "ui-logs-search-field-filters"
        (some #(= "q" (get (second %) :value)) (tags-of (lg/render ["l"] :info "q") :input)) nil)
(check! "ui-palette-ctrl-k"
        (let [t (pa/render)]
          (and (= :command-palette (first t)) (= "ctrl-k" (get (second t) :hotkey)))) nil)
(println "phase5 test: ALL PASS")
