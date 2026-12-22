(ns jolt.hyperjay.create-vm-epic-test
  "Functional test of the 01.A/01.B create-vm epic pseudocode."
  (:require [hyperjay.wire-frames.pure :as p]))

(defn -main [& _]
  ;; 01.A
  (let [st1 (p/set-manual-ref {} "alpine:latest")]
    (assert (:manual-ref-valid? st1) "valid ref rejected")
    (assert (nil? (p/image-blocking-error (assoc st1 :image "alpine:latest"))) "valid image blocked"))
  (let [st2 (p/set-manual-ref {} "bad ref!")]
    (assert (not (:manual-ref-valid? st2)) "invalid ref accepted")
    (assert (= "Manual reference is invalid" (p/image-blocking-error (assoc st2 :image "x"))) "missing blocking error"))
  (let [st3 (p/select-local-image {} "local:img")]
    (assert (= :never (:pull-policy st3)) "local not :never")
    (assert (= :pulled (:pull-state st3)) "local not :pulled"))
  (assert (= "alpine:latest@sha256:abc" (:image (p/pin-digest {:image "alpine:latest"} "abc"))) "pin-digest wrong")
  (assert (not (p/valid-step? {})) "valid-step? true without image")
  ;; 01.B: five advances from :provisioning reach :running
  (let [st (assoc {} :vms [{:id "v1" :state :booting :boot-stage :provisioning}])]
    (loop [s st n 0]
      (let [s2 (p/boot-advance s "v1")]
        (cond
          (= :running (:state (first (:vms s2)))) (assert (nil? (:boot-stage (first (:vms s2)))) "running kept stage")
          (< n 8) (recur s2 (inc n))
          :else (assert false "boot never reached running")))))
  (let [st (assoc {} :vms [{:id "v1" :state :booting :boot-stage :xorg}])]
    (assert (= :error (:state (first (:vms (p/boot-fail st "v1"))))) "boot-fail not :error")
    (assert (= :stopped (:state (first (:vms (p/cancel-boot st "v1"))))) "cancel-boot not :stopped"))
  (println :create-vm-epic-ok))

(-main)
