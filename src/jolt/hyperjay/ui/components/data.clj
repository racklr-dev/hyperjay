;; jolt.hyperjay.ui.components.data — table/listtree/accordion/inspector/log/code.
(ns jolt.hyperjay.ui.components.data)

(defn table [headers rows]
  [:table {:headers headers}
   (for [r rows] [:table-row {} r])])

(defn list-tree [nodes]
  [:source-list {:nodes nodes}])

(defn accordion [title body open?]
  [:accordion {:label title :open? open?} body])

(defn property-inspector [props]
  [:inspector-group {:props props}])

(defn log-console [lines level-filter on-filter search on-search]
  [:log-view {:lines lines :level-filter level-filter :search search}
   [:segmented {:value level-filter :options [:all :info :warn :error] :on-change on-filter}]
   [:input {:value search :on-change on-search :placeholder "search"}]])

(defn code-block [text on-copy]
  [:code-block {:text text}
   [:copy-button {:on-click on-copy}]])

(defn status-tag [state] [:status-tag {:label (name state)}])
(defn reorderable-here [shares] [:reorderable-list {:shares shares}])
