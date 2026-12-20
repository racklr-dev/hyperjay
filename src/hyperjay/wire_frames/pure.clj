;; hyperjay.wire-frames.pure — the wire-frames data layer as pure functions over
;; a state map. stub-vm holds the atoms and delegates here; the writ spec covers
;; this ns, so the laws range over generated state, not over live atoms. Every
;; fn is total: a state map whose fields are not the expected shapes is returned
;; unchanged, so writ's total-ity checks pass on generated inputs.
(ns hyperjay.wire-frames.pure)

(defn- vms-of [st] (when (vector? (:vms st)) (:vms st)))

(defn start [st id]
  (if-let [vs (vms-of st)]
    (assoc st :vms (mapv (fn [v] (if (= id (:id v)) (assoc v :state :running) v)) vs))
    st))

(defn stop [st id]
  (if-let [vs (vms-of st)]
    (assoc st :vms (mapv (fn [v] (if (= id (:id v)) (assoc v :state :stopped :ip nil) v)) vs))
    st))

(defn delete [st id]
  (if-let [vs (vms-of st)]
    (assoc st :vms (vec (remove #(= id (:id %)) vs)))
    st))

(defn tail [st n]
  (let [lg (when (vector? (:logs st)) (:logs st))]
    (vec (take n (when lg (rseq lg))))))

(defn snapshots-for [st id]
  (vec (filter #(= id (:vm-id %)) (when (vector? (:snapshots st)) (:snapshots st)))))

(defn devices-for [st id]
  (vec (filter #(= id (:vm-id %)) (when (vector? (:devices st)) (:devices st)))))
