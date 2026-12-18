# Fragment 11 — Feedback patterns inventory

```xml
<fragment id="feedback-patterns">
  <meta>
    <purpose>
      Canonical usage rules for every feedback component in the CUI
      kit so the agent stops misusing them. Each pattern lists the
      trigger, the component, and the anti-pattern it replaces.
    </purpose>
    <source-tests>
      components-tooltip-on-every-icon-button,
      components-confirm-button-disabled-until-valid
    </source-tests>
  </meta>

  <pattern name="toast-success">
    <trigger>Short-lived confirmation of completed action</trigger>
    <component tag="toast" tone="success" ttl-ms="2000-4000"/>
    <example>Snapshot created, Settings saved, VM cloned</example>
    <anti-pattern>Replacing a Button label with "Done!" or "Saved!"</anti-pattern>
  </pattern>

  <pattern name="toast-error">
    <trigger>Transient error the user can retry</trigger>
    <component tag="toast" tone="danger" ttl-ms="8000" action="Retry"/>
    <example>Snapshot failed, image search failed</example>
    <anti-pattern>Leaving a Button stuck in "Loading..." on failure</anti-pattern>
  </pattern>

  <pattern name="undo-toast">
    <trigger>Destructive action that is reversible in-session</trigger>
    <component tag="undo-toast" ttl-ms="8000" action="Undo"/>
    <example>Delete snapshot, delete share</example>
    <anti-pattern>Silent deletion with no recovery path</anti-pattern>
  </pattern>

  <pattern name="alert-inline">
    <trigger>Persistent condition within a section</trigger>
    <component tag="alert" tones="info|warning|danger|success"/>
    <example>Error state, warnings, up-to-date notice</example>
    <anti-pattern>Using Toast for conditions that stay true until fixed</anti-pattern>
  </pattern>

  <pattern name="confirm-popover">
    <trigger>Destructive or irreversible action needing confirmation</trigger>
    <component tag="confirm-popover" danger="true"/>
    <example>Delete VM, restore snapshot, force power off</example>
    <anti-pattern>Placing Delete next to routine buttons with no confirmation</anti-pattern>
  </pattern>

  <pattern name="banner">
    <trigger>Session-wide notice the user can dismiss</trigger>
    <component tag="banner" tone="info" dismissible="true"/>
    <example>Input captured hint, maintenance notice</example>
    <anti-pattern>Blocking modal for a non-blocking message</anti-pattern>
  </pattern>

  <pattern name="empty-state">
    <trigger>Region with no data yet or no data matching filter</trigger>
    <component tag="empty-state" icon title description actions/>
    <example>No VMs, no snapshots, no matches for filter</example>
    <anti-pattern>Blank white space, stray "No snapshots" text under a debug dump</anti-pattern>
  </pattern>

  <pattern name="skeleton">
    <trigger>Async data loading filling a list or card</trigger>
    <component tag="skeleton-group" rows="n"/>
    <example>Image search results, snapshot list on open</example>
    <anti-pattern>Button labeled "Loading..." or empty box with no indicator</anti-pattern>
  </pattern>

  <pattern name="status-spinner">
    <trigger>Async action with a known phase</trigger>
    <component tag="status-spinner" label-bind=":phase-message"/>
    <example>VM booting, update check, snapshot create</example>
    <anti-pattern>Static "Loading..." text without progress or cancel</anti-pattern>
  </pattern>

  <pattern name="status-tag">
    <trigger>Every VM, every snapshot, every async job state</trigger>
    <component tag="status-tag" bind=":phase"/>
    <example>running | paused | stopped | booting | error</example>
    <anti-pattern>Plain text like "X11 desktopbooting" with no spacing or color</anti-pattern>
  </pattern>

  <pattern name="problems-panel">
    <trigger>Failed operation with diagnostics</trigger>
    <component tag="problems-panel" bind=":error"/>
    <example>Boot failure, image pull failure</example>
    <anti-pattern>Showing raw EDN error map</anti-pattern>
  </pattern>

  <pattern name="tooltip">
    <trigger>Every IconButton, every non-obvious control</trigger>
    <component tag="tooltip"/>
    <example>Pause, Reboot, Fullscreen, Release input</example>
    <anti-pattern>Icon-only buttons with no label anywhere</anti-pattern>
  </pattern>

  <gates>
    <gate test="components-tooltip-on-every-icon-button"
          evidence="for every IconButton in rendered tree, an adjacent Tooltip exists"/>
    <gate test="components-confirm-button-disabled-until-valid"
          evidence="ConfirmButton with disabled-when evaluates before click"/>
  </gates>
</fragment>
```

---

