;; surface-cui — the glimmer-cui backend for jolt.hyperjay.surface. For now the
;; framebuffer is a placeholder (no cui_texture upload yet — that is the next
;; slice); the window lifecycle is a no-op because CUI shows one window, so the
;; bench embeds content instead of opening top-level windows.
(ns jolt.hyperjay.surface-cui)

(defn install! []
  (jolt.hyperjay.surface/install!
    {:window-open? (fn [_id] false)     ; no per-warp top-level windows
     :raise!       (fn [_id] nil)
     :ensure-syncing! (fn [] nil)
     :close-all!   (fn [] nil)
     :copy!        (fn [_s] nil)
     :silence!     (fn [] nil)
     :modal-open!  (fn [_opts] nil)     ; wizard dialog: a later slice (CUI :dialog)
     :modal-close! (fn [_h] nil)
     :mount-fb!    (fn [_warp-id] nil)  ; framebuffer texture: a later slice
     :close-fb!    (fn [_warp-id] nil)
     :send-input!  (fn [_warp-id _ev] nil)}))