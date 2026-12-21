(ns hyperjay.wire-frames.image-ref
  "Pure OCI reference helpers for the Create VM image picker.
   Total functions over strings; no I/O, no atoms."
  (:require [clojure.string :as str]))

(defn split-ref
  "Parse an OCI reference into {:registry :repo :tag :digest}.
   Defaults registry docker.io, tag \"latest\", digest nil."
  [ref]
  (let [s (str ref)
        [before-digest digest] (if-let [i (str/index-of s "@")]
                                 [(subs s 0 i) (subs s (inc i))]
                                 [s nil])
        last-slash (str/last-index-of before-digest "/")
        last-colon (str/last-index-of before-digest ":")
        has-tag?   (and last-colon (or (nil? last-slash) (> last-colon last-slash)))
        [name-part tag] (if has-tag?
                          [(subs before-digest 0 last-colon)
                           (subs before-digest (inc last-colon))]
                          [before-digest nil])
        [registry repo] (if-let [i (str/index-of name-part "/")]
                          (let [head (subs name-part 0 i)
                                tail (subs name-part (inc i))]
                            (if (or (str/includes? head ".")
                                    (str/includes? head ":")
                                    (= head "localhost"))
                              [head tail]
                              ["docker.io" name-part]))
                          ["docker.io" name-part])
        repo (if (and (= registry "docker.io")
                      (not (str/includes? repo "/")))
               (str "library/" repo)
               repo)]
    {:registry registry :repo repo :tag (or tag "latest") :digest digest}))

(defn compose-ref [{:keys [registry repo tag digest]}]
  (let [prefix (if (or (nil? registry) (= "docker.io" registry))
                 (if (str/starts-with? (str repo) "library/")
                   (subs (str repo) 8)
                   (str repo))
                 (str registry "/" repo))]
    (str prefix (when tag (str ":" tag)) (when digest (str "@" digest)))))

(defn valid-ref? [s]
  (boolean (and (seq (str s))
                (re-matches #"^[A-Za-z0-9][A-Za-z0-9._/:@-]*$" (str s)))))

(defn mutable-tag? [ref] (nil? (:digest (split-ref ref))))

(defn ref->os [ref]
  (let [s (str/lower-case (str ref))]
    (cond (str/blank? s) :unknown
          (str/includes? s "windows") :windows
          (str/includes? s "macos") :macos
          :else :linux)))

(defn replace-tag [ref new-tag]
  (compose-ref (assoc (split-ref ref) :tag new-tag :digest nil)))

(defn with-digest [ref digest]
  (compose-ref (assoc (split-ref ref) :digest digest)))
