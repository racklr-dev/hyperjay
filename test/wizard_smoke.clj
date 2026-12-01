;; Headless smoke for the wizard: namespace loads, card recipe round-trip, tag
;; sort, ANY-docker-tag image parsing, and jolt.oci/tags resolving from the
;; direct pin. No GTK mount, no VM boot.
(ns hyperjay.wizard-smoke
  (:require [jolt.oci :as oci]
            [jolt.hyperjay.cards :as cards]
            [jolt.hyperjay.library :as lib]
            [jolt.hyperjay.wizard :as wizard]
            [jolt.hyperjay.vm :as loom]))

;; the new helper resolved from the direct jolt-oci pin
(assert (fn? oci/tags) "jolt.oci/tags did not resolve")
(assert (fn? oci/parse-ref) "jolt.oci/parse-ref did not resolve")

;; static rack keeps its exact ids
(assert (= [:desktop-x11 :desktop-wayland :single-app]
           (vec (cards/card-ids)))
        "static card ids changed")

;; recipe round-trip: a wizard card rebuilds identically (finish fns aside)
(let [c (cards/make-card :desktop-x11 "alpine:3.21")
      r (cards/recipe->card (:recipe c))]
  (assert (= (:id c) (:id r)))
  (assert (= "alpine:3.21" (get-in r [:opts :image])))
  (assert (= (get-in c [:opts :packages]) (get-in r [:opts :packages])))
  (assert (= (:recipe c) (:recipe r))))

;; wizard tag sort: latest, edge, then 3.x descending
(let [sorted (->> ["3.20" "2.6" "latest" "3.21" "edge" "3.19"]
                  (sort-by wizard/tag-rank)
                  vec)]
  (assert (= ["latest" "edge" "3.21" "3.20" "3.19" "2.6"] sorted)
          (str "unexpected sort: " sorted)))

;; ANY docker tag: image-ref parses registry/repo/tag cleanly (not alpine-only)
(assert (= {:registry "docker.io" :repo "library/alpine" :tag "3.20"}
           (wizard/image-ref "alpine:3.20")))
(assert (= {:registry "docker.io" :repo "library/debian" :tag "12"}
           (wizard/image-ref "debian:12")))
(assert (= {:registry "ghcr.io" :repo "org/img" :tag "v1"}
           (wizard/image-ref "ghcr.io/org/img:v1")))
(assert (= {:registry "docker.io" :repo "library/ubuntu" :tag "latest"}
           (wizard/image-ref "ubuntu")))

;; with-tag keeps registry/repo and swaps only the tag
(assert (= "alpine:3.21" (wizard/with-tag "alpine:3.20" "3.21")))
(assert (= "ghcr.io/org/img:v2" (wizard/with-tag "ghcr.io/org/img:v1" "v2")))

;; tag list filter + cap (the "laggy registry" fix): pure + testable
(assert (= ["3.20" "3.21" "3.19"]
           (vec (wizard/matching-tags ["3.20" "3.21" "3.19" "latest"] "3."))))
(assert (= ["3.20" "3.21" "3.19" "latest"]
           (vec (wizard/matching-tags ["3.20" "3.21" "3.19" "latest"] ""))))
(assert (= [] (vec (wizard/matching-tags ["3.20" "latest"] "zzz"))))
(let [tags (mapv #(str "t" %) (range 100))]
  (assert (= 40 (count (wizard/visible-tags tags "" false))))
  (assert (= 100 (count (wizard/visible-tags tags "" true))))
  (assert (= 5 (count (wizard/visible-tags (mapv #(str "t" %) (range 5)) "" false)))))

;; any-tag card: a non-alpine image flows through make-card verbatim
(let [c (cards/make-card :desktop-x11 "debian:12")]
  (assert (= "debian:12" (get-in c [:opts :image]))
          "non-alpine image did not flow through make-card"))

;; wizard-pane renders hiccup without touching GTK
(assert (vector? (wizard/wizard-pane)) "wizard-pane did not render hiccup")

;; M4.3 windowed modal: the dialog body renders hiccup (pane + Cancel), and the
;; modal open/close entry points are wired. (open-modal!/close-modal! touch GTK,
;; so they are only checked for existence here, not called headlessly.)
(assert (vector? (wizard/wizard-dialog)) "wizard-dialog did not render hiccup")
(assert (fn? wizard/open-modal!) "open-modal! missing")
(assert (fn? wizard/close-modal!) "close-modal! missing")

;; library round-trip: save a recipe, read it back, then clean up
(let [tmp "/tmp/hyperjay-smoke-library.edn"]
  (with-redefs [lib/library-path (constantly tmp)]
    (reset! lib/saved [])
    (lib/save! "my alpine 3.21 X11" {:card-id :desktop-x11 :image "alpine:3.21"})
    (let [entry (first @lib/saved)]
      (assert (= "my alpine 3.21 X11" (:name entry)))
      (assert (= {:card-id :desktop-x11 :image "alpine:3.21"} (:recipe entry))))))

(println "wizard smoke: ns load + recipe round-trip + tag sort + any-tag + library OK")
