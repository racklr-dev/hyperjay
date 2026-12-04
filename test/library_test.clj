;; TDD for the saved-warp library (catalogue section 4.5): upsert + newest-first,
;; blank-name no-op, remove, legacy-shape migration, corrupt/missing -> [], and
;; the atomic write (no .tmp left behind). No GTK, no VM boot.
;;
;;   cd /home/jm/projects/jolt/hyperjay
;;   jolt run test/library_test.clj
(ns hyperjay.library-test
  (:require [jolt.hyperjay.library :as lib]
            [jolt.fs :as fs]
            [clojure.edn :as edn]))

(defn check! [label ok detail]
  (when-not ok
    (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

(def read-lib @(resolve 'jolt.hyperjay.library/read-library))

;; --- save!/remove! (upsert, newest-first, blank no-op, persistence) ----------
(let [tmp "/tmp/hyperjay-lib-test.edn"]
  (fs/delete-if-exists (fs/path tmp))
  (with-redefs [lib/library-path (constantly (fs/path tmp))]
    (reset! lib/saved [])

    ;; blank name is a no-op
    (lib/save! "" {:card-id :desktop-x11 :image "alpine:3.20"})
    (check! "blank name is a no-op" (= [] @lib/saved) @lib/saved)

    ;; two saves -> newest first
    (lib/save! "a" {:card-id :desktop-x11 :image "alpine:3.20"})
    (lib/save! "b" {:card-id :desktop-wayland :image "alpine:3.21"})
    (check! "newest-first" (= ["b" "a"] (mapv :name @lib/saved)) (mapv :name @lib/saved))

    ;; re-save "a" upserts (moves to front, replaces recipe)
    (lib/save! "a" {:card-id :desktop-x11 :image "alpine:3.22"})
    (check! "upsert moves to front" (= ["a" "b"] (mapv :name @lib/saved)) (mapv :name @lib/saved))
    (check! "upsert replaces recipe"
            (= "alpine:3.22" (get-in (first @lib/saved) [:recipe :image]))
            (first @lib/saved))

    ;; persisted to disk, no .tmp left behind (atomic move consumed it)
    (let [on-disk (edn/read-string (fs/slurp (fs/path tmp)))]
      (check! "persisted to disk (2 entries)" (= 2 (count on-disk)) on-disk)
      (check! "no .tmp left behind" (not (fs/exists? (fs/path (str tmp ".tmp")))) nil))

    ;; remove! drops by name
    (lib/remove! "a")
    (check! "remove! drops by name" (= ["b"] (mapv :name @lib/saved)) (mapv :name @lib/saved))
    (check! "remove! persisted" (= 1 (count (edn/read-string (fs/slurp (fs/path tmp))))) nil))
  (fs/delete-if-exists (fs/path tmp)))

;; --- read-library: legacy {:name :card-id} shape migrates -------------------
(let [tmp "/tmp/hyperjay-lib-migrate.edn"]
  (fs/delete-if-exists (fs/path tmp))
  (fs/spit (fs/path tmp) (pr-str [{:name "legacy" :card-id :desktop-x11}]))
  (with-redefs [lib/library-path (constantly (fs/path tmp))]
    (check! "migration of old {:name :card-id} shape"
            (= [{:name "legacy" :recipe {:card-id :desktop-x11}}] (read-lib))
            (read-lib)))
  (fs/delete-if-exists (fs/path tmp)))

;; --- read-library: corrupt file -> [] ----------------------------------------
(let [tmp "/tmp/hyperjay-lib-corrupt.edn"]
  (fs/delete-if-exists (fs/path tmp))
  (fs/spit (fs/path tmp) "NOT EDN {{{ no")
  (with-redefs [lib/library-path (constantly (fs/path tmp))]
    (check! "corrupt file -> []" (= [] (read-lib)) (read-lib)))
  (fs/delete-if-exists (fs/path tmp)))

;; --- read-library: missing file -> [] ----------------------------------------
(let [tmp "/tmp/hyperjay-lib-missing.edn"]
  (fs/delete-if-exists (fs/path tmp))
  (with-redefs [lib/library-path (constantly (fs/path tmp))]
    (check! "missing file -> []" (= [] (read-lib)) (read-lib))))

(println "library test: ALL PASS")