(ns hyperjay.wire-frames.wasm
  "Emit a C app from the same wire-frame tree so CUI's WebAssembly pipeline
  (../CUI/web/tools/build.sh app) renders the identical UI in the browser.
  Run: jolt run -m hyperjay.wire-frames.wasm [out.c]"
  (:require [glimmer-cui.tags :as tags]
            [hyperjay.wire-frames.app :as app]
            [clojure.string :as str]))

(defonce gen (atom 0))

(defn- cstr [s] (str "\"" (str/escape (str s) {\" "\\\"" \\ "\\\\"}) "\""))

(defn- cconst [v]
  (let [n (name v)]
    (or (get {:primary "CUI_BUTTON_PRIMARY" :ghost "CUI_BUTTON_GHOST" :danger "CUI_BUTTON_DANGER"
              :outline "CUI_BUTTON_OUTLINE" :secondary "CUI_BUTTON_SECONDARY"
              :center "CUI_ALIGN_CENTER" :start "CUI_ALIGN_START" :end "CUI_ALIGN_END"
              :stretch "CUI_ALIGN_STRETCH"
              :success "CUI_TAG_SUCCESS" :warning "CUI_TAG_WARNING" :info "CUI_TAG_INFO"
              :pending "CUI_TAG_PENDING" :failed "CUI_TAG_FAILED" :error "CUI_TAG_ERROR"
              :busy "CUI_TAG_BUSY" (keyword "in-progress") "CUI_TAG_PROGRESS"}
          v)
        (str "CUI_ICON_" (str/upper-case (str/replace n "-" "_"))))))

(defn- cval [v]
  (cond
    (fn? v) "NULL"
    (vector? v) "NULL"
    (string? v) (cstr v)
    (boolean? v) (if v "true" "false")
    (keyword? v) (cconst v)
    (integer? v) (str v)
    (float? v) (str v "f")
    :else (cstr v)))

(defn- kv [m f] (str/join ", " (map (fn [e] (f (nth e 0) (nth e 1))) m)))

(defn- prop-c [k v] (str "." (str/replace (name k) "-" "_") " = " (cval v)))

(defn- leaf-args [e props n]
  (str/join ", "
    (cons "ui"
      (map (fn [a]
             (let [kind (nth a 0) nm (nth a 1) sp (when (> (count a) 2) (nth a 2))]
               (case kind
                 :str (cstr (str (get props nm "")))
                 :opts (str "&o" n)
                 :val (cval (get props nm))
                 :cell (cval (get props nm 0))
                 :buf (str "b" n ", sizeof b" n)
                 :strs (str "s" n ", (int)(sizeof s" n " / sizeof *s" n ")")
                 :vec (str "(" (name (second sp)) "[]){" (str/join ", " (map (fn [e] (str "{ " (kv e prop-c) " }")) (get props nm []))) "}, " (count (get props nm [])))
                 (cstr ""))))
           (:args e)))))

(defn- leaf-decls [e props n]
  (str/join ""
    (keep (fn [a]
            (let [kind (nth a 0) nm (nth a 1)]
              (case kind
                :buf (str "    static char b" n "[512] = " (cstr (str (get props nm ""))) ";\n")
                :strs (str "    static const char *s" n "[] = {" (str/join ", " (map cstr (get props nm []))) "};\n")
                nil)))
          (:args e))))

(defn- opts-arg-of [e] (some (fn [a] (when (= :opts (first a)) a)) (:args e)))

(defn- decl-of [e props n]
  (when-let [oa (opts-arg-of e)]
    (let [pos (set (keep (fn [a] (nth a 1)) (:args e)))]
      (str "    " (name (second oa)) " o" n " = {0};\n"
           (str/join "\n"
             (map (fn [pe] (str "    o" n "." (str/replace (name (nth pe 0)) "-" "_") " = " (cval (nth pe 1)) ";"))
               (remove (fn [pe] (or (= :test-id (nth pe 0)) (contains? pos (nth pe 0)) (fn? (nth pe 1)))) props))
           ) "\n"))))

(defn- fnm-of [e] (when-let [p (str/index-of (:c e) "(")] (last (str/split (subs (:c e) 0 p) #"\s+"))))

(def ^:private click-handlers
  "test-id -> C body run when the control reports a click (cui_button_ex
  returns true on click; the emitter turns that into a state mutation)."
  {:wiz-next      "if (wiz_step < 6) wiz_step++;"
   :wiz-back      "if (wiz_step > 0) wiz_step--;"
   :wiz-cancel    "wiz_step = 0; screen = 0;"
   :wizard-create (str "screen = " (hash "display") ";")
   :new-vm        (str "screen = " (hash "create-vm") "; g_dbg_screen = screen;")})

(def ^:private render-when
  "test-id -> C condition guarding emission, so a button that only exists on
  one wizard step is absent from the tree otherwise."
  {:wiz-next "wiz_step < 6" :wizard-create "wiz_step == 6"})

(defn- emit-node [n ind]
  (let [pad (apply str (repeat ind " "))
        [tag props & kids] n
        e (get (merge @#'tags/containers @#'tags/leaves {:confirm-button (get @#'tags/leaves :button)}) tag)
        gi (swap! gen inc)
        opts-arg (opts-arg-of e)
        decl (decl-of e props gi)
        fnm (fnm-of e)]
    (cond
      (nil? e) (str pad "// unknown tag " tag "\n")
      (:begin e)
      (str decl
        pad fnm "(ui"
        (str/join "" (map (fn [a] (when (= :str (nth a 0)) (str ", " (cstr (str (get props (nth a 1) "")))))) (:args e)))
        (when opts-arg (str ", &o" gi)) ");\n"
        (str/join "" (map (fn [k] (when (vector? k) (emit-node k (inc ind)))) kids))
        (when-let [en (:end e)]
          (str pad (let [nm (.getName (class en)) q (.lastIndexOf nm "$")] (str (when (neg? q) nm (subs nm (inc q)))) "(ui);\n"))))
      :else
      (str decl
      (let [tid (:test-id props)
            body (get click-handlers tid)
            guard (get render-when tid)
            call (str fnm "(" (leaf-args e props gi) ")")
            line (if body (str "if (" call ") { " body " }") call)]
        (str pad
          (when tid (str pad "cui_semantics_test_id(ui, \"" (name tid) "\");\n"))
          (leaf-decls e props gi)
          (if guard
            (str pad "if (" guard ") {\n" pad "  " line ";\n" pad "}\n")
            (str pad line ";\n"))))))))
(def screens [:fleet-home :create-vm])

(defn- screen-fn [s] (when-let [v (ns-resolve 'hyperjay.wire-frames.app (symbol (name s)))] (var-get v)))

(defn -main [& [out]]
  (let [out (or out "target/wf_web/hyperjay.c")
        body (str/join "\n"
               (map (fn [s]
                      (when-let [f (screen-fn s)]
                        (str "  case " (hash (name s)) ": /* " (name s) " */\n"
                             (try (emit-node (f) 4)
                                  (catch Exception ex (str "// err " ex)))
                             "    break;")))
                    screens))]
    (spit out (str "// generated by hyperjay.wire-frames.wasm - do not edit V8\n"
                   "#include <cui/cui.h>\n#include <cui/cui_app.h>\n#include <cui/cui_accessibility.h>\n#include <stdio.h>\nextern int g_dbg_screen;\nstatic int screen = -773793470;\nstatic int wiz_step = 0;\n"
                   "static void frame(cui_ctx * ui, void * user) {\n  static int served = 0;\n  (void) served;\n  switch (screen) {\n" body "\n  }\n}\n"
                   "int main(void) { return cui_app_run(&(cui_app_desc){ .title = \"Hyperjay\", .width = 1280, .height = 800, .theme = CUI_THEME_DARK }, frame, NULL); }\n"))
    (println "wrote" out)))
