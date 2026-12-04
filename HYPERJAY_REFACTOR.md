# hyperjay refactor — native display, UTM-like bench

Status: accepted 2026-11-26. Path B (native display + input; no VNC).

> Decision (jm, 2026-11-27): “Path B is the right one… spin jolt-libretro's
> display into a purpose-built racklr-dev/jolt-* library, cut the vncviewer hack,
> go straight to Path B.” — recorded; M0–M2.3 executed against it.

## Progress (done)

- **M0** — `jolt-framebuffer` extracted (`5c50e7f`): frame map, rgba decode, PPM sink.
- **M1** — `jolt-libkrun` display path (`0bd36cd`): display-backend vtable + `krun_gpu_device_new`, `boot!` `:display`. Headless smoke: alpine boots, PPM sink writes a real frame.
- **M2.1** — `jolt-microvm` `:display` threading (`35de935`): `{:width :height :virgl-flags :path}` → ppm-sink (atomic tmp+rename); `:dri?` chmods DRM; VM record carries `:display`.
- **M2.2** — desktop DRM profiles + root exec, X11 + Wayland E2E proven (Xorg modesetting as root; sway via seatd + `WLR_RENDERER=pixman`; real 640×480 frames). Root via ssh key (`:root?`), not sudo.
- **M2.3** — VNC hack removed; bench draws the guest framebuffer natively (`jolt-framebuffer` `ppm->rgba` `82c9e46`; `display.clj` PPM→GL texture; one `:gl-area`). GL ctx here is GL ES 3.2 → shaders auto-pick 300 es/330 core; canvas proven live. `fit-viewport` letterbox (`07c6dbf`).
- **M3** — `jolt.libkrun.input` (`52e60af`): input vtable + eventfd FIFO keyboard; `boot!` `:keyboard?`; `send-key!`/`send-event!`. VM e2e proven (guest evdev reads back exact events). jolt-microvm threads keys file→runner (`07eadaa`); hyperjay root-window key controller, Linux keycode = GTK hwkeycode − 8 (`65b64c8`).
- **M4 slice 1** — three-pane bench (sidebar/content/inspector), `library.edn` persistence, single `focus` atom. Headless smoke + Xvfb mount proven.
- **M4 slice 2** — any-docker-tag wizard: free-text image entry, `image-ref`/`with-tag` (clean registry/repo/tag via `jolt.oci/parse-ref`), Browse-tags for the typed repo, `weave!` hands image verbatim to `make-card`. Smoke test green headlessly.
- **M4.3** — windowed modal wizard: the registry wizard opens as a real GtkWindow modal to + transient for the main window (not sidebar-embedded). `gtkx/modal-open!`/`modal-close!` (gtk_window_set_modal + set_transient_for + destroy FFI, bound in hyperjay's gtkx — no glimmer-gtk fork) mount/unmount the pane via glimmer's public `mount`/`unmount!`; `:on-click-root` signal hands the opener button's root window as the transient parent; `weave!`/Cancel dismiss. PROVEN: wizard_smoke + snapshot_smoke headless, modal_mount + bench_mount under Xvfb.
- **M4.4** — top-level GL window per warp: the embedded bench :gl-area is gone; each running display warp opens its own native GtkWindow (display-window.clj) whose :gl-area is wired to that warp id (display/canvas-handlers), driven by a watch on loom/warp that syncs windows onto the GTK main loop. Bench content pane now points at the detached window. PROVEN: window_mount under Xvfb (open → GL realize → close), bench_mount + modal_mount + wizard_smoke + snapshot_smoke still green.
- **any-docker-tag seed (jolt-microvm)** — see Image support below: `ensure-base!` dispatches on the image's package manager; `debian:12-slim` start! proven end-to-end. Tests: any_tag_test, apt_seed_test, debian_boot_test.

## Image support — any docker tag (implemented 2026-11-28)

jolt-microvm boots any OCI image:tag — no alpine default: `rootfs/base!` pulls any ref via `jolt.oci/pull-image`+`parse-ref`; the exec path boots any image that carries the executable. SSH auto-seed is package-manager-agnostic: `ensure-base!` detects the image's manager (:apk/:apt/:dnf/:yum) and seeds sshd + :packages accordingly (apk → apk path; debian/ubuntu → chrooted apt-get with bind-mounted /dev + proc/sysfs, public resolv.conf, policy-rc.d, chown-back; fedora/rhel → dnf --installroot). PROVEN: debian:12-slim start! → apt-seeds openssh-server → boots → ssh exec + workspace green. `sshd-exec-command` made portable (mkdir -p /run /tmp /var/empty first — debian lacks it; UsePAM=no PasswordAuthentication=no UseDNS=no — debian's UsePAM closes the conn post-keyauth without systemd). GUI profiles still apk-install → alpine family today; dnf/yum written but untested. No-manager images must ship sshd (clear error).

## Open work (the busted bits)

1. **Scanout content is black (libkrun-level)**: frame_e2e proves the WRITE+READ seam works — the PPM is written, decodes, and is the right size — but the presented pixels are all zero at BOTH 1280×720 and 640×480. Guest-side Xorg is fine: /dev/dri/card0+renderD128 exist, modesetting is on card0 (Depth 24, screen 338×190mm). So the guest→host virtio-gpu scanout transfer is delivering an empty buffer. Disproven: `:virgl-flags 0` does NOT fix it — 0 crashes the boot (DHCP timeout; A/B probe: v0=FAIL v1=OK true=OK). Next: read libkrun's virtio-gpu worker path and the krunfw DRM driver; check configure_scanout format and whether the guest attaches backing to the scanout resource.
2. **Resize/scaling broken**: the display window's canvas passes no `:on-resize` handler (glimmer-gl supports it); `render!` re-fits each frame but there's no deterministic test under a WM.
3. **Test rig: glimmer-cui = “jolt-cui”.** Headless driver `glimmer-cui.headless`: `(h/open) (h/mount!) (h/step!) (h/click! (gc/rect @ref)) (h/drag!) (h/scroll!) (h/type-text!) (h/screenshot!)`; software rasterizer, no display. Proven: 30 tests / 359 assertions green, 6 real PNGs in `target/`. glimmer-cui has NO LICENSE yet — add MIT (matching glimmer; copyright line is jm's call) before porting chrome to it.

## Goal

Cut the external vncviewer + in-guest x11vnc/wayvnc, present the framebuffer natively through libkrun 2.0's virtio-gpu path, then reshape the bench into a UTM-like product (sidebar library, display, inspector, guided creation, snapshots).

## Decisive facts (verified against libkrun main)

- libkrun 2.0 ships native display + input: display = host vtable (`configure_scanout`/`alloc_frame`/`present_frame`, virtio-gpu pixel formats); input = event-provider vtable (`get_ready_efd` + `next_event`).
- Both attach to the MMIO device manager (fs/net/console) per `examples/gui_vm`.
- krunfw x86_64 + aarch64 already have `CONFIG_DRM_VIRTIO_GPU(+KMS)` and `CONFIG_VIRTIO_INPUT` — no kernel rebuild.
- jolt callbacks: `ffi/foreign-callable … :collect-safe` + `ffi/free-callable` (proven by jolt-libretro).
- virgl flags: USE_EGL=1, THREAD_SYNC=2, VENUS=64, NO_VIRGL=128, ASYNC_FENCE_CB=256, RENDER_SERVER=512, DRM=1024. gui_vm uses 835; 2D-only MVP = 0.

## Frame seam (jolt-framebuffer)

`{:width :height :format :stride :bytes}` → `rgba` decode; display-agnostic sinks (PPM, glimmer-gl texture, later GIF).

## Remaining milestones

- ~~**M4.4**~~ done — top-level GL window per warp (one native GtkWindow per warp; see Progress). test/frame_e2e.clj still gates the black-scanout fix (open item #1).
- **M4.5** resize: `:on-resize` handler + deterministic fit test.
- **M4.6** snapshots polish (`stamp!`/`snapshot!`/`restore!` already wired in the inspector).
- **M5** chrome swap to glimmer-cui (after MIT LICENSE): sidebar/inspector/wizard/image-picker/save/snapshots → headless tests + PNG screenshots. Display stays a native GL window, not CUI.

## Order of attack

any-tag wizard (done) → wizard modal (done) → top-level display window + frame assert (done) → resize → snapshots → glimmer-cui chrome swap.

## Repos touched

`racklr-dev/jolt-framebuffer` (M0) · `racklr-dev/jolt-libkrun` (M1/M3) · `jolt-lang/glimmer-gl` (M2) · `racklr-dev/jolt-microvm` (M2 desktop) · `racklr-dev/jolt-oci` (M4 — already has `tags`/`catalog`/`parse-ref`) · `racklr-dev/hyperjay` (M2/M4) · `jolt-lang/glimmer-cui` (M5, after LICENSE).
