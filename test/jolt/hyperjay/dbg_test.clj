(ns hyperjay.dbg-test
  (:require [jolt.hyperjay.ui.shell :as sh]))

(defn tags [tree]
  (when (or (seq? tree) (vector? tree))
    (cons (first tree)
          (mapcat tags (rest (next tree))))))

(println (set (tags (sh/render (sh/view-model {:phase :stopped :input-capture false :display-protocol :virtio-gpu :vm-count 2})))))
(println (pr-str (sh/render (sh/view-model {:phase :stopped}))))
