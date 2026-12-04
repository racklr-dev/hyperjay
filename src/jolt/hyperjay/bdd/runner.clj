;; hyperjay.bdd.runner — a minimal Gherkin BDD engine. Parses spec/*.feature,
;; matches each step against jolt.hyperjay.bdd.steps/defs (regex -> fn), and reports
;; pass / pending / fail / undefined. No external Cucumber dep — jolt is
;; Clojure-on-Chez, so the ~120 lines live here. Run: jolt run test/bdd/runner.clj spec
;; (or `make spec`). A step fn returns truthy (pass), throws {:pending true} via
;; steps/pending! (pending), or throws otherwise (fail); an unmatched step is
;; undefined.
(ns jolt.hyperjay.bdd.runner
  (:require [clojure.string :as str]
            [clojure.java.io :as io]
            [jolt.hyperjay.bdd.steps :as steps]))

(defn- parse-feature [path]
  (let [lines (str/split-lines (slurp path))]
    (loop [ls lines feature nil scenarios []]
      (if (empty? ls)
        {:file path :feature feature :scenarios scenarios}
        (let [l (first ls)]
          (cond
            (str/starts-with? l "Feature:")
            (recur (rest ls) (str/trim (subs l 8)) scenarios)

            (str/starts-with? l "  Scenario:")
            (recur (rest ls) feature (conj scenarios {:name (str/trim (subs l 11)) :steps []}))

            (re-matches #"\s+(Given|When|Then|And) .+" l)
            (let [[_ kw text] (re-matches #"\s+(Given|When|Then|And) (.+)" l)]
              (recur (rest ls) feature
                     (update scenarios (dec (count scenarios)) update :steps
                             conj {:kw (keyword (str/lower-case kw)) :text (str kw " " text)})))

            :else (recur (rest ls) feature scenarios)))))))

(defn- run-step [text]
  (let [m (some (fn [[pat f]] (when-let [m (re-matches pat text)] [m f])) steps/defs)]
    (cond
      (nil? m) {:status :undefined :text text}
      :else (let [[match f] m groups (if (vector? match) (rest match) [])]
              (try (if (apply f groups) {:status :pass} {:status :fail :error "returned falsey"})
                   (catch clojure.lang.ExceptionInfo e
                     (if (:pending (ex-data e))
                       {:status :pending :error (:msg (ex-data e))}
                       {:status :fail :error (ex-message e)}))
                   (catch Throwable e {:status :fail :error (str e)}))))))

(defn -main [& [dir]]
  (let [dir (or dir "spec")
        features (->> (file-seq (io/file dir))
                      (filter #(str/ends-with? (.getName ^java.io.File %) ".feature"))
                      (sort-by str)
                      (map parse-feature))
        marks {:pass "  ✓" :pending "  -" :fail "  ✗" :undefined "  ?"}]
    (doseq [f features]
      (println (str "Feature: " (:feature f)))
      (doseq [s (:scenarios f)]
        (println (str "  Scenario: " (:name s)))
        (doseq [st (:steps s)]
          (let [r (run-step (:text st))
                label (str "    " (marks (:status r)) " " (:text st))]
            (println label)
            (when (= :fail (:status r)) (println (str "      FAIL: " (:error r))))
            (when (= :pending (:status r)) (println (str "      pending: " (:error r)))))))
      (println))
    (let [counts (->> features
                       (mapcat :scenarios)
                       (mapcat :steps)
                       (map (comp :status run-step :text))
                       frequencies)]
      (println (str "TOTAL: " (:pass counts 0) " pass, " (:pending counts 0) " pending, "
                    (:fail counts 0) " fail, " (:undefined counts 0) " undefined")))))