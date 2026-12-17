;; jolt.hyperjay.vm.protocol — IVmBackend: the contract both backends honour.
(ns jolt.hyperjay.vm.protocol)

(defprotocol IVmBackend
  (start! [b spec])
  (stop! [b])
  (pause! [b])
  (resume! [b])
  (scanout! [b ch])
  (send-key! [b k])
  (send-pointer! [b p])
  (snapshot! [b name])
  (state! [b]))
