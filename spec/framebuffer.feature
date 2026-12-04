Feature: Framebuffer (the MVP — do not regress)
  The native guest framebuffer and input must keep working inside the console.

  Scenario: a running warp renders its guest frame
    Given a warp is woven and running
    And the warp has a display frame
    When the workspace is shown for that warp
    Then the framebuffer renders the frame as a texture

  Scenario: keyboard forwards to the guest
    Given a warp is woven and running with a keyboard
    When I press a key in the framebuffer
    Then the key event reaches the guest keyboard

  Scenario: mouse forwards to the guest
    Given a warp is woven and running with a mouse
    When I move and click in the framebuffer
    Then the absolute position and button reach the guest mouse
