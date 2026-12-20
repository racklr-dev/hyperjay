(require '[clojure.java.shell :refer [sh]])
(doseq [[label args] [["git-log" ["git" "log" "--oneline" "-15"]]
                      ["git-tags" ["git" "tag" "-l" "--sort=-v:refname"]]
                      ["git-status" ["git" "status" "--short"]]
                      ["ls-spec" ["ls" "-la" "spec/wire-frames"]]
                      ["ls-src" ["ls" "-laR" "src/jolt/hyperjay"]]
                      ["ls-test" ["ls" "-laR" "test"]]
                      ["deps" ["cat" "deps.edn"]]]]
  (println "=== " label " ===")
  (let [{:keys [out err exit]} (apply sh args)]
    (println out) (when (seq err) (println "ERR:" err)) (println "exit" exit)))