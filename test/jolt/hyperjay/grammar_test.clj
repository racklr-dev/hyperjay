;; grammar_test — gr-9: parse grammer.md with instaparse (a real BNF parser) and
;; fail on any dangling nonterminal reference or missing required production, so
;; ui.md cannot drift from an undefined production.
(ns jolt.hyperjay.grammar-test
  (:require [instaparse.core :as ip]
            [clojure.string :as str]
            [clojure.java.io :as io])
  (:gen-class))

;; A BNF grammar for the production lines of grammer.md.
(def bnf
  (ip/parser
   "grammar    ::= production+
    production ::= '<' name '>' '::=' rhs
    name       ::= #\"\\w+\"
    rhs        ::= alt ('|' alt)*
    alt        ::= item*
    item       ::= group rep? | atom rep?
    group      ::= '(' rhs ')'
    atom       ::= quoted | bare | '<' name '>'
    bare       ::= #\"-?[0-9]+|[A-Za-z_][A-Za-z0-9_]*\"
    quoted     ::= #\"\\x22[^\\x22]*\\x22\"
    rep        ::= #\"[?*+]\""
   :auto-whitespace :standard
   :start :grammar))

(def ^:private required
  ["property_value" "component_state_block" "state_def" "component_variant_block"
   "variant" "length" "catalog_status_property" "config_block" "conditional_statement"
   "loop_statement" "action_binding" "style_block" "block_properties" "event_param"])

(def ^:private terminals
  #{"boolean" "indent" "dedent" "identifier" "number" "quoted_string" "version_number"
    "page_element" "property_name" "text"})

;; collect every :production subtree in an instaparse tree
(defn- productions [x]
  (cond
    (and (vector? x) (= :production (first x))) [x]
    (sequential? x) (mapcat productions x)
    :else []))

;; all :name strings inside a subtree
(defn- name-strings [x]
  (cond
    (and (vector? x) (= :name (first x)) (string? (second x))) [(second x)]
    (sequential? x) (mapcat name-strings x)
    :else []))

(defn- rhs-of [prod] (first (filter #(and (vector? %) (= :rhs (first %))) prod)))

(defn -main [& _]
  (let [src (str/replace (slurp (io/file "grammer.md")) #"(?s)<!--.*?-->" "")
        tree (bnf src)]
    (if (ip/failure? tree)
      (do (println "FAIL grammer.md does not parse:" tree) (System/exit 1))
      (let [prods (productions tree)
            defined (set (mapcat (fn [p] (name-strings (first (filter #(and (vector? %) (= :name (first %))) p)))) prods))
            referenced (set (mapcat name-strings (map rhs-of prods)))
            dangling (remove (fn [r] (or (contains? defined r) (contains? terminals r))) referenced)]
        (println :productions (count prods) :defined (count defined) :referenced (count referenced))
        (let [missing (seq (remove defined required))]
          (when missing (println "FAIL missing required productions:" (sort missing)))
          (when (seq dangling) (println "FAIL dangling references:" (sort dangling)))
          (if (or missing (seq dangling))
            (System/exit 1)
            (do (println "PASS grammar parses and has no dangling references") (System/exit 0))))))))
