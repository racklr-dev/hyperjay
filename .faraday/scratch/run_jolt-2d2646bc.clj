(require '[clojure.java.shell :refer [sh]])
(doseq [[label args] [["ls-hyperjay" ["ls" "-laR" "src/hyperjay" "src/hyperjay/wire-frames" "test/hyperjay" "test/hyperjay/wire-frames"]]
                      ["git-show-v020" ["git" "show" "--stat" "v0.2.0"]]
                      ["git-ls-head" ["git" "ls-tree" "-r" "--name-only" "HEAD"]]
                      ["git-diff-head" ["git" "diff" "--stat" "HEAD"]]]]
  (println "=== " label " ===")
  (let [{:keys [out err exit]} (apply sh args)] (println out) (when (seq err) (println "ERR:" err)) (println "exit" exit)))