;; jolt.hyperjay.ui.components.feedback — skeleton/spinner/alert/toast/empty/confirm.
(ns jolt.hyperjay.ui.components.feedback)

(defn skeleton [] [:skeleton])
(defn status-spinner [label] [:status-spinner {:label label}])
(defn alert [msg] [:alert {:label msg}])
(defn toast [msg] [:toast {:label msg}])
(defn empty-state [title body cta on-cta]
  [:empty-state {:title title :body body}
   [:button {:label cta :on-click on-cta}]])
(defn confirm-popover [msg on-confirm on-cancel]
  [:confirm-popover {:label msg}
   [:button {:label "Confirm" :on-click on-confirm}]
   [:button {:label "Cancel" :on-click on-cancel}]])
(defn progress [pct] [:progress {:value pct}])
(defn dropzone-here [disk] [:dropzone {:disk disk}])
(defn filepicker-here [] [:file-picker])
