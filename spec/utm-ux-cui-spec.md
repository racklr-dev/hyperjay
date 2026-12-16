# UTM UX — CUI spec (target for the hyperjay port)

Catalog id `utm-ui`. Tokens: vm-running #22c55e, vm-stopped #6b7280, vm-paused
#f59e0b, vm-error #ef4444, vm-starting #3b82f6; surface #111827, surface-raised
#1f2937; text-primary #f9fafb, text-muted #9ca3af; accent #6366f1. page-pad 24px,
card-gap 16px, radius card 12px / control 8px.

## Components
- vm-card (conversation): vmName (req), state enum stopped/starting/running/
  paused/error, os enum windows/linux/macos/other, lastStarted, actions[].
  Events onStart/onStop/onPause/onOpen/onDelete.
- state-badge (disclosure): state (req); variants running/paused.
- vm-config-form (inputs): sections[], architecture enum aarch64/x86_64/i386/
  arm32/riscv64/ppc/ppc64, cpuCores 2, memoryMB 2048, storageGB 8. onChange.
- snapshot-list / snapshot-item (data views): save/restore/rename/delete.
- console-view (canvas): displayMode gui/terminal/headless, multipleDisplays.
  onResize/onKeyPress.
- drive-list, usb-device-list (data views).
- network-mode-select (pickers): emulated-vlan/shared/host-only/bridged.
- sidebar-nav (disclosure): items[], selected; onSelect.
- remote-server-banner (disclosure).

## Pages
1. Home / VM Library: sidebar-nav [Home,Gallery,Server,Settings]; header
   "Virtual Machines" + primary "Create a New Virtual Machine". Empty state:
   "No virtual machines yet" + Browse Gallery / Create. Else grid of vm-card,
   3 cols desktop / 1 mobile.
2. Create VM: vm-config-form sections Type/OS/Hardware/Storage/Sharing;
   Type = Virtualize (filled) / Emulate (outlined); OS buttons; CPU/Memory/
   Disk inputs; dynamic-allocation + read-only-share checkboxes; Cancel/Save.
3. VM Detail: header name+os, state-badge, toolbar Start/Pause/Stop/
   Snapshots/Settings/USB; remote-server-banner if streamed; console-view main;
   side-panel 320px with snapshot-list/drive-list/usb-device-list.
4. Snapshots: header + Save Snapshot; snapshot-list; empty-state "No snapshots".
5. VM Settings: sidebar System/Network/Storage/Sharing/Display/Advanced;
   System: architecture select, CPU/Memory inputs, force-multicore checkbox;
   Network: network-mode-select + per-mode note + isolate/guest-net/DHCP range.
6. Server: toggle Enable UTM Server; when on: address text + Copy Address;
   when off: note.

## Rules
Start only from stopped/paused; Stop while starting/running/paused; snapshots
for QEMU+Apple VMs; display mode user-selectable; USB only when device present;
network mode change at stop or next boot; Tab/Enter/Escape keyboard nav;
reduced-motion disables badge/panel animations.
