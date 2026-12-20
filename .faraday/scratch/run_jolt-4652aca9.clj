(require '[clojure.java.shell :refer [sh]])
(doseq [[label args] [["stub" ["cat" "src/hyperjay/wire_frames/stub_vm.clj" "src/hyperjay/wire_frames/pure.clj" "src/hyperjay/wire_frames/main.clj" "src/hyperjay/wire_frames/wasm.clj" "src/hyperjay/wire_frames/shots.clj"]]
                      ["screens" ["cat" "src/hyperjay/wire_frames/screens.clj"]]
                      ["tests" ["cat" "test/jolt/hyperjay/wire_frames_test.clj" "test/jolt/hyperjay/wire_frames_spec.clj"]]
                      ["app-rest" ["sed" "-n" "100,397p" "src/hyperjay/wire_frames/app.clj"]]]]
  (println "=== " label " ===") (let [{:keys [out err]} (apply sh args)] (println out) (when (seq err) (println "ERR:" err))))