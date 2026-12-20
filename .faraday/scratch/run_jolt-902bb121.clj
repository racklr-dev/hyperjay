(require '[clojure.java.shell :refer [sh]])
(doseq [[label args] [["ls-src2" ["ls" "-laR" "src/jolt/hyperjay" "test"]]
                      ["deps" ["cat" "deps.edn"]]
                      ["hyperjay-clj" ["cat" "src/jolt/hyperjay.clj"]]
                      ["v020-files" ["git" "show" "--stat" "--oneline" "v0.2.0"]]
                      ["head-files" ["git" "ls-tree" "-r" "--name-only" "HEAD"]]]]
  (println "=== " label " ===")
  (let [{:keys [out err exit]} (apply sh args)] (println out) (when (seq err) (println "ERR:" err)) (println "exit" exit)))