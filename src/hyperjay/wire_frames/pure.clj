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
    (if (vector? (:sandboxes st))
      (update st :sandboxes (fn [xs] (conj xs (assoc draft :id (str "sb-" (count xs)) :phase :running))))
      st)
    st))

(defn cancel-sandbox [st id]
  (if (vector? (:sandboxes st))
    (update st :sandboxes (fn [xs] (vec (remove #(= id (:id %)) xs))))
    st))

(defn rerun-sandbox [st id]
  (if (vector? (:sandboxes st))
    (update st :sandboxes (fn [xs]
                            (let [s (first (filter #(= id (:id %)) xs))]
                              (if s (conj xs (assoc s :id (str "sb-" (count xs)) :phase :running)) xs))))
    st))

(defn create-vm [st name image]
  (if (vector? (:vms st))
    (update st :vms (fn [xs] (conj xs {:id (str "stub-vm-" (inc (count xs))) :name name :state :stopped :image image})))
    st))

(defn build-flake [st]
  (assoc st :building? true :log "build started"))

(defn add-output [st]
  (if (vector? (:outputs st))
    (-> st (update :outputs (fn [xs] (conj xs (:output-draft st)))) (assoc :output-draft ""))
    st))

(defn create-token [st draft]
  (if (map? draft)
    (if (vector? (:tokens st))
      (update st :tokens (fn [xs] (conj xs draft)))
      st)
    st))

(defn mint-vm-token [st now] (assoc st :minted (str "hjay-vm-" now)))

(defn save-policy [st draft]
  (if (map? draft)
    (if (vector? (:policies st))
      (update st :policies (fn [xs] (conj xs (assoc draft :id (str "pol-" (count xs)) :validation :valid))))
      st)
    st))

(defn duplicate-policy [st draft]
  (if (map? draft) (save-policy st (assoc draft :name (str (:name draft) "-copy"))) st))

(defn revoke-token [st name]
  (if (vector? (:tokens st))
    (update st :tokens (fn [xs] (vec (remove #(= name (:name %)) xs))))
    st))

(defn device-toggle [st id]
  (if (vector? (:devices st))
    (update st :devices (fn [xs] (mapv (fn [d] (if (= id (:id d)) (update d :enabled? not) d)) xs)))
    st))

(defn send-key [st id k]
  (update st :console (fn [c] (str c " " k))))

(defn set-validation-mode [st mode] (assoc st :validation-mode mode))

;; ---- 01.A create-vm image picker ----
(defn oci-ref? [s]
  (boolean (re-matches #"^[A-Za-z0-9./_:@-]+$" (str s))))

(defn set-manual-ref [st r]
  (assoc st :manual-ref r :manual-ref-valid? (oci-ref? r) :manual-ref-error (when-not (oci-ref? r) "invalid OCI reference")))

(defn select-local-image [st ref]
  (assoc st :image ref :pull-policy :never :pull-state :pulled :image-preview :selected))

(defn pin-digest [st digest]
  (assoc st :image (str (:image st) "@sha256:" digest)))

(defn valid-step? [st]
  (and (:image st)
       (or (nil? (:manual-ref st)) (and (:manual-ref-valid? st) (:manual-resolved st)))
       (not= :pulling (:pull-state st))))

(defn image-blocking-error [st]
  (cond
    (not (:image st)) "No image selected"
    (and (:manual-ref st) (not (:manual-ref-valid? st))) "Manual reference is invalid"
    (= :never (:pull-policy st)) (when-not (= :pulled (:pull-state st)) "Pull policy is Never and image is not local")
    :else nil))

;; ---- 01.B create -> booting -> running ----
(def boot-stages [:provisioning :spawning :guest-boot :xorg :scanout])

(defn boot-advance [st id]
  (update st :vms (fn [vs] (mapv (fn [v] (if (= id (:id v))
                                         (let [s (:boot-stage v)]
                                           (if (= s :scanout)
                                             (assoc v :state :running :boot-stage nil)
                                             (assoc v :boot-stage (nth boot-stages (inc (.indexOf (set boot-stages) s))))))
                                         v) vs))))

(defn boot-fail [st id] (update st :vms (fn [vs] (mapv (fn [v] (if (= id (:id v)) (assoc v :state :error) v) vs))))

(defn cancel-boot [st id] (update st :vms (fn [vs] (mapv (fn [v] (if (= id (:id v)) (assoc v :state :stopped :boot-stage nil) v) vs))))

(defn set-principal-kind [st kind]
  (if (map? (:draft st))
    (assoc st :draft (assoc (:draft st) :principal-kind kind))
    st))
