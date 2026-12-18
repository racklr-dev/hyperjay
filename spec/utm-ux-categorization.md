# UTM UX categorization (from spec/utm-ux-debian-install-example)

Target: hyperjay as a pixel-perfect rendition of UTM's VM manager, running on
jolt-microvm + jolt-libkrun (virtio-gpu scanout, virtio-input), same TBDs /
behaviours / writs as UTM source.

## Functionality (what it does)
- F1 VM list sidebar: one row per VM (icon, name, subtitle "QEMU 7.2 ARM VM (alias of virt-7.2) (virt)"), per-row play button.
- F2 Create flow: Start dialog (Virtualize / Emulate; Existing: Open…, Download prebuilt) -> OS dialog (macOS / Windows / Linux / Other) -> Linux dialog (Use Apple Virtualization toggle+note, Boot from kernel image toggle, Ubuntu Install Guide link, Boot ISO Image path + Clear/Browse) -> VM appears selected in sidebar.
- F3 VM detail panel: Status, Architecture (ARM64 aarch64), Machine, Memory, Size, Shared Directory (Browse…), CD/DVD (ISO + checkmark).
- F4 Run window: framebuffer (GNU GRUB / Debian installer) fills the window; toolbar power/pause/back + right icons (display, arrows, battery, help, folder, windows).
- F5 Toolbar: + (create), sidebar toggle, and contextual trash/copy/share/play/settings when a VM is selected.

## Features
- Virtualize vs Emulate; Apple Virtualization experimental toggle; boot from kernel image; ISO image selection; shared directory; CD/DVD mount; UTM Gallery; User Guide; Support.

## UI/UX best practices
- Sidebar selection = full-row blue highlight; subtitle carries machine+alias metadata.
- Modal dialogs: centered, title centered, sections (Preconfigured/Custom), explanatory note under toggles, footer Cancel / Go Back / Continue (Continue primary-blue).
- Welcome grid: 4 rounded cards, icon-over-label.
- Detail list: icon+label left, right-aligned monospace value; CD/DVD row shows ISO + check.
- Run window: framebuffer fills; contextual toolbar.
- Consistent rounded cards, generous spacing, monospace numeric values.

## hyperjay mapping (jolt-microvm/libkrun)
- sidebar+content+inspector = bench; wizard = F2; display_window = F4 (PPM scanout); input = virtio-input (tablet ABS + keyboard).
- TBDs: focus/target for input; guest-side probe to observe input; stretch/fill for full-width.
