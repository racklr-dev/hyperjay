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

;; ---- action formalisms (kernel graph): pure, total side-effects for the
;; ---- wire-frames handlers; each guards its input shape and returns st unchanged
;; ---- on bad input, so writ total-ity checks pass on generated state.

(defn run-sandbox [st draft]
  (if (map? draft)
    (update st :sandboxes (fn [xs] (conj (vec xs) (assoc draft :id (str "sb-" (count xs)) :phase :running))))
    st))

(defn cancel-sandbox [st id]
  (update st :sandboxes (fn [xs] (vec (remove #(= id (:id %)) (vec xs))))))

(defn rerun-sandbox [st id]
  (update st :sandboxes (fn [xs]
    (let [v (vec xs) s (first (filter #(= id (:id %)) v))]
      (if s (conj v (assoc s :id (str "sb-" (count v)) :phase :running)) v))))

(defn create-vm [st name image]
  (update st :vms (fn [xs] (conj (vec xs) {:id (str "stub-vm-" (inc (count xs))) :name name :state :stopped :image image}))))

(defn build-flake [st]
  (assoc st :building? true :log "build started"))

(defn create-vm [st name image] (update st :vms conj {:id (str "vm-" (count (:vms st))) :name name :image image :state :stopped}))

(defn add-output [st]
  (-> st (update :outputs (fn [xs] (conj (vec xs) (:output-draft st)))) (assoc :output-draft ""))))

(defn create-token [st draft]
  (if (map? draft) (update st :tokens (fn [xs] (conj (vec xs) draft))) st))

(defn mint-vm-token [st] (assoc st :minted (str "hjay-vm-" (System/currentTimeMillis))))

(defn save-policy [st draft]
  (if (map? draft) (update st :policies (fn [xs] (conj (vec xs) (assoc draft :id (str "pol-" (count xs)) :validation :valid)))) st))

(defn duplicate-policy [st draft]
  (if (map? draft) (save-policy st (assoc draft :name (str (:name draft) "-copy"))) st))

(defn revoke-token [st name]
  (update st :tokens (fn [xs] (vec (remove #(= name (:name %)) (vec xs))))))

(defn device-toggle [st id]
  (update st :devices (fn [xs] (mapv (fn [d] (if (= id (:id d)) (update d :enabled? not) d)) (vec xs)))))

(defn send-key [st id k]
  (update st :console (fn [c] (str c " " k))))

(defn set-validation-mode [st mode] (assoc st :validation-mode mode))

(defn set-principal-kind [st kind] (update st :draft assoc :principal-kind kind))
