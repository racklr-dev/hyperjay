(ns jolt.hyperjay.create-vm-epic-test
  "Functional test of the 01.A/01.B create-vm epic pseudocode: image-picker
  draft fields + valid-step?/blocking errors (01.A), and the booting-stage
  progression to :running, :error, and cancel->:stopped (01.B)."
  (:require [hyperjay.wire-frames.pure :as p]))

(defn -main [& _]
  ;; 01.A: manual ref validation + blocking error
  (let [st0 {}
        st1 (p/set-manual-ref st0 "alpine:latest")]
    (assert (:manual-ref-valid? st1) "valid ref rejected")
    (assert (nil? (p/image-blocking-error (assoc st1 :image "alpine:latest"))) "valid image blocked")
    (let [st2 (p/set-manual-ref st0 "bad ref!")]
      (assert (not (:manual-ref-valid? st2)) "invalid ref accepted")
      (assert (= "Manual reference is invalid" (p/image-blocking-error (assoc st2 :image "x"))) "missing blocking error"))
    ;; select-local sets pull-policy :never + pulled
    (let [st3 (p/select-local-image st0 "local:img")]
      (assert (= :never (:pull-policy st3)) "local image not :never")
      (assert (= :pulled (:pull-state st3)) "local image not :pulled"))
    ;; pin-digest rewrites ref
    (assert (= "alpine:latest@sha256:abc" (:image (p/pin-digest {:image "alpine:latest"} "abc"))) "pin-digest wrong")
    ;; valid-step? false without image
    (assert (not (p/valid-step? st0)) "valid-step? true without image")
    ;; 01.B: boot stages advance to :running
    (let [st (assoc {} :vms [{:id "v1" :state :booting :boot-stage :provisioning}])]
      (loop [s st n 0]
        (assert (< n 10) "boot never reached running")
        (let [s2 (p/boot-advance s "v1")]
          (if (= :running (:state (first (:vms s2))))
            (do (assert (nil? (:boot-stage (first (:vms s2)))) "running kept a boot-stage") :ok)
            (recur s2 (inc n))))))
    ;; boot-fail -> :error ; cancel-boot -> :stopped
    (let [st (assoc {} :vms [{:id "v1" :state :booting :boot-stage :xorg}])]
      (assert (= :error (:state (first (:vms (p/boot-fail st "v1"))))) "boot-fail not :error")
      (assert (= :stopped (:state (first (:vms (p/cancel-boot st "v1"))))) "cancel-boot not :stopped"))
  (println :create-vm-epic-ok))

(when *command-line-args* (apply -main *command-line-args*))
(-main)
