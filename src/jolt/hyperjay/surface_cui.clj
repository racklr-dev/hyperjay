;; surface-cui — the glimmer-cui backend for jolt.hyperjay.surface. The framebuffer
;; is EMBEDDED (CUI has no per-warp top-level windows): :framebuffer returns a
;; :cui/immediate pane that polls the frame file, uploads the RGBA as a
;; cui_texture and draws it each frame. Input mapping is a later slice.
(ns jolt.hyperjay.surface-cui
  (:require [jolt.hyperjay.surface :as surface]
            [jolt.hyperjay.vm :as loom]
            [jolt.framebuffer :as fb]
            [jolt.fs :as fs]
            [cui.raw :as raw]
            [jolt.ffi :as ffi]))

(defn- read-frame [warp-id]
  (when-let [path (get-in @loom/warp [warp-id :display :display-path])]
    (try (fb/frame-file-bytes->frame (fs/read-all-bytes path))
         (catch Exception _ nil))))

(defn- framebuffer-render [warp-id]
  "The :cui/immediate render fn: read the latest frame, create a texture from its
  RGBA, draw it, destroy it. Re-created per frame — CUI copies on create and has
  no update path, so this is the correct (if heavy) first cut."
  (fn [ui]
    (when-let [{:keys [width height bytes]} (read-frame warp-id)]
      (let [n (alength bytes)
            ptr (ffi/alloc n)]
        (ffi/write-array ptr bytes)
        (let [tex (raw/cui_image_create ui (int width) (int height) ptr)]
          (when-not (ffi/null? tex)
            (raw/cui_image_ex ui tex ffi/null)
            (raw/cui_image_destroy ui tex)))
        (ffi/free ptr)))))

(defn install! []
  (surface/install!
    {:window-open?   (fn [_id] false)     ; no per-warp top-level windows
     :raise!         (fn [_id] nil)
     :ensure-syncing! (fn [] nil)
     :close-all!     (fn [] nil)
     :copy!          (fn [_s] nil)
     :silence!       (fn [] nil)
     :modal-open!    (fn [_opts] nil)     ; wizard dialog: a later slice (CUI :dialog)
     :modal-close!   (fn [_h] nil)
     :mount-fb!      (fn [_warp-id] nil)  ; no separate window; embedded via :framebuffer
     :close-fb!      (fn [_warp-id] nil)
     :send-input!    (fn [_warp-id _ev] nil)
     :framebuffer    (fn [warp-id _entry]
                       [:cui/immediate {:render (framebuffer-render warp-id)}])}))