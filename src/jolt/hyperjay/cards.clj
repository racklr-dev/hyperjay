(ns jolt.hyperjay.cards
  "The card catalogue: profile-id -> boot recipe. A card is a profile plus an
  image; :opts is handed to the backend's start, :finish runs once the VM is up."
  (:require [jolt.microvm.desktop :as desktop]))

(def default-image "alpine:3.20")

(def profiles
  "The boot profiles: what runs once the VM is up."
  {:desktop-x11
   {:name "X11 desktop"
    :desc "Alpine X11 (Xorg modesetting + openbox + xterm) on the virtio-gpu scanout"
    :packages (desktop/profile :x11)
    :opts {:memory-mib 1024 :cpus 2 :display true :keyboard true :mouse true}
    :finish desktop/start-x11!}
   :desktop-wayland
   {:name "Wayland desktop"
    :desc "Alpine Wayland (sway + wlroots DRM backend + foot) on the virtio-gpu scanout"
    :packages (desktop/profile :wayland)
    :opts {:memory-mib 1024 :cpus 2 :display true :keyboard true :mouse true}
    :finish desktop/start-wayland!}
   :single-app
   {:name "Single X11 app"
    :desc "One xterm from the sandbox onto the host display over ssh -X"
    :packages ["xterm" "xauth" "font-noto" "font-misc-misc"]
    :opts {:memory-mib 512 :x11? true}
    :finish nil}
   :xfce
   {:name "XFCE4 desktop"
    :desc "Alpine XFCE4 on the virtio-gpu scanout; host mouse/keyboard drive it via virtio-input"
    :packages (desktop/profile :xfce)
    :opts {:memory-mib 2048 :cpus 2 :display true :keyboard true :mouse true}
    :finish desktop/start-xfce!}})

(def easy-images
  "Ten small, easy-to-use OCI images for the registry wizard."
  ["alpine:3.20" "busybox:latest" "debian:bookworm-slim" "ubuntu:24.04"
   "python:3.12-alpine" "node:20-alpine" "golang:1.23-alpine" "nginx:alpine"
   "redis:7-alpine" "postgres:16-alpine"])

(defn make-card
  "Build a card from a profile id and an image reference."
  ([profile-id] (make-card profile-id default-image))
  ([profile-id image]
   (let [p (get profiles profile-id)]
     (when-not p
       (throw (ex-info "unknown profile" {:profile profile-id
                                          :known (keys profiles)})))
     {:id profile-id
      :name (str (:name p) (when (not= image default-image) (str " · " image)))
      :desc (str image " — " (:desc p))
      :recipe {:card-id profile-id :image image}
      :opts (merge {:image image :packages (:packages p)} (:opts p))
      :finish (:finish p)})))

(def cards
  "The card catalogue: card-id -> card (the static rack, all on the default image)."
  (into {} (map (fn [[k p]] [k (make-card k)])) profiles))

(defn card-ids [] (keys cards))
(defn card-by-id [id] (get cards id))
(defn recipe->card [{:keys [card-id image]}]
  (make-card card-id (or image default-image)))
