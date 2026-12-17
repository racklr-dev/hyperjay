;; jolt.hyperjay.schema — state shapes for the app atom and view-models.
;; Hard rule: no Java objects, futures, or raw EDN in any view-model.
(ns jolt.hyperjay.schema)

(defn no-objects?
  "True when x carries no Java object, future, ref, atom, agent or fn —
  only nil, booleans, numbers, strings, keywords and colls of those."
  [x]
  (cond
    (nil? x) true
    (boolean? x) true
    (number? x) true
    (string? x) true
    (keyword? x) true
    (map? x) (every? (fn [kv] (and (no-objects? (key kv)) (no-objects? (val kv)))) x)
    (coll? x) (every? no-objects? x)
    :else false))

(defn valid-draft?
  "The new-VM draft shape: name, mode, os, image, profile, cpus, memory-mib,
  storage?, shares."
  [d]
  (and (map? d)
       (string? (:name d))
       (contains? #{:virtualize :emulate} (:mode d))
       (keyword? (:os d))
       (string? (:image d))
       (keyword? (:profile d))
       (int? (:cpus d))
       (int? (:memory-mib d))
       (boolean? (:storage? d))
       (vector? (:shares d))
       (no-objects? d)))

(defn valid-view-model?
  "A vm view-model: id, name, state, phase list, resources; never raw EDN,
  never objects."
  [vm]
  (and (map? vm)
       (string? (:id vm))
       (string? (:name vm))
       (keyword? (:state vm))
       (vector? (:phases vm))
       (not (contains? vm :raw-edn))
       (no-objects? vm)))

(defn reject-raw-edn?
  "False when the view-model embeds raw EDN outside the collapsed inspector."
  [vm]
  (valid-view-model? vm))
