;; jolt.hyperjay.fleet-spec — writ laws over the fleet data layer.
(ns jolt.hyperjay.fleet-spec
  (:require [writ.spec :refer [spec ann law graph]]))

(spec jolt.hyperjay.fleet {:require :tested})

(ann summary [(Map Keyword (Map Keyword Any)) -> (Map Any Nat)])
(ann summary-str [(Map Keyword (Map Keyword Any)) -> String])
(ann rows [(Map Keyword (Map Keyword Any)) -> (Vec (Map Keyword Any))])
(ann filter-state [(Vec (Map Keyword Any)) Keyword -> (Vec (Map Keyword Any))])

(graph fleet
  {:states {:warps (Map Keyword (Map Keyword Any)), :rows (Vec (Map Keyword Any))}
   :edges  {:warps {[rows] #{:rows}}}})

(defn- running-count [ws]
  (count (filter #(= :running (:state %)) (vals ws))))

(defn- first-state-idx [rs st]
  (first (keep-indexed (fn [i r] (when (= st (:state r)) i)) rs)))

(law rows-preserve-count (forall [ws (Map Keyword (Map Keyword Any))]
  (= (count ws) (count (rows ws)))))

(law rows-failed-before-running (forall [ws (Map Keyword (Map Keyword Any))]
  (let [rs (rows ws)
        fi (first-state-idx rs :failed)
        ri (first-state-idx rs :running)]
    (or (nil? fi) (nil? ri) (< fi ri)))))

(law filter-only-state (forall [rs (Vec (Map Keyword Any)), st Keyword]
  (every? #(= st (:state %)) (filter-state rs st))))

(law summary-counts-running (forall [ws (Map Keyword (Map Keyword Any))]
  (= (running-count ws) (get (summary ws) :running 0))))

(law summary-str-format (forall [ws (Map Keyword (Map Keyword Any))]
  (= (summary-str ws)
     (str (get (summary ws) :running 0) " running, "
          (get (summary ws) :booting 0) " booting, "
          (get (summary ws) :failed 0) " failed"))))
