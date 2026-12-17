1. Catalog: UTM UI components
text

catalog:
  id: "utm-ui"
  name: "UTM Virtual Machine Manager"
  version: 1.0.0
  description: "CUI catalog for UTM virtual machine management"
  status: stable

tokens:
  color:
    - vm-running: "#22c55e"
    - vm-stopped: "#6b7280"
    - vm-paused: "#f59e0b"
    - vm-error: "#ef4444"
    - vm-starting: "#3b82f6"
    - surface: "#111827"
    - surface-raised: "#1f2937"
    - text-primary: "#f9fafb"
    - text-muted: "#9ca3af"
    - accent: "#6366f1"
  spacing:
    - page-pad: 24px
    - card-gap: 16px
  radius:
    - card: 12px
    - control: 8px

component:
  name: vm-card
  family: conversation
  description: "A virtual machine entry in the library, showing identity, state, and primary actions"
  named options:
    - name: state
    - name: os
    - name: actions
  properties:
    property:
      name: vmName
      type: string
      required: true
    property:
      name: state
      type: string
      enum: "stopped", "starting", "running", "paused", "error"
      default: "stopped"
    property:
      name: os
      type: string
      enum: "windows", "linux", "macos", "other"
    property:
      name: lastStarted
      type: string
    property:
      name: actions
      type: array
  states:
    - stopped (VM is not running)
    - starting (VM is booting)
    - running (VM is active)
    - paused (VM is suspended)
    - error (VM failed to start)
  events:
    - onStart (vmId: string)
    - onStop (vmId: string)
    - onPause (vmId: string)
    - onOpen (vmId: string)
    - onDelete (vmId: string)

component:
  name: state-badge
  family: disclosure
  description: "Small status indicator for a VM state"
  properties:
    property:
      name: state
      type: string
      enum: "stopped", "starting", "running", "paused", "error"
      required: true
  variants:
    - running:
        state: "running"
    - paused:
        state: "paused"

component:
  name: vm-config-form
  family: inputs
  description: "Structured form for virtual machine hardware and behavior settings"
  named options:
    - name: sections
  properties:
    property:
      name: sections
      type: array
      required: true
    property:
      name: architecture
      type: string
      enum: "aarch64", "x86_64", "i386", "arm32", "riscv64", "ppc", "ppc64"
      default: "aarch64"
    property:
      name: cpuCores
      type: number
      default: 2
    property:
      name: memoryMB
      type: number
      default: 2048
    property:
      name: storageGB
      type: number
      default: 8
  events:
    - onChange (field: string, value: any)

component:
  name: snapshot-list
  family: data views
  description: "List of VM snapshots with save, restore, rename, and delete actions"
  properties:
    property:
      name: snapshots
      type: array
      required: true
  events:
    - onSave (vmId: string)
    - onRestore (snapshotId: string)
    - onRename (snapshotId: string)
    - onDelete (snapshotId: string)

component:
  name: snapshot-item
  family: data views
  description: "Single snapshot entry"
  properties:
    property:
      name: snapshotName
      type: string
      required: true
    property:
      name: createdAt
      type: string
      required: true
  events:
    - onRestore (snapshotId: string)
    - onRename (snapshotId: string)
    - onDelete (snapshotId: string)

component:
  name: console-view
  family: canvas
  description: "Display surface for a running VM, supporting GUI, terminal console, and headless presentation"
  named options:
    - name: displayMode
  properties:
    property:
      name: displayMode
      type: string
      enum: "gui", "terminal", "headless"
      default: "gui"
    property:
      name: multipleDisplays
      type: boolean
      default: false
  events:
    - onResize (width: number, height: number)
    - onKeyPress (key: string)

component:
  name: drive-list
  family: data views
  description: "List of disk images attached to a VM"
  properties:
    property:
      name: drives
      type: array
      required: true
  events:
    - onAddDrive
    - onRemoveDrive (driveId: string)

component:
  name: network-mode-select
  family: pickers
  description: "Selects the network mode for a VM"
  properties:
    property:
      name: value
      type: string
      enum: "emulated-vlan", "shared", "host-only", "bridged"
      default: "shared"
  events:
    - onChange (mode: string)

component:
  name: usb-device-list
  family: data views
  description: "USB devices available for passthrough to the VM"
  properties:
    property:
      name: devices
      type: array
      required: true
  events:
    - onAttach (deviceId: string)
    - onDetach (deviceId: string)

component:
  name: sidebar-nav
  family: disclosure
  description: "Primary navigation for the UTM window"
  properties:
    property:
      name: items
      type: array
      required: true
    property:
      name: selected
      type: string
  events:
    - onSelect (item: string)

component:
  name: remote-server-banner
  family: disclosure
  description: "Banner indicating that the VM is being streamed from UTM Server"
  properties:
    property:
      name: serverHost
      type: string
    property:
      name: connected
      type: boolean
      default: false

2. Page: Home / VM Library
text

page Home:
  style:
    - background: "surface"
    - padding: "page-pad"

  create sidebar-nav:
    with:
      items: ["Home", "Gallery", "Server", "Settings"]
      selected: "Home"
    triggers: navigate

  create a page-header:
    with:
      title: "Virtual Machines"
    create:
      button:
        with:
          label: "Create a New Virtual Machine"
          variant: "primary"
        triggers: openCreateVM

  if vmList is empty then:
    create empty-state:
      with:
        heading: "No virtual machines yet"
        description: "Browse the UTM Gallery or create a new VM to get started"
      create:
        button:
          with:
            label: "Browse UTM Gallery"
            variant: "secondary"
          goes to: "/gallery"
        button:
          with:
            label: "Create a New Virtual Machine"
            variant: "primary"
          triggers: openCreateVM
  else:
    for each vm in vmList:
      create vm-card:
        with:
          vmName: vm.name
          state: vm.state
          os: vm.os
          lastStarted: vm.lastStarted
        triggers:
          onStart → startVM(vm.id)
          onStop → stopVM(vm.id)
          onPause → pauseVM(vm.id)
          onOpen → openVM(vm.id)

  layout: "grid of vm-card, 3 columns on desktop, 1 column on mobile"

3. Page: Create a New Virtual Machine
text

page Create VM:
  style:
    - background: "surface"

  create vm-config-form:
    with:
      sections: ["Type", "Operating System", "Hardware", "Storage", "Sharing"]
    triggers:
      onChange → updateDraft

  create section:
    with:
      heading: "Type"
    create:
      button:
        with:
          label: "Virtualize"
          variant: "filled"
          description: "Hardware-accelerated when guest matches host architecture"
        triggers: setType("virtualize")
      button:
        with:
          label: "Emulate"
          variant: "outlined"
          description: "Software emulation for older or foreign architectures"
        triggers: setType("emulate")

  create section:
    with:
      heading: "Operating System"
    create:
      button:
        with:
          label: "Windows"
        triggers: setOS("windows")
      button:
        with:
          label: "Linux"
        triggers: setOS("linux")
      button:
        with:
          label: "macOS"
        triggers: setOS("macos")
      button:
        with:
          label: "Other"
        triggers: setOS("other")

  create section:
    with:
      heading: "Hardware"
    create:
      input:
        with:
          label: "CPU Cores"
          value: draft.cpuCores
        triggers: setCores
      input:
        with:
          label: "Memory (MB)"
          value: draft.memoryMB
        triggers: setMemory

  create section:
    with:
      heading: "Storage"
    create:
      input:
        with:
          label: "Disk Size (GB)"
          value: draft.storageGB
        triggers: setStorage
      checkbox:
        with:
          label: "Dynamic allocation"
          checked: draft.dynamicStorage

  create section:
    with:
      heading: "Shared Directory"
    create:
      button:
        with:
          label: "Choose Folder"
        triggers: chooseSharedFolder
      checkbox:
        with:
          label: "Read-only from guest"
          checked: draft.shareReadOnly

  create a form-actions:
    with:
      alignment: "right"
    create:
      button:
        with:
          label: "Cancel"
          variant: "ghost"
        triggers: cancelCreate
      button:
        with:
          label: "Save"
          variant: "primary"
          disabled: draft.name isEmpty
        triggers: saveVM

4. Page: VM Runtime / Console
text

page VM Detail:
  style:
    - background: "surface"

  create a page-header:
    with:
      title: vm.name
      subtitle: vm.os
    create:
      state-badge:
        with:
          state: vm.state
      toolbar:
        create:
          button:
            with:
              label: "Start"
              variant: "primary"
              disabled: vm.state is "running"
            triggers: startVM(vm.id)
          button:
            with:
              label: "Pause"
              disabled: vm.state is not "running"
            triggers: pauseVM(vm.id)
          button:
            with:
              label: "Stop"
              variant: "danger"
              disabled: vm.state is "stopped"
            triggers: stopVM(vm.id)
          button:
            with:
              label: "Snapshots"
            triggers: openSnapshots(vm.id)
          button:
            with:
              label: "Settings"
            triggers: openSettings(vm.id)
          button:
            with:
              label: "USB Devices"
            triggers: openUSB(vm.id)

  if vm.streamedFromServer then:
    create remote-server-banner:
      with:
        serverHost: vm.serverHost
        connected: true

  create console-view:
    with:
      displayMode: vm.displayMode
      multipleDisplays: vm.multipleDisplays
    triggers:
      onKeyPress → sendKeyToGuest

  create a side-panel:
    with:
      title: "VM Details"
    create:
      snapshot-list:
        with:
          snapshots: vm.snapshots
        triggers:
          onSave → saveSnapshot(vm.id)
          onRestore → restoreSnapshot
          onRename → renameSnapshot
          onDelete → deleteSnapshot
      drive-list:
        with:
          drives: vm.drives
        triggers:
          onAddDrive → addDrive(vm.id)
          onRemoveDrive → removeDrive
      usb-device-list:
        with:
          devices: attachedUSBDevices
        triggers:
          onAttach → attachUSB
          onDetach → detachUSB

  layout: "console-view main area, side-panel 320px on desktop, collapsible on mobile"

5. Page: Snapshots
text

page Snapshots:
  create a page-header:
    with:
      title: "Snapshots for " + vm.name
    create:
      button:
        with:
          label: "Save Snapshot"
          variant: "primary"
        triggers: saveSnapshot(vm.id)

  create snapshot-list:
    with:
      snapshots: vm.snapshots
    triggers:
      onRestore → restoreSnapshot
      onRename → renameSnapshot
      onDelete → deleteSnapshot

  if vm.snapshots is empty then:
    create empty-state:
      with:
        heading: "No snapshots"
        description: "Save a snapshot to capture the current VM state"

6. Page: Settings — System and Network
text

page VM Settings:
  create sidebar-nav:
    with:
      items: ["System", "Network", "Storage", "Sharing", "Display", "Advanced"]
      selected: settingsTab

  if settingsTab is "System" then:
    create section:
      with:
        heading: "Architecture"
      create:
        select:
          with:
            label: "Guest Architecture"
            options: ["aarch64", "x86_64", "i386", "arm32", "riscv64", "ppc", "ppc64"]
            value: vm.architecture
          triggers: setArchitecture

    create section:
      with:
        heading: "CPU and Memory"
      create:
        input:
          with:
            label: "CPU Cores"
            value: vm.cpuCores
          triggers: setCores
        input:
          with:
            label: "Memory (MB)"
            value: vm.memoryMB
          triggers: setMemory
        checkbox:
          with:
            label: "Force multicore when emulating strong-on-weak"
            checked: vm.forceMulticore

  if settingsTab is "Network" then:
    create network-mode-select:
      with:
        value: vm.networkMode
      triggers:
        onChange → setNetworkMode

    if vm.networkMode is "emulated-vlan" then:
      create note:
        with:
          text: "Creates a userspace VLAN isolated to this VM. Recommended for new VMs."
    if vm.networkMode is "shared" then:
      create note:
        with:
          text: "The guest shares a VLAN with the host; host and guest services can see each other."
    if vm.networkMode is "host-only" then:
      create note:
        with:
          text: "WAN traffic is blocked; the guest cannot access the Internet."
    if vm.networkMode is "bridged" then:
      create note:
        with:
          text: "The host creates a layer 2 bridge with the selected interface; intended for advanced users."

    create section:
      with:
        heading: "Advanced Network"
      create:
        checkbox:
          with:
            label: "Isolate guest from host"
            checked: vm.isolateGuest
        input:
          with:
            label: "Guest Network"
            value: vm.guestNetwork
        input:
          with:
            label: "DHCP Start"
            value: vm.dhcpStart
        input:
          with:
            label: "DHCP End"
            value: vm.dhcpEnd

7. Page: UTM Server
text

page Server:
  create a page-header:
    with:
      title: "UTM Server"
      subtitle: "Stream QEMU-backed VMs to remote clients"

  create a toggle:
    with:
      label: "Enable UTM Server"
      checked: server.enabled
    triggers: toggleServer

  if server.enabled then:
    create section:
      with:
        heading: "Connection"
      create:
        text:
          with:
            value: "Clients can connect using UTM Remote on iOS and visionOS."
        input:
          with:
            label: "Server Address"
            value: server.address
            readOnly: true
        button:
          with:
            label: "Copy Address"
            variant: "secondary"
          triggers: copyServerAddress

  if server.enabled is false then:
    create note:
      with:
        text: "Enable UTM Server to allow remote clients to stream VMs from this Mac."

8. Interaction and state rules
text

rules:
  - A VM can be started only from "stopped" or "paused".
  - "Stop" is enabled while the VM is "starting", "running", or "paused".
  - Snapshots are available for both QEMU and Apple VMs; save, restore, rename, and delete are all supported.
  - The console-view display mode is user-selectable between GUI, terminal console, and headless; headless supports multiple displays.
  - USB passthrough actions appear only when a USB device is available and the VM supports it.
  - Network mode changes require the VM to be stopped or are applied at next boot, depending on backend support.
  - Keyboard navigation: Tab moves through toolbar actions, sidebar items, and form controls; Enter activates; Escape closes dialogs.
  - Reduced motion: state-badge transitions and panel expand/collapse animations are disabled when the system requests reduced motion.

9. Notes on grammar fit

    vm-card, snapshot-list, console-view, etc. are catalog components; the page grammar treats them as legal <element_type> values.

    if / else and for each map to <conditional_statement> and <loop_statement>.

    with: blocks map to <block_properties>; triggers: and goes to: map to <action_binding>.

    style: blocks map to <style_block>.

    The catalog uses named options, properties, states, and events, consistent with the extended CUI catalog grammar.
