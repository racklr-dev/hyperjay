;; jolt.hyperjay.wire-frames-spec — writ laws over the wire-frames pure data
;; layer. The screens and stub-vm both render from these fns, so a law that
;; breaks here is a regression on every screen that reads it.
(ns jolt.hyperjay.wire-frames-spec
  (:require [writ.spec :refer [spec ann law]]
            [hyperjay.wire-frames.pure :as p]))

(spec hyperjay.wire-frames.pure {:require :tested})

(ann start [(Map Keyword Any) String -> (Map Keyword Any)])
(ann stop [(Map Keyword Any) String -> (Map Keyword Any)])
(ann delete [(Map Keyword Any) String -> (Map Keyword Any)])
(ann tail [(Map Keyword Any) Nat -> (Vec Any)])
(ann snapshots-for [(Map Keyword Any) String -> (Vec Any)])
(ann devices-for [(Map Keyword Any) String -> (Vec Any)])
(ann run-sandbox [(Map Keyword Any) Any -> (Map Keyword Any)])
(ann cancel-sandbox [(Map Keyword Any) String -> (Map Keyword Any)])
(ann rerun-sandbox [(Map Keyword Any) String -> (Map Keyword Any)])
(ann create-vm [(Map Keyword Any) String String -> (Map Keyword Any)])
(ann build-flake [(Map Keyword Any) -> (Map Keyword Any)])
(ann add-output [(Map Keyword Any) -> (Map Keyword Any)])
(ann create-token [(Map Keyword Any) Any -> (Map Keyword Any)])
(ann mint-vm-token [(Map Keyword Any) Any -> (Map Keyword Any)])
(ann save-policy [(Map Keyword Any) Any -> (Map Keyword Any)])
(ann duplicate-policy [(Map Keyword Any) Any -> (Map Keyword Any)])
(ann revoke-token [(Map Keyword Any) String -> (Map Keyword Any)])
(ann device-toggle [(Map Keyword Any) String -> (Map Keyword Any)])
(ann send-key [(Map Keyword Any) String String -> (Map Keyword Any)])
(ann set-validation-mode [(Map Keyword Any) Any -> (Map Keyword Any)])
(ann set-principal-kind [(Map Keyword Any) Any -> (Map Keyword Any)])
(ann oci-ref? [String -> Any])
(ann set-manual-ref [(Map Keyword Any) String -> (Map Keyword Any)])
(ann select-local-image [(Map Keyword Any) String -> (Map Keyword Any)])
(ann pin-digest [(Map Keyword Any) String -> (Map Keyword Any)])
(ann valid-step? [(Map Keyword Any) -> Any])
(ann image-blocking-error [(Map Keyword Any) -> Any])
(ann boot-advance [(Map Keyword Any) String -> (Map Keyword Any)])
(ann boot-fail [(Map Keyword Any) String -> (Map Keyword Any)])
(ann cancel-boot [(Map Keyword Any) String -> (Map Keyword Any)])


(law start-preserves-the-fleet
  (forall [st (Map Keyword Any), id String]
    (or (not (vector? (:vms st)))
        (= (count (:vms st)) (count (:vms (p/start st id)))))))

(law start-makes-running
  (forall [st (Map Keyword Any), id String]
    (or (not (vector? (:vms st)))
        (let [v (first (filter #(= id (:id %)) (:vms (p/start st id))))]
          (or (nil? v) (= :running (:state v)))))))

(law stop-stops-and-clears-ip
  (forall [st (Map Keyword Any), id String]
    (or (not (vector? (:vms st)))
        (every? #(or (not= id (:id %)) (and (= :stopped (:state %)) (nil? (:ip %))))
                (:vms (p/stop st id))))))

(law delete-removes-the-vm
  (forall [st (Map Keyword Any), id String]
    (or (not (vector? (:vms st)))
        (not (some #(= id (:id %)) (:vms (p/delete st id)))))))

(law tail-is-bounded
  (forall [st (Map Keyword Any), n Nat]
    (or (not (vector? (:logs st))) (<= (count (p/tail st n)) n))))

(law tail-is-newest-first
  (forall [st (Map Keyword Any)]
    (or (not (vector? (:logs st)))
        (let [t (p/tail st 1)]
          (or (empty? t) (= (:msg (first t)) (:msg (last (:logs st)))))))))

(law snapshots-filtered-by-vm
  (forall [st (Map Keyword Any), id String]
    (or (not (vector? (:snapshots st)))
        (every? #(= id (:vm-id %)) (p/snapshots-for st id)))))

(law devices-filtered-by-vm
  (forall [st (Map Keyword Any), id String]
    (or (not (vector? (:devices st)))
        (every? #(= id (:vm-id %)) (p/devices-for st id)))))
